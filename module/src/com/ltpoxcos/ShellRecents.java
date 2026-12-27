package com.ltpoxcos;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.SystemClock;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import com.ltpoxcos.xp.XposedHelpers;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shell lifecycle only; all display policy remains in system_server. */
final class ShellRecents {
  static final long TIMEOUT_MS = 850L;
  private static final String ACTION = "com.ltpoxcos.action.SHELL_RECENTS";
  private static final String PERMISSION = "android.permission.STATUS_BAR_SERVICE";
  private static final AtomicBoolean INSTALLED = new AtomicBoolean();
  private static final IdentityHashMap<Object, Long> OWNERS = new IdentityHashMap<>();
  private static long lastToken;
  private static final ExecutorService SENDER = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "LTPO-X-ShellRecents");
    t.setDaemon(true);
    return t;
  });

  static String register(Context context, Handler worker) {
    try {
      context.registerReceiver(new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
          if (!ACTION.equals(i.getAction())) return;
          AnimationPolicy.shellRecentsEvent(i.getBooleanExtra("start", false),
              i.getLongExtra("token", 0), i.getLongExtra("when", 0));
        }
      }, new IntentFilter(ACTION), PERMISSION, worker, Context.RECEIVER_EXPORTED);
      return "shell-receiver:ready";
    } catch (Throwable t) {
      return "shell-receiver:" + t.getClass().getSimpleName();
    }
  }

  static void install(ClassLoader cl) {
    if (!INSTALLED.compareAndSet(false, true)) return;
    XC_MethodHook.Unhook cleanup = null;
    try {
      Class<?> c = Class.forName("com.android.wm.shell.recents.RecentsTransitionHandler$RecentsController", false, cl);
      Class<?> info = Class.forName("android.window.TransitionInfo", false, cl);
      Class<?> transaction = Class.forName("android.view.SurfaceControl$Transaction", false, cl);
      Class<?> callback = Class.forName("com.android.wm.shell.transition.Transitions$TransitionFinishCallback", false, cl);
      Method start = c.getDeclaredMethod("start", info, transaction, transaction, callback);
      Method end = c.getDeclaredMethod("cleanUp");
      if (start.getReturnType() != boolean.class || end.getReturnType() != void.class)
        throw new NoSuchMethodException("unexpected return type");
      cleanup = XposedBridge.hookMethod(end, new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam p) {
          Long token;
          synchronized (OWNERS) { token = OWNERS.remove(p.thisObject); }
          if (token != null) send(cl, false, token);
        }
      });
      if (cleanup == null) throw new IllegalStateException("cleanup hook");
      if (XposedBridge.hookMethod(start, new XC_MethodHook() {
        @Override protected void afterHookedMethod(MethodHookParam p) {
          if (p.getThrowable() != null || !Boolean.TRUE.equals(p.getResult()) || !defaultDisplay(p.args[0])) return;
          long token;
          synchronized (OWNERS) {
            if (OWNERS.containsKey(p.thisObject)) return;
            // Bound retained identities even if the vendor never calls cleanup.
            if (OWNERS.size() >= 16) OWNERS.clear();
            token = Math.max(SystemClock.uptimeMillis(), lastToken + 1);
            lastToken = token;
            OWNERS.put(p.thisObject, token);
          }
          send(cl, true, token);
        }
      }) == null) throw new IllegalStateException("start hook");
      XposedBridge.log("ShellRecents controller bound");
    } catch (Throwable t) {
      if (cleanup != null) cleanup.unhook();
      XposedBridge.log("ShellRecents unavailable: " + t);
    }
  }

  private static boolean defaultDisplay(Object info) {
    try {
      int count = ((Number) XposedHelpers.callMethod(info, "getRootCount")).intValue();
      if (count != 1) return false;
      Object root = XposedHelpers.callMethod(info, "getRoot", 0);
      return Integer.valueOf(0).equals(XposedHelpers.callMethod(root, "getDisplayId"));
    } catch (Throwable ignored) { return false; }
  }

  private static void send(ClassLoader cl, boolean start, long token) {
    long when = SystemClock.uptimeMillis();
    try {
      SENDER.execute(() -> {
        try {
          Object app = XposedHelpers.callStaticMethod(Class.forName("android.app.ActivityThread", false, cl), "currentApplication");
          if (!(app instanceof Context)) return;
          ((Context) app).sendBroadcast(new Intent(ACTION).setPackage("android")
              .putExtra("start", start).putExtra("token", token).putExtra("when", when));
          XposedBridge.log("ShellRecents " + (start ? "start" : "end") + " token=" + token);
        } catch (Throwable t) { XposedBridge.log("ShellRecents send failed: " + t); }
      });
    } catch (Throwable ignored) { }
  }
}
