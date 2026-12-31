package com.ltpoxcos;

import android.os.PowerManager;
import com.oplus.keyguard.plugin.*;
import com.oplus.keyguard.util.ext.VariableTracker;

/** Tests with OEM tracker/parameter and flat JSON doubles; no actual native plugin execution. */
public final class AodClockColorTest {
  private static final String PKG = "com.oplus.keyguard.clock.big";
  private static final String AUTO =
      "{\"clockStyle\":7,\"coloringType\":1,\"primaryColor\":0,\"darkWallpaperColor\":-9100749}";
  private static final String FIXED = AUTO.replace("\"coloringType\":1", "\"coloringType\":2");
  private static int checks;

  private static void check(boolean ok, String name) {
    if (!ok) throw new AssertionError(name);
    checks++;
  }

  private static StyleData nativeStyle(String json, String pkg) {
    return new StyleData(json, pkg, "personality", "original", true, "native");
  }

  private static void style(ClockPlugin p, StyleData s) {
    p.getParams().getStyleData().setValue(s);
    p.getRenderingParams().getStyleData().setValue(s);
  }

  private static void state(ClockPlugin p, int s) {
    p.getRenderingParams().getUiState().setValue(new UiState(s));
  }

  public static void main(String[] args) throws Exception {
    AodClockColorPolicy.Adapter adapter =
        new AodClockColorPolicy.Adapter(AodClockColorTest.class.getClassLoader());
    ClockPlugin p = new ClockPlugin();
    VariableTracker saved = p.getParams().getStyleData(), rendered = p.getRenderingParams().getStyleData();
    StyleData original = nativeStyle(AUTO, PKG);
    style(p, original);
    Config.flags.put("aod", true);
    Config.flags.put("hide_wallpaper", true);
    state(p, 4);
    PowerManager.interactive = true;
    adapter.prepare(p);
    check(rendered.getValue() == original, "interactive guard");
    PowerManager.interactive = false;
    Config.ready = false;
    adapter.prepare(p);
    check(rendered.getValue() == original, "config not ready");
    Config.ready = true;
    for (int s : new int[]{0, 1, 2, 6, 7, 99}) {
      state(p, s);
      adapter.prepare(p);
      check(rendered.getValue() == original, "not AOD state " + s);
    }
    for (int s : new int[]{3, 4, 5}) {
      state(p, s);
      adapter.prepare(p);
      StyleData color = (StyleData) rendered.getValue();
      check(color != original && FIXED.equals(color.getStyleData()), "fixed for AOD state " + s);
      check(saved.getValue() == original && AUTO.equals(original.getStyleData()), "native unchanged");
      check(color.getPluginPkgName().equals(PKG) && color.getStyleOwner().equals("personality")
          && color.getOriginStyleData().equals("original") && color.getExcludeFontHeight()
          && color.getReason().equals("native"), "metadata preserved");
      int writes = rendered.writes;
      adapter.prepare(p);
      check(rendered.getValue() == color && writes == rendered.writes, "no repeat update");
      state(p, 2);
      adapter.prepare(p);
      check(rendered.getValue() == original, "wake state restores exact original");
    }
    state(p, 5);
    adapter.prepare(p);
    PowerManager.interactive = true;
    adapter.prepare(p);
    check(rendered.getValue() == original, "interactive restoration");
    PowerManager.interactive = false;
    adapter.prepare(p);
    Config.flags.put("hide_wallpaper", false);
    adapter.prepare(p);
    check(rendered.getValue() == original, "feature disable restoration");
    Config.flags.put("hide_wallpaper", true);
    adapter.prepare(p);
    Config.flags.put("aod", false);
    adapter.prepare(p);
    check(rendered.getValue() == original, "master disable restoration");
    Config.flags.put("aod", true);
    adapter.prepare(p);
    p.getRenderingParams().getUiState().setValue(null);
    adapter.prepare(p);
    check(rendered.getValue() == original, "missing state restores");
    state(p, 5);
    adapter.prepare(p);
    StyleData newer = nativeStyle(FIXED, PKG);
    style(p, newer);
    adapter.prepare(p);
    check(rendered.getValue() == newer, "external fixed selection untouched");
    state(p, 2);
    adapter.prepare(p);
    check(rendered.getValue() == newer, "external selection never rolled back");
    state(p, 5);
    // Plugin picker mapping: 1 wallpaper-through, 2 fixed, 3 custom, 4 wallpaper palette.
    for (String nativeJson : new String[]{
        AUTO.replace("\"coloringType\":1", "\"coloringType\":3").replace("\"primaryColor\":0", "\"primaryColor\":-16776961"),
        AUTO.replace("\"coloringType\":1", "\"coloringType\":4")}) {
      style(p, original);
      adapter.prepare(p);
      check(rendered.getValue() != original, "translucent mode starts overridden");
      StyleData custom = nativeStyle(nativeJson, PKG);
      style(p, custom);
      int writes = rendered.writes;
      adapter.prepare(p);
      check(rendered.getValue() == custom && saved.getValue() == custom
          && rendered.writes == writes, "non-translucent mode untouched after native change");
      state(p, 2);
      adapter.prepare(p);
      check(rendered.getValue() == custom && rendered.writes == writes, "non-translucent selection survives wake");
      state(p, 5);
    }
    for (StyleData s : new StyleData[]{
        nativeStyle(AUTO, "other.clock"), nativeStyle(AUTO.replace(":7", ":8"), PKG),
        nativeStyle(AUTO.replace("\"primaryColor\":0", "\"primaryColor\":42"), PKG),
        nativeStyle(AUTO.replace("\"coloringType\":1", "\"coloringType\":\"1\""), PKG),
        nativeStyle("malformed", PKG), nativeStyle("{}", PKG)}) {
      style(p, s);
      adapter.prepare(p);
      check(rendered.getValue() == s, "unsupported native data untouched");
    }
    style(p, original);
    StyleData fallback = nativeStyle(AUTO, PKG);
    rendered.setValue(fallback);
    adapter.prepare(p);
    check(rendered.getValue() == fallback, "non-native rendering copy untouched");
    style(p, original);
    adapter.prepare(p);
    check(rendered.getValue() != original, "active override again");
    StyleData changedAuto = nativeStyle(AUTO.replace("-9100749", "-2"), PKG);
    style(p, changedAuto);
    adapter.prepare(p);
    check(((StyleData) rendered.getValue()).getStyleData().contains("-2"), "new native automatic color used");
    state(p, 2);
    adapter.prepare(p);
    check(rendered.getValue() == changedAuto, "restore new original, not stale");
    ClassLoader cl = AodClockColorTest.class.getClassLoader();
    android.os.Build.MODEL = "other";
    android.os.Build.DISPLAY = "other";
    AodClockColorPolicy.install(cl);
    check(AodPolicy.featureBindingStatus().contains("backdrop-clock-color=unsupported-firmware"),
        "unsupported firmware binding");
    state(p, 5);
    com.ltpoxcos.xp.XposedBridge.call(ClockPlugin.class.getDeclaredMethod("render"), p);
    check(rendered.getValue() == changedAuto, "unsupported firmware leaves render alone");
    android.os.Build.MODEL = "CPH2747";
    android.os.Build.DISPLAY = "CPH2747_16.0.10.601(EX01)";
    AodClockColorPolicy.install(cl);
    check(AodPolicy.featureBindingStatus().contains("backdrop-clock-color=bound:1/1"),
        "exact firmware binding");
    com.ltpoxcos.xp.XposedBridge.call(ClockPlugin.class.getDeclaredMethod("render"), p);
    check(rendered.getValue() != changedAuto, "registered render callback applies copy");
    state(p, 2);
    com.ltpoxcos.xp.XposedBridge.call(ClockPlugin.class.getDeclaredMethod("render"), p);
    check(rendered.getValue() == changedAuto, "registered render callback restores original");
    System.out.println("PASS " + checks + " scoped clock color adapter assertions (OEM and JSON mocked)");
  }
}
