package com.ltpoxcos;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class ConfigSyncTest {
  private static final class Resolver extends ContentResolver {
    final CountDownLatch firstRead = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final AtomicInteger calls = new AtomicInteger();
    volatile int rate = 90;
    volatile boolean open;
    volatile boolean block;
    volatile boolean fail;
    volatile boolean failRegistration;
    volatile boolean calledWithConfigLock;
    ContentObserver observer;

    @Override
    public void registerContentObserver(Uri uri, boolean descendants, ContentObserver next) {
      if (failRegistration) throw new IllegalStateException("observer unavailable");
      observer = next;
    }

    @Override
    public void notifyChange(Uri uri, Object ignored, int flags) {
      if (uri != Config.URI || flags != 0) throw new AssertionError("incorrect reapply request");
      observer.onChange(false, uri);
    }

    @Override
    public Bundle call(Uri uri, String method, String arg, Bundle extras) {
      if (Thread.holdsLock(Config.class)) calledWithConfigLock = true;
      if (fail) return null;
      Bundle result = new Bundle();
      if ("shade_read".equals(method)) {
        result.putBoolean("open", open);
        return result;
      }
      if (!"read".equals(method)) throw new IllegalArgumentException(method);
      int value = rate;
      if (block && calls.incrementAndGet() == 1) {
        firstRead.countDown();
        try {
          if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("read timed out");
        } catch (InterruptedException error) {
          throw new AssertionError(error);
        }
      }
      result.putInt("rate", value);
      result.putBoolean("shade_open", open);
      return result;
    }
  }

  private static void verifyDefaultLookup() {
    if (Config.KEYS.length != Config.DEFAULTS.length)
      throw new AssertionError("default definitions differ in size");
    Bundle overrides = new Bundle();
    for (int i = 0; i < Config.KEYS.length; i++) {
      String key = new String(Config.KEYS[i]);
      boolean expected = Config.DEFAULTS[i];
      if (Config.defaultOn(key) != expected || Config.on(key) != expected)
        throw new AssertionError("incorrect missing-value default: " + key);
      overrides.putBoolean(key, !expected);
    }
    if (Config.defaultOn(null) || Config.defaultOn("unknown_setting")
        || Config.on("unknown_setting"))
      throw new AssertionError("unknown settings must default to false");
    overrides.putBoolean("unknown_setting", true);
    Config.previewProfiles(overrides);
    for (int i = 0; i < Config.KEYS.length; i++) {
      String key = Config.KEYS[i];
      boolean expected = Config.DEFAULTS[i];
      if (Config.on(key) == expected || Config.defaultOn(key) != expected)
        throw new AssertionError("saved value did not override default: " + key);
      overrides.putBoolean(key, expected);
      if (Config.on(key) == expected)
        throw new AssertionError("external bundle mutation changed snapshot: " + key);
    }
    if (!Config.on("unknown_setting") || Config.defaultOn("unknown_setting"))
      throw new AssertionError("explicit unknown setting did not override fallback");
    Config.previewProfiles(new Bundle());
    for (int i = 0; i < Config.KEYS.length; i++) {
      if (Config.on(Config.KEYS[i]) != Config.DEFAULTS[i])
        throw new AssertionError("missing value did not restore default: " + Config.KEYS[i]);
    }
    System.out.println("PASS all " + Config.KEYS.length
        + " indexed defaults, saved overrides, missing/unknown keys and snapshot isolation");
  }

  public static void main(String[] args) throws Exception {
    verifyDefaultLookup();
    Context context = new Context();
    Resolver resolver = new Resolver();
    context.resolver = resolver;
    Config.initForSystemServer(context);
    if (resolver.calledWithConfigLock)
      throw new AssertionError("initial provider call held the configuration monitor");
    AtomicInteger fullChanges = new AtomicInteger();
    AtomicInteger shadeChanges = new AtomicInteger();
    AtomicInteger loadFailures = new AtomicInteger();
    AtomicBoolean listenerHeldConfigLock = new AtomicBoolean();
    Config.listen(() -> {
      if (Thread.holdsLock(Config.class)) listenerHeldConfigLock.set(true);
      fullChanges.incrementAndGet();
    });
    Config.listenShade(() -> {
      if (Thread.holdsLock(Config.class)) listenerHeldConfigLock.set(true);
      shadeChanges.incrementAndGet();
    });
    Config.listenLoadStatus(() -> {
      if (Thread.holdsLock(Config.class)) listenerHeldConfigLock.set(true);
      loadFailures.incrementAndGet();
    });

    resolver.open = true;
    resolver.observer.onChange(false, Config.SHADE_URI);
    if (!Config.on("shade_open") || shadeChanges.get() != 1 || fullChanges.get() != 0)
      throw new AssertionError("shade update did not use the isolated listener");
    resolver.observer.onChange(false, Config.SHADE_URI);
    if (shadeChanges.get() != 1) throw new AssertionError("unchanged shade state notified");
    resolver.open = false;
    resolver.observer.onChange(false, Config.SHADE_URI);
    if (Config.on("shade_open") || shadeChanges.get() != 2 || fullChanges.get() != 0)
      throw new AssertionError("restarted provider did not release stale shade state");
    resolver.open = true;
    resolver.observer.onChange(false, Config.SHADE_URI);

    Method load = Config.class.getDeclaredMethod("load");
    load.setAccessible(true);
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Runnable reload =
        () -> {
          try {
            load.invoke(null);
          } catch (Throwable error) {
            failure.set(error);
          }
        };
    resolver.block = true;
    Thread older = new Thread(reload);
    older.start();
    if (!resolver.firstRead.await(5, TimeUnit.SECONDS)) throw new AssertionError("no first read");
    Thread preview = new Thread(() -> Config.previewRate(60));
    preview.start();
    preview.join(1000);
    boolean previewBlocked = preview.isAlive();
    if (previewBlocked) {
      resolver.release.countDown();
      older.join(5000);
      preview.join(5000);
      throw new AssertionError("blocked provider call prevented configuration preview");
    }
    resolver.rate = 120;
    Thread newer = new Thread(reload);
    newer.start();
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (newer.getState() != Thread.State.BLOCKED
        && resolver.calls.get() == 1
        && System.nanoTime() < deadline) Thread.yield();
    boolean serialized = newer.getState() == Thread.State.BLOCKED && resolver.calls.get() == 1;
    resolver.release.countDown();
    older.join(5000);
    newer.join(5000);
    if (!serialized) throw new AssertionError("configuration loads overlapped");
    if (older.isAlive() || newer.isAlive() || failure.get() != null || Config.rate() != 120)
      throw new AssertionError("newer configuration was lost", failure.get());
    if (fullChanges.get() != 2) throw new AssertionError("full changes were not delivered");
    Field handlerField = Config.class.getDeclaredField("handler");
    handlerField.setAccessible(true);
    Handler handler = (Handler) handlerField.get(null);
    resolver.fail = true;
    resolver.observer.onChange(false, Config.SHADE_URI);
    if (loadFailures.get() != 1
        || !Config.on("shade_open")
        || !Config.loadStatus().contains("fault:IllegalStateException"))
      throw new AssertionError("shade load failure was not reported");
    if (handler.delayed.size() != 1) throw new AssertionError("missing recovery retry");
    resolver.observer.onChange(false, Config.URI); // another failure must reuse the queued retry
    if (handler.delayed.size() != 1) throw new AssertionError("duplicate retry");
    resolver.fail = false;
    resolver.observer.onChange(false, Config.URI);
    if (!handler.delayed.isEmpty() || !Config.loadStatus().contains("retryCancels:1"))
      throw new AssertionError("successful recovery did not cancel the pending retry");
    // A real retry still runs and succeeds when no other notification arrives.
    resolver.fail = true;
    resolver.observer.onChange(false, Config.URI);
    resolver.fail = false;
    handler.runDelayed();
    if (!handler.delayed.isEmpty() || !Config.loadStatus().contains("retryRuns:1"))
      throw new AssertionError("scheduled recovery failed");
    // Rejected Handler posts never leave the retry latch permanently set.
    resolver.fail = true;
    handler.rejectDelayed = true;
    resolver.observer.onChange(false, Config.URI);
    if (!handler.delayed.isEmpty()) throw new AssertionError("mock post did not reject");
    resolver.observer.onChange(false, Config.URI);
    if (handler.delayed.size() != 1) throw new AssertionError("retry wedged after rejected post");
    resolver.fail = false;
    handler.runDelayed();
    // A successful explicit reload cannot replace lost registration: retry it.
    Field registered = Config.class.getDeclaredField("observerRegistered");
    registered.setAccessible(true);
    registered.setBoolean(null, false);
    resolver.failRegistration = true;
    Config.initForSystemServer(context);
    if (handler.delayed.size() != 1) throw new AssertionError("registration retry missing");
    Config.reload();
    if (handler.delayed.size() != 1) throw new AssertionError("reload cancelled registration retry");
    resolver.failRegistration = false;
    handler.runDelayed();
    if (!registered.getBoolean(null) || !handler.delayed.isEmpty())
      throw new AssertionError("observer registration did not recover");
    if (!Config.loadStatus().contains("fault:none"))
      throw new AssertionError("configuration did not recover");
    int previousChanges = fullChanges.get();
    resolver.rate = 90;
    Config.requestReapply(context);
    if (Config.rate() != 90 || fullChanges.get() != previousChanges + 1)
      throw new AssertionError("reapply did not reload and notify configuration listeners");
    if (resolver.calledWithConfigLock || listenerHeldConfigLock.get())
      throw new AssertionError("provider or listener ran under the configuration monitor");
    System.out.println("PASS serialized configuration loads, isolated shade updates and cancellable recovery retries");
  }
}
