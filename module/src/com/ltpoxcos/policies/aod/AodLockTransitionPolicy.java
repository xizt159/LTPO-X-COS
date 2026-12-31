package com.ltpoxcos;

import android.content.Context;
import com.ltpoxcos.xp.XC_MethodHook;
import static com.ltpoxcos.AodAccess.field;

/** Opt-in, firmware-specific adjustment of the native Workshop transition client duration. */
final class AodLockTransitionPolicy {
  private static final String DISPLAY = "com.oplus.systemui.aod.display.AODDisplayUtil";
  private static final String REASON = "PROCESS_TYPE_WORKSHOP_DIMMING";
  private static final int OBSERVED_DURATION = 2200;
  // Device trial: first pauses measured at 596–686ms across eight captures.
  // 1200ms leaves at least 514ms against these samples, not a worst-case bound.
  // Keep the feature default-off and retain all native transition guards.
  private static final int SHORTER_DURATION = 1200;

  private AodLockTransitionPolicy() {}

  static void install(ClassLoader cl) {
    if (!AodAccess.verifiedWorkshopFirmware()) {
      AodPolicy.recordFeatureBinding("initial-aod", "unsupported-firmware");
      return;
    }
    boolean bound = AodPolicy.hook(cl, DISPLAY, "requestScreenStateWhileDreamingStart",
        void.class, new Class<?>[] {int.class, String.class, boolean.class}, new XC_MethodHook() {
          @Override
          protected void beforeHookedMethod(MethodHookParam p) {
            if (!Config.snapshotReady() || !REASON.equals(p.args[1])) return;
            boolean shorten = Config.aod("shorten_initial_aod");
            boolean trace = Config.on("aod") && AodLockTransitionTrace.enabled();
            if (!shorten && !trace) return;
            // Native signature's final argument is reshowWhileDreaming, not an enable flag.
            // onDreamingStart(false) is the ordinary lock path; true skips the native client.
            if (!Boolean.FALSE.equals(p.args[2])) {
              return;
            }
            if (!Integer.valueOf(OBSERVED_DURATION).equals(p.args[0])) {
              return;
            }
            String guard = guardReason(p.thisObject);
            if (guard != null) {
              return;
            }
            // Native client expiry resumes the paused native mask; the original wake-lock
            // duration, screen-state requests, mask timings and fingerprint gates are unchanged.
            if (shorten) p.args[0] = SHORTER_DURATION;
            if (trace) AodLockTransitionTrace.begin(p.thisObject, (Integer) p.args[0]);
          }
        });
    AodPolicy.recordFeatureBinding("initial-aod", bound ? "bound:1/1" : "hook-failed");
    if (bound) AodLockTransitionTrace.install(cl, DISPLAY);
  }

  private static String guardReason(Object display) {
    try {
      if (field(display, "mOriginalSleepReason", int.class).getInt(display) != 4
          || field(display, "mAODProcessType", int.class).getInt(display) != 2001
          || field(display, "mPerformAodType", int.class).getInt(display) != 2
          || field(display, "mDozeWithOffPolicy", int.class).getInt(display) != 0
          || !field(display, "mIsAodProcessTypeInit", boolean.class).getBoolean(display)
          || field(display, "mKgShowingWhileGoingToSleep", boolean.class).getBoolean(display)
          || field(display, "reshowDreamWhileDreaming", boolean.class).getBoolean(display))
        return "transition";
      if (field(display, "mFPDelayAuth", boolean.class).getBoolean(display))
        return "fingerprint";
      if (field(display, "mWindowAlreadyShown", boolean.class).getBoolean(display))
        return "window-shown";
      Context context = (Context) field(display, "mContext", Context.class).get(display);
      if (context == null) return "no-context";
      return AodAccess.partialPowerSaving(context);
    } catch (Throwable unavailable) {
      // Missing or changed vendor fields/methods must leave the native request untouched.
      return "unavailable";
    }
  }

}
