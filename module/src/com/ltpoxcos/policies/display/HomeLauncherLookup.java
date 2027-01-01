package com.ltpoxcos;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

/** Worker-only HOME lookup. No service calls from display traversal/vote hooks. */
final class HomeLauncherLookup {
  private static final String STOCK = "com.android.launcher";
  private static final String HOME_ROLE = "android.app.role.HOME";
  private static final String USER_SWITCHED = "android.intent.action.USER_SWITCHED";
  private static final String PREFERRED_CHANGED = "android.intent.action.ACTION_PREFERRED_ACTIVITY_CHANGED";

  static final class Result {
    final Set<String> packages;
    final String status;
    final boolean resolved;
    final String defaultHome;
    Result(Set<String> packages, String status, String defaultHome) {
      this.packages = Collections.unmodifiableSet(new HashSet<>(packages));
      this.status = status;
      this.defaultHome = defaultHome;
      this.resolved = !defaultHome.isEmpty();
    }
  }

  private static int activeUser() throws ReflectiveOperationException {
    return (Integer) Class.forName("android.app.ActivityManager")
        .getMethod("getCurrentUser").invoke(null);
  }

  private static Object userHandle(int user) throws ReflectiveOperationException {
    return Class.forName("android.os.UserHandle").getMethod("of", int.class).invoke(null, user);
  }

  private static String validPackage(ResolveInfo info) {
    if (info == null || info.activityInfo == null) return null;
    String p = info.activityInfo.packageName, n = info.activityInfo.name;
    if (p == null || p.isEmpty() || n == null || n.isEmpty()
        || !info.activityInfo.enabled || !info.activityInfo.exported
        || "android".equals(p) || "com.android.settings".equals(p)
        || "com.android.internal.app.ResolverActivity".equals(n)
        || n.equals("FallbackHome") || n.endsWith(".FallbackHome") || n.endsWith("$FallbackHome"))
      return null;
    return p;
  }

  static Result read(Context context) {
    Set<String> found = new HashSet<>();
    try {
      int user = activeUser();
      if (user < 0) return new Result(found, "no-active-user", "");
      Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
      PackageManager pm = context.getPackageManager();
      Set<String> candidates = new HashSet<>();
      try {
        Object raw = PackageManager.class
            .getMethod("queryIntentActivitiesAsUser", Intent.class, int.class, int.class)
            .invoke(pm, home, 0, user);
        if (raw instanceof List<?>) for (Object item : (List<?>) raw) {
          if (!(item instanceof ResolveInfo)) continue;
          String p = validPackage((ResolveInfo) item);
          if (p != null) candidates.add(p);
        }
      } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        // A missing candidate-list API must not prevent a role-verified default.
      }
      // Preserve stock Recents recognition when a third-party HOME is selected.
      if (candidates.contains(STOCK)) found.add(STOCK);
      String resolved = null;
      try {
        Object raw = PackageManager.class
            .getMethod("resolveActivityAsUser", Intent.class, int.class, int.class)
            .invoke(pm, home, PackageManager.MATCH_DEFAULT_ONLY, user);
        if (raw instanceof ResolveInfo) resolved = validPackage((ResolveInfo) raw);
      } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
      String verification = "none";
      if (resolved != null) {
        // ROLE_HOME corroborates the concrete resolver result even if the OEM
        // omitted that handler from queryIntentActivitiesAsUser (Test 3).
        boolean verified = false;
        try {
          Class<?> role = Class.forName("android.app.role.RoleManager");
          Object manager = context.getSystemService("role");
          Object holders = role.getMethod("getRoleHoldersAsUser", String.class,
              Class.forName("android.os.UserHandle")).invoke(manager, HOME_ROLE, userHandle(user));
          if (holders instanceof List<?>) {
            List<?> list = (List<?>) holders;
            verified = list.size() == 1 && resolved.equals(list.get(0));
            if (verified) verification = "role";
          }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
          // Older/unsupported role bridge: require a concrete HOME candidate.
          verified = candidates.contains(resolved);
          if (verified) verification = "query";
        }
        if (verified) found.add(resolved);
      }
      if (activeUser() != user) return new Result(Collections.emptySet(), "user-changed", "");
      boolean verified = !"none".equals(verification);
      return new Result(found, "user:" + user + ",default:" + (verified ? resolved : "unverified")
          + ",via:" + verification, verified ? resolved : "");
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      return new Result(Collections.emptySet(), "unavailable:" + error.getClass().getSimpleName(), "");
    }
  }

  /** Register once in system_server. All callbacks run on the adaptive worker. */
  static boolean listen(Context context, Handler worker, Runnable changed) {
    BroadcastReceiver receiver = new BroadcastReceiver() {
      @Override public void onReceive(Context c, Intent i) { changed.run(); }
    };
    boolean broadcastsReady = true;
    try {
      IntentFilter filter = new IntentFilter();
      filter.addAction(USER_SWITCHED);
      filter.addAction(PREFERRED_CHANGED);
      filter.addAction(Intent.ACTION_USER_PRESENT);
      context.registerReceiver(receiver, filter, null, worker, Context.RECEIVER_NOT_EXPORTED);
    } catch (RuntimeException | LinkageError ignored) { broadcastsReady = false; }
    try {
      IntentFilter packages = new IntentFilter();
      packages.addAction("android.intent.action.PACKAGE_ADDED");
      packages.addAction("android.intent.action.PACKAGE_REMOVED");
      packages.addAction("android.intent.action.PACKAGE_CHANGED");
      packages.addAction("android.intent.action.PACKAGE_REPLACED");
      packages.addDataScheme("package");
      context.registerReceiver(receiver, packages, null, worker, Context.RECEIVER_NOT_EXPORTED);
    } catch (RuntimeException | LinkageError ignored) { broadcastsReady = false; }
    try {
      Class<?> role = Class.forName("android.app.role.RoleManager");
      Class<?> listener = Class.forName("android.app.role.OnRoleHoldersChangedListener");
      Object callback = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener},
          (proxy, method, args) -> {
            switch (method.getName()) {
              case "onRoleHoldersChanged":
                if (args != null && args.length == 2 && HOME_ROLE.equals(args[0])) changed.run();
                return null;
              case "hashCode": return System.identityHashCode(proxy);
              case "equals": return args != null && args.length == 1 && proxy == args[0];
              case "toString": return "LTPO-X HOME role listener";
              default: return null;
            }
          });
      Executor executor = task -> worker.post(task);
      role.getMethod("addOnRoleHoldersChangedListenerAsUser", Executor.class, listener,
          Class.forName("android.os.UserHandle")).invoke(context.getSystemService("role"),
          executor, callback, userHandle(-1));
      return broadcastsReady;
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      return false;
    }
  }
}
