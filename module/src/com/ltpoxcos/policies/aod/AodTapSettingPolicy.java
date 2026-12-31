package com.ltpoxcos;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import com.ltpoxcos.xp.XposedHelpers;

/** Verified OEM native double-tap setting; no writes to the shared screen-off gesture switch. */
final class AodTapSettingPolicy {
  private static final String KEY = "oplus_customize_gesture_double_touch_on";
  private static final String JOURNAL = "aod_tap_override";
  private static String lastStatus;

  private AodTapSettingPolicy() {}

  static void install(boolean hooksReady) {
    if (!AodAccess.verifiedWorkshopFirmware()) {
      AodPolicy.recordFeatureBinding("tap-native-setting", "unsupported-firmware");
      return;
    }
    // Config listeners run on the existing config-loader worker, not a gesture/render thread.
    Config.listenLoaded(() -> sync(hooksReady));
  }

  private static void sync(boolean hooksReady) {
    Context context = Config.context();
    if (context == null || !Config.snapshotReady()) return;
    String status;
    try {
      if (!ownerUser()) status = "unsupported-user";
      else if (context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
          != PackageManager.PERMISSION_GRANTED) status = "permission-denied";
      else {
        String result = NativeTapOverride.sync(
            hooksReady && Config.aod("block_tap"), new SecureAccess(context.getContentResolver()));
        status = !hooksReady ? "unsupported-hooks"
            : "unsupported-value".equals(result) || "journal-exists".equals(result)
                ? result : "bound:" + result;
      }
    } catch (Throwable error) {
      // Preserve the durable journal on any failed read/write/restore. No timed retries.
      status = "error:" + error.getClass().getSimpleName();
    }
    if (!status.equals(lastStatus)) {
      lastStatus = status;
      AodPolicy.recordFeatureBinding("tap-native-setting", status);
      DiagnosticsReporter.publish(context, "systemui", "aodDiagnostics=4," + AodPolicy.hookStatus());
    }
  }

  private static boolean ownerUser() throws Exception {
    // SystemUI is normally hosted in user 0 even when a secondary user is active.
    // Avoid applying or restoring the owner's setting from a different active user.
    if (android.os.Process.myUid() >= 100000) return false;
    Object active = XposedHelpers.callStaticMethod(
        Class.forName("android.app.ActivityManager"), "getCurrentUser");
    return Integer.valueOf(0).equals(active);
  }

  private static final class SecureAccess implements NativeTapOverride.Access {
    private final ContentResolver resolver;

    SecureAccess(ContentResolver resolver) {
      this.resolver = resolver;
    }

    private Bundle journal(String operation, Bundle extras) {
      Bundle result = resolver.call(Config.URI, JOURNAL, operation, extras);
      if (result == null) throw new IllegalStateException("Native tap journal unavailable");
      return result;
    }

    @Override public String original() {
      return journal("read", null).getString("original", null);
    }

    @Override public String current() {
      return Settings.Secure.getString(resolver, KEY);
    }

    @Override public boolean claim(String original) {
      Bundle extras = new Bundle();
      extras.putString("original", original);
      return journal("claim", extras).getBoolean("claimed", false);
    }

    @Override public void disown() {
      journal("disown", null);
    }

    @Override public void clear() {
      journal("clear", null);
    }

    @Override public void write(String value) {
      if (!Settings.Secure.putString(resolver, KEY, value))
        throw new IllegalStateException("Native tap setting write failed");
    }
  }
}
