package com.ltpoxcos;

import android.app.AlertDialog;
import android.content.Context;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.ltpoxcos.xp.*;
import java.lang.reflect.*;
import java.util.*;

/** Verified ColorOS17 preference and search adapters. No native app-switch settings are written. */
final class SupportedAppsIntegration {
  static final String PREFIX = "com.oplus.settings.feature.display.refreshhigh.";
  static final int SELECT = 0x52450001, CLEAR = 0x52450002, FOLLOW = 0x52450003;
  private static final Map<Object, TextView>
      PREFS = Collections.synchronizedMap(new WeakHashMap<>());
  private static final Map<Object, Boolean>
      ADAPTERS = Collections.synchronizedMap(new WeakHashMap<>());
  private static final Map<Menu, java.lang.ref.WeakReference<Object>> MENUS =
      Collections.synchronizedMap(new WeakHashMap<>());
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final Map<String, String> HOOK_BINDINGS = new LinkedHashMap<>();

  static void install(ClassLoader cl) {
    int prefMatches = 0, prefInstalled = 0;
    try {
      Class<?> pref = Class.forName(PREFIX + "ScreenRefreshAppPreference", false, cl);
      for (Method m : pref.getDeclaredMethods())
        if (m.getName().equals("onBindViewHolder")
            && (m.getParameterCount() == 1 || m.getParameterCount() == 3)) {
          prefMatches++;
          if (XposedBridge.hookMethod(
                  m,
                  new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                      if (!enabled() || p.getThrowable() != null) return;
                      try {
                        Object holder = p.args[0];
                        View row = (View) field(holder, "itemView");
                        Context c = row.getContext();
                        int id =
                            c.getResources().getIdentifier(
                                "assignment", "id", "com.android.settings");
                        Object assignment = XposedHelpers.callMethod(holder, "findViewById", id);
                        bind(p.thisObject, row, field(p.thisObject, "mSwitch"), assignment);
                      } catch (Throwable ignored) {
                      }
                    }
                  })
              != null) prefInstalled++;
        }
      recordHookBinding("preference-row", hookResult(prefMatches, prefInstalled));
    } catch (Throwable error) {
      recordHookBinding(
          "preference-row",
          prefMatches == 0
              ? "adapter-error:" + error.getClass().getSimpleName()
              : "adapter-error:"
                  + error.getClass().getSimpleName()
                  + ":hooked="
                  + prefInstalled
                  + "/"
                  + prefMatches);
    }
    int searchMatches = 0, searchInstalled = 0;
    try {
      Class<?> adapter = Class.forName(PREFIX + "ScreenRefreshHighAppSearchAdapter", false, cl);
      for (Method m : adapter.getDeclaredMethods())
        if (m.getName().equals("onBindViewHolder")
            && (m.getParameterCount() == 2 || m.getParameterCount() == 3)
            && m.getParameterTypes()[1] == int.class) {
          searchMatches++;
          if (XposedBridge.hookMethod(
                  m,
                  new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                      if (!enabled() || p.getThrowable() != null) return;
                      try {
                        ADAPTERS.put(p.thisObject, true);
                        Object holder = p.args[0];
                        Object pref = optionalCall(p.thisObject, "getItem", p.args[1]);
                        if (!AppProfiles.packageName(packageName(pref)))
                          pref = optionalCall(holder, "getPreference");
                        if (!AppProfiles.packageName(packageName(pref))) {
                          Object items = optionalCall(p.thisObject, "getCurrentList");
                          if (items instanceof List && (Integer) p.args[1] >= 0
                              && (Integer) p.args[1] < ((List<?>) items).size())
                            pref = ((List<?>) items).get((Integer) p.args[1]);
                        }
                        if (!AppProfiles.packageName(packageName(pref))) return;
                        Object row = optionalCall(holder, "getMItem");
                        if (!(row instanceof View)) row = field(holder, "itemView");
                        Object toggle = optionalCall(holder, "getMSwitch");
                        if (toggle == null) toggle = field(holder, "mSwitch");
                        Object assignment = optionalCall(holder, "getMAssignment");
                        if (assignment == null) assignment = field(holder, "mAssignment");
                        if (!(row instanceof View)) return;
                        if (!(assignment instanceof TextView)) {
                          View v = (View) row;
                          int id = v.getContext().getResources().getIdentifier("assignment", "id", "com.android.settings");
                          if (id != 0) assignment = optionalCall(v, "findViewById", id);
                        }
                        bind(
                            pref,
                            (View) row, toggle, assignment);
                      } catch (Throwable ignored) {
                      }
                    }
                  })
              != null) searchInstalled++;
        }
      recordHookBinding("search-row", hookResult(searchMatches, searchInstalled));
    } catch (Throwable error) {
      recordHookBinding(
          "search-row",
          searchMatches == 0
              ? "adapter-error:" + error.getClass().getSimpleName()
              : "adapter-error:"
                  + error.getClass().getSimpleName()
                  + ":hooked="
                  + searchInstalled
                  + "/"
                  + searchMatches);
    }
    Class<?> fragment = null;
    try {
      fragment = Class.forName(PREFIX + "ScreenRefreshHighAppNewFragment", false, cl);
    } catch (Throwable error) {
      String failure = "adapter-error:" + error.getClass().getSimpleName();
      recordHookBinding("menu-create", failure);
      recordHookBinding("menu-select", failure);
      recordHookBinding("profile-reset", failure);
    }
    if (fragment != null) {
      try {
        Method create =
            fragment.getDeclaredMethod("onCreateOptionsMenu", Menu.class, MenuInflater.class);
        recordHookBinding(
            "menu-create",
            XposedBridge.hookMethod(
                    create,
                    new XC_MethodHook() {
                      @Override
                      protected void afterHookedMethod(MethodHookParam p) {
                        try {
                          Menu menu = (Menu) p.args[0];
                          MENUS.put(menu, new java.lang.ref.WeakReference<>(p.thisObject));
                          updateMenu(menu, p.thisObject);
                        } catch (Throwable ignored) {
                        }
                      }
                    })
                != null
                ? "bound:1"
                : "hook-failed");
      } catch (NoSuchMethodException error) {
        recordHookBinding("menu-create", "signature-not-found");
      } catch (Throwable error) {
        recordHookBinding("menu-create", "adapter-error:" + error.getClass().getSimpleName());
      }
      try {
        Method options = findMethod(fragment, "onOptionsItemSelected", MenuItem.class);
        if (options == null) recordHookBinding("menu-select", "signature-not-found");
        else
          recordHookBinding(
              "menu-select",
              XposedBridge.hookMethod(
                      options,
                      new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                          if (!enabled()) return;
                          int id = ((MenuItem) p.args[0]).getItemId();
                          if (id != SELECT && id != CLEAR && id != FOLLOW) return;
                          p.setResult(true);
                          handleMenu(p.thisObject, id);
                        }
                      })
                  != null
                  ? "bound:1"
                  : "hook-failed");
      } catch (Throwable error) {
        recordHookBinding("menu-select", "adapter-error:" + error.getClass().getSimpleName());
      }
      try {
        Method reset = fragment.getDeclaredMethod("resetOverrideAppRefreshRate");
        recordHookBinding(
            "profile-reset",
            XposedBridge.hookMethod(
                    reset,
                    new XC_MethodHook() {
                      @Override
                      protected void afterHookedMethod(MethodHookParam p) {
                        if (!enabled() || p.getThrowable() != null) return;
                        try {
                          write(
                              (Context) XposedHelpers.callMethod(p.thisObject, "getContext"),
                              "reset_profiles",
                              "",
                              "");
                        } catch (Throwable ignored) {
                        }
                      }
                    })
                != null
                ? "bound:1"
                : "hook-failed");
      } catch (NoSuchMethodException error) {
        recordHookBinding("profile-reset", "signature-not-found");
      } catch (Throwable error) {
        recordHookBinding("profile-reset", "adapter-error:" + error.getClass().getSimpleName());
      }
    }
    Config.listen(() -> MAIN.post(SupportedAppsIntegration::refresh));
    XposedBridge.log("supported-apps hook bindings " + hookBindingStatus());
  }

  private static String hookResult(int matches, int installed) {
    return matches == 0
        ? "signature-not-found"
        : installed == matches ? "bound:" + installed : "partial:" + installed + "/" + matches;
  }

  private static void recordHookBinding(String feature, String result) {
    synchronized (HOOK_BINDINGS) {
      HOOK_BINDINGS.put(feature, result);
    }
  }

  private static String hookBindingStatus() {
    synchronized (HOOK_BINDINGS) {
      return HOOK_BINDINGS.toString();
    }
  }

  private static boolean enabled() {
    return Config.refresh("app_policies");
  }

  static List<String> packages(Object fragment) {
    TreeSet<String> ids = new TreeSet<>();
    Object value = XposedHelpers.callMethod(fragment, "getPreferencesList");
    if (value instanceof List)
      for (Object pref : (List<?>) value) {
        String pkg = packageName(pref);
        if (AppProfiles.packageName(pkg)) ids.add(pkg);
      }
    return new ArrayList<>(ids);
  }

  private static String packageName(Object pref) {
    try {
      return String.valueOf(XposedHelpers.callMethod(pref, "getPackageName"));
    } catch (Throwable ignored) {
      return "";
    }
  }

  private static final java.util.concurrent.atomic.AtomicLong APPLIED =
      new java.util.concurrent.atomic.AtomicLong(),
      SKIPPED_SWITCH = new java.util.concurrent.atomic.AtomicLong(),
      SKIPPED_ASSIGNMENT = new java.util.concurrent.atomic.AtomicLong(),
      SKIPPED_PACKAGE = new java.util.concurrent.atomic.AtomicLong();

  static String status() {
    return "bindApplied="
        + APPLIED.get()
        + ",skippedSwitch="
        + SKIPPED_SWITCH.get()
        + ",skippedAssignment="
        + SKIPPED_ASSIGNMENT.get()
        + ",skippedPackage="
        + SKIPPED_PACKAGE.get()
        + ",hookBindings="
        + hookBindingStatus();
  }

  private static void bind(Object pref, View row, Object toggle, Object value) {
    if (pref == null || row == null) return;
    String pkg = packageName(pref);
    if (!AppProfiles.packageName(pkg)) {
      SKIPPED_PACKAGE.incrementAndGet();
      return;
    }
    try {
      XposedHelpers.callMethod(pref, "refreshUiData");
    } catch (Throwable ignored) {
    }
    Context c = row.getContext();
    View sw = toggle instanceof View ? (View) toggle : null;
    if (sw == null) SKIPPED_SWITCH.incrementAndGet();
    TextView label = value instanceof TextView ? (TextView) value : null;
    if (label == null) SKIPPED_ASSIGNMENT.incrementAndGet();
    synchronized (PREFS) {
      // Recycler rows can be reused for a different preference. Never let a stale
      // preference overwrite the current row during refresh().
      if (label != null) PREFS.entrySet().removeIf(e -> e.getValue() == label && e.getKey() != pref);
      PREFS.put(pref, label);
    }
    if (sw != null) {
      if (toggle instanceof CompoundButton)
        ((CompoundButton) toggle).setOnCheckedChangeListener(null);
      sw.setVisibility(View.GONE);
      sw.setClickable(false);
    }
    if (label != null) {
      label.setVisibility(View.VISIBLE);
      label.setEnabled(true);
      label.setMaxLines(2);
      label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
      label.setText(label(Config.profile(pkg)));
      label.setContentDescription("App refresh policy: " + label.getText());
    }
    View.OnClickListener click =
        v ->
            choose(
                c,
                pkg,
                String.valueOf(optionalCall(pref, "getTitle") == null ? pkg : optionalCall(pref, "getTitle")),
                Config.profile(pkg));
    row.setOnClickListener(click);
    if (label != null) {
      label.setOnClickListener(click);
      label.setClickable(true);
    }
    APPLIED.incrementAndGet();
  }

  static String label(AppProfiles.Rule rule) {
    if (rule == null || rule.mode.equals("system")) return "System ↕";
    if (rule.mode.equals("follow")) return followLabel() + " ↕";
    return rule.rate + " Hz ↕";
  }

  private static void choose(Context c, String packages, String title, AppProfiles.Rule current) {
    String[] ids = {
      "follow", "system", "v60", "v90", "v120", "v144", "v165"
    };
    String[] choices = new String[ids.length];
    int checked = -1;
    for (int i = 0; i < ids.length; i++) {
      choices[i] = label(AppProfiles.rule(ids[i])).replace(" ↕", "");
      if (current != null && ids[i].equals(current.wire())) checked = i;
    }
    new AlertDialog.Builder(c)
        .setTitle(title)
        .setSingleChoiceItems(
            choices,
            checked,
            (d, n) -> {
              if (write(c, "app_profile", packages, ids[n])) {
                d.dismiss();
                MAIN.post(SupportedAppsIntegration::refresh);
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  private static boolean write(Context c, String method, String packages, String policy) {
    try {
      Bundle b = new Bundle();
      b.putString("packages", packages);
      b.putString("policy", policy);
      Bundle result = c.getContentResolver().call(Config.URI, method, null, b);
      if (result == null) throw new IllegalStateException("No configuration reply");
      Config.previewProfiles(result);
      refresh();
      return true;
    } catch (Throwable error) {
      Toast.makeText(c, "Could not save the selection", Toast.LENGTH_LONG).show();
      return false;
    }
  }

  private static void updateMenu(Menu menu, Object fragment) {
    if (menu == null) return;
    for (int id : new int[] {SELECT, CLEAR, FOLLOW}) {
      if (!enabled()) menu.removeItem(id);
      else if (menu.findItem(id) == null) {
        final int action = id;
        MenuItem item = menu.add(0, id, 100 + id - SELECT, title(id));
        item.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        item.setOnMenuItemClickListener(
            v -> {
              handleMenu(fragment, action);
              return true;
            });
      } else menu.findItem(id).setTitle(title(id));
    }
  }

  private static void handleMenu(Object fragment, int id) {
    if (fragment == null) return;
    try {
      Context c = (Context) XposedHelpers.callMethod(fragment, "getContext");
      List<String> packages = packages(fragment);
      if (packages.isEmpty()) {
        Toast.makeText(c, "Wait for the app list to load", Toast.LENGTH_SHORT).show();
        return;
      }
      String ids = String.join(";", packages);
      if (id == SELECT) choose(c, ids, title(SELECT), null);
      else write(c, "app_profile", ids, id == FOLLOW ? "follow" : "system");
    } catch (Throwable ignored) {
    }
  }

  private static void refresh() {
    synchronized (MENUS) {
      for (Map.Entry<Menu, java.lang.ref.WeakReference<Object>> e : MENUS.entrySet())
        updateMenu(e.getKey(), e.getValue().get());
    }
    Object[] prefs, adapters;
    synchronized (PREFS) {
      prefs = PREFS.keySet().toArray();
    }
    synchronized (ADAPTERS) {
      adapters = ADAPTERS.keySet().toArray();
    }
    for (Object pref : prefs) {
      TextView l = PREFS.get(pref);
      if (l != null) {
        try {
          l.setText(label(Config.profile(packageName(pref))));
          l.setContentDescription("App refresh policy: " + l.getText());
        } catch (Throwable ignored) {
        }
      }
    }
    for (Object adapter : adapters)
      try {
        XposedHelpers.callMethod(adapter, "notifyDataSetChanged");
      } catch (Throwable ignored) {
      }
  }

  private static String followLabel() {
    return "Follow default (" + Config.rate() + " Hz)";
  }

  private static String title(int id) {
    return id == SELECT ? "Select all…" : id == CLEAR ? "Clear all" : followLabel();
  }

  private static Object optionalCall(Object target, String name, Object... args) {
    try { return XposedHelpers.callMethod(target, name, args); }
    catch (Throwable ignored) { return null; }
  }

  private static Method findMethod(Class<?> type, String name, Class<?>... params) {
    for (Class<?> c = type; c != null; c = c.getSuperclass())
      try {
        return c.getDeclaredMethod(name, params);
      } catch (NoSuchMethodException ignored) {
      }
    return null;
  }

  private static Object field(Object o, String name) {
    for (Class<?> c = o == null ? null : o.getClass(); c != null; c = c.getSuperclass())
      try {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
      } catch (Throwable ignored) {
      }
    return null;
  }
}
