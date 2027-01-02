package com.ltpoxcos;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PowerManager;

/** Shared dynamic-frame target selection; protocol binding and error handling stay in adapters. */
final class DynamicFramePolicy {
    private DynamicFramePolicy() {}

    /** Existing inspected COS17 launcher eligibility; native scene already validated. */
    static int limitLauncherTargetCos17(int target, boolean switching, boolean unlock) {
        if (unlock) {
            if (Config.unlockRate() <= 0) return 0;
            target = Math.min(target, Config.unlockRate());
            if (target > 120) return 0;
        }
        // Only an explicit launcher165 selection may raise the native request.
        if (target > 120) {
            if (!switching || Config.launcherRate() != 165 || target != 165) return 0;
            AppProfiles.Rule rule = Config.profile("com.android.launcher");
            if (Config.fixed() || (rule != null && (rule.fixed()
                || (rule.explicit() && Config.profileRate("com.android.launcher") < target))))
                return 0;
        }
        return target;
    }

    static int launcherTarget(Context context, boolean c86, boolean unlock) {
        PowerManager powerManager = (PowerManager) context.getSystemService("power");
        KeyguardManager keyguardManager = (KeyguardManager) context.getSystemService("keyguard");
        if (powerManager == null || keyguardManager == null || !powerManager.isInteractive() || ((keyguardManager.isKeyguardLocked() && !(c86 && unlock)) || powerManager.isPowerSaveMode() || powerManager.getCurrentThermalStatus() != 0)) {
            return 0;
        }
        if (c86 && unlock) {
            return Math.min(165, Config.rate());
        }
        int iAnimationRate = Config.animationRate();
        int iLauncherRate = Config.launcherRate();
        if (iLauncherRate > 0) {
            iAnimationRate = Math.min(iAnimationRate, iLauncherRate);
        } else {
            AppProfiles.Rule ruleProfile = Config.profile("com.android.launcher");
            if (ruleProfile != null && ruleProfile.explicit()) {
                iAnimationRate = Math.min(iAnimationRate, ruleProfile.rate > 0 ? ruleProfile.rate : Config.rate());
            }
        }
        return (!unlock || Config.lockRate() <= 0) ? iAnimationRate : Math.min(iAnimationRate, Config.lockRate());
    }
}
