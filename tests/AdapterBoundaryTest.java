package com.ltpoxcos;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PowerManager;
import com.oplus.systemui.aod.aodclock.constant.AodData;
import com.oplus.systemui.aod.aodclock.constant.AodOptionsManager;
import com.oplus.systemui.aod.display.OplusWakeUpController;

/** Compare extracted policy decisions with the previous launcher logic and native AOD fallbacks. */
public final class AdapterBoundaryTest {
  private static int n;
  private static void yes(boolean condition, String reason) {
    n++;
    if (!condition) throw new AssertionError(reason);
  }

  private static int oldLauncher(boolean c86, boolean unlock) {
    if (!PowerManager.interactive || (KeyguardManager.locked && !(c86 && unlock))
        || PowerManager.powerSave || PowerManager.thermal != 0) return 0;
    if (c86 && unlock) return Math.min(165, Config.rate());
    int target = Config.animationRate();
    if (Config.launcherRate() > 0) target = Math.min(target, Config.launcherRate());
    else {
      AppProfiles.Rule rule = Config.profile("com.android.launcher");
      if (rule != null && rule.explicit())
        target = Math.min(target, rule.rate > 0 ? rule.rate : Config.rate());
    }
    return (!unlock || Config.lockRate() <= 0) ? target : Math.min(target, Config.lockRate());
  }

  private static int oldCos17(int target, boolean unlock) {
    if (unlock) {
      if (Config.unlockRate() <= 0) return 0;
      target = Math.min(target, Config.unlockRate());
      if (target > 120) return 0;
    }
    if (target > 120) {
      if (unlock || Config.launcherRate() != 165 || target != 165) return 0;
      AppProfiles.Rule rule = Config.profile("com.android.launcher");
      if (Config.fixed() || (rule != null && (rule.fixed()
          || (rule.explicit() && Config.profileRate("com.android.launcher") < target)))) return 0;
    }
    return target;
  }

  private static void launcher() {
    Context c = new Context();
    for (boolean c86 : new boolean[]{false,true})
      for (boolean unlock : new boolean[]{false,true})
        for (int state = 0; state < 16; state++) {
          PowerManager.interactive = (state & 1) == 0;
          KeyguardManager.locked = (state & 2) != 0;
          PowerManager.powerSave = (state & 4) != 0;
          PowerManager.thermal = (state & 8) != 0 ? 1 : 0;
          for (int anim : new int[]{0,60,90,120,144,165})
            for (int home : new int[]{0,90,120,165})
              for (int lock : new int[]{0,60})
                for (String rule : new String[]{"none","v90","v144"}) {
                  Config.animationHz=anim; Config.launcherHz=home; Config.lockHz=lock;
                  Config.profiles.clear();
                  if (!"none".equals(rule)) Config.profiles.put("com.android.launcher", AppProfiles.rule(rule));
                  int expected = oldLauncher(c86,unlock);
                  int actual = DynamicFramePolicy.launcherTarget(c,c86,unlock);
                  yes(actual == expected,"launcher eligibility");
                  yes(DynamicFramePolicy.limitLauncherTargetCos17(actual,!unlock,unlock)
                      == oldCos17(expected,unlock),"COS17 target");
                }
        }
    Config.profiles.clear();
    PowerManager.interactive=true; PowerManager.powerSave=false; PowerManager.thermal=0; KeyguardManager.locked=false;
    Context absent = new Context() {
      @Override public Object getSystemService(String key) { return null; }
    };
    yes(DynamicFramePolicy.launcherTarget(absent,false,false)==0,"missing native services");
  }

  private static void aod() throws Exception {
    Context c = new Context();
    AodData d = AodData.INSTANCE;
    AodOptionsManager opts = d.mAodOptionsMgr;
    yes(AodStateAdapterOplus.data(c)==d,"native data");
    for (boolean active : new boolean[]{false,true}) {
      d.mAodIsInShow=active; d.panoramic=active;
      PowerManager.interactive=!active;
      yes(AodAccess.showing(c)==(active?1:0),"native show");
      yes(AodAccess.panoramic(c)==active,"native panoramic");
      yes(AodAccess.asleep(c)==active,"native sleep");
    }
    for (int i=0;i<4;i++) {
      OplusWakeUpController.INSTANCE.isUpsideDown=(i&1)!=0;
      OplusWakeUpController.INSTANCE.proximityNear=(i&2)!=0;
      yes(AodAccess.pocketClear(c)==(i==0),"pocket guard");
    }
    for (int i=0;i<32;i++) {
      opts.enabled=(i&1)!=0; opts.full=(i&2)!=0; opts.energy=(i&4)!=0;
      opts.immediate=(i&8)!=0; opts.timed=(i&16)!=0;
      String expected=!opts.enabled?"aod-disabled":opts.full?"full-screen":
          (!opts.energy||opts.immediate||opts.timed)?"mode":null;
      yes(java.util.Objects.equals(AodAccess.partialPowerSaving(c),expected),"AOD mode guard");
    }
    d.mAodOptionsMgr=null;
    yes("no-options".equals(AodAccess.partialPowerSaving(c)),"missing options");
    d.mAodOptionsMgr=opts;
    yes(AodStateAdapterOplus.data(null)==null,"no native context");
    yes(AodAccess.showing(null)==-1 && !AodAccess.panoramic(null),"unknown state");
    yes(!AodAccess.asleep(null) && !AodAccess.pocketClear(null),"unknown safety state");
    yes("no-data".equals(AodAccess.partialPowerSaving(null)),"no mode data");
    yes(AodAccess.field(d,"mAodOptionsMgr",AodOptionsManager.class).get(d)==opts,"typed native field");
    try {
      AodAccess.field(d,"mAodOptionsMgr",String.class);
      throw new AssertionError("wrong field type allowed");
    } catch (NoSuchFieldException expected) { n++; }
  }

  public static void main(String[] args) throws Exception {
    launcher();
    aod();
    System.out.println("PASS "+n+" extracted launcher policy / native AOD boundary assertions");
  }
}
