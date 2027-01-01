package com.ltpoxcos;

import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.app.KeyguardManager;
import android.view.SurfaceControl;
import com.ltpoxcos.xp.XposedBridge;
import com.oplus.dynamicframerate.DynamicFrameRateManagerImpl;
import com.android.server.wm.OplusRefreshRatePolicyImpl;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Actual production callbacks invoked with the inspected COS17 signatures. */
public final class Cos17FrameRequestTest {
  private static final String KEY = "frtc_specific_framerate";
  private static int checks;
  private static void yes(boolean value, String what) {
    if (!value) throw new AssertionError(what);
    checks++;
  }
  private static void put(Class<?> type, String field, Object value) throws Exception {
    Field f = type.getDeclaredField(field); f.setAccessible(true); f.set(null,value);
  }
  private static final DynamicFrameRateManagerImpl nativeApi = new DynamicFrameRateManagerImpl();
  private static final Method METHOD;
  static {
    try {
      METHOD = DynamicFrameRateManagerImpl.class.getDeclaredMethod("setFrameRateNoContextInner",
          Object.class, SurfaceControl.Transaction.class, int.class, int.class, Bundle.class);
    } catch (Exception e) { throw new ExceptionInInitializerError(e); }
  }
  private static Bundle bundle(int rate) {
    Bundle b = new Bundle(); b.putInt(KEY,rate); b.putInt("other",42); return b;
  }
  private static void call(Object caller, int scene, int velocity, Bundle b) throws Exception {
    XposedBridge.call(METHOD,nativeApi,caller,null,scene,velocity,b);
  }
  private static int rate() {
    return nativeApi.lastBundle == null ? 0 : nativeApi.lastBundle.getInt(KEY,0);
  }
  private static void systemCall(Object caller, int requested, int expected, String why) throws Exception {
    Bundle original = bundle(requested);
    call(caller,20201,-1,original);
    yes(rate()==expected,why);
    yes(original.getInt(KEY,0)==requested && nativeApi.lastBundle.getInt("other",0)==42,"bundle preserved");
  }
  public static void main(String[] args) throws Exception {
    String mode=args[0];
    Build.MODEL="CPH2747";
    Build.VERSION.SDK_INT=mode.equals("oos16")?36:37;
    Build.DISPLAY=mode.equals("oos16")?"CPH2747_16.0.10.601(EX01)":
        mode.equals("unsupported")?"CPH2747_17.0.2.302(EX01)":"CPH2747_17.0.2.301(EX01)";
    ClassLoader cl=Cos17FrameRequestTest.class.getClassLoader();
    yes(OpFrameRequest.cos17TestBuild("CPH2747","CPH2747_17.0.2.301(EX01)",37),"exact COS17");
    yes(!OpFrameRequest.cos17TestBuild("CPH2747","CPH2747_17.0.2.301(EX02)",37),"wrong branch");
    yes(!OpFrameRequest.cos17TestBuild("CPH2745","CPH2747_17.0.2.301(EX01)",37),"wrong model");
    yes(!OpFrameRequest.cos17TestBuild("CPH2747","CPH2747_17.0.2.301(EX01)",36),"wrong SDK");
    yes(!OpFrameRequest.cos17TestBuild("CPH2747",null,37),"missing build");
    yes(OpFrameRequest.supported("CPH2745","CPH2745_17.0.2.301",37),"original C86 retained");
    if (mode.equals("cos17-launcher")) {
      OpFrameRequest.installCos17Launcher(cl);
      OpFrameRequest.installCos17Launcher(cl); // duplicate must not reinstall
      Object caller=Class.forName("lf");
      Config.animationHz=90;Config.launcherHz=90;
      call(caller,20201,-1,null);yes(rate()==90,"launcher90");
      Config.animationHz=60;call(caller,20201,-1,null);yes(rate()==60,"launcher60");
      Config.animationHz=120;Config.launcherHz=120;call(caller,20201,-1,null);yes(rate()==120,"launcher120");
      Config.animationHz=165;Config.launcherHz=120;call(caller,20201,-1,null);yes(rate()==120,"launcher cap");
      Config.launcherHz=165;call(caller,20201,-1,null);yes(rate()==165,"explicit high");
      Config.launcherHz=0;call(caller,20201,-1,null);yes(rate()==0,"no implicit high");
      Config.launcherHz=165;
      Config.profiles.put("com.android.launcher",AppProfiles.rule("v90"));
      call(caller,20201,-1,null);yes(rate()==0,"explicit lower launcher profile preserved");
      Config.profiles.clear();
      Config.flags.put("disable_ltpo",true);call(caller,20201,-1,null);yes(rate()==0,"fixed");
      Config.flags.put("disable_ltpo",false);
      call(caller,20201,-2,null);yes(rate()==0&&nativeApi.lastVelocity==-2,"release");
      Bundle vendor=bundle(120);call(caller,20201,-1,vendor);yes(nativeApi.lastBundle==vendor,"vendor bundle untouched");
      call(Object.class,20201,-1,null);yes(rate()==0,"wrong caller");
      call(caller,20301,-1,null);yes(rate()==0,"wrong scene");
      call(caller,20202,-1,null);yes(rate()==0,"no workspace high");
      Config.animationHz=90;Config.lockHz=60;
      call(caller,20202,-1,null);yes(rate()==60,"unlocked workspace respects lock cap");
      KeyguardManager.locked=true;call(caller,20201,-1,null);yes(rate()==0,"keyguard");KeyguardManager.locked=false;
      PowerManager.thermal=1;call(caller,20201,-1,null);yes(rate()==0,"thermal");PowerManager.thermal=0;
      PowerManager.powerSave=true;call(caller,20201,-1,null);yes(rate()==0,"battery saver");PowerManager.powerSave=false;
      Config.ready=false;call(caller,20201,-1,null);yes(rate()==0,"config not ready");Config.ready=true;
      Config.flags.put("refresh",false);call(caller,20201,-1,null);yes(rate()==0,"master off");
      Config.flags.put("refresh",true);Config.animationHz=0;call(caller,20201,-1,null);yes(rate()==0,"system animation");
      Config.animationHz=144;call(caller,20201,-1,null);yes(rate()==0,"unverified rate");
    } else {
      OpFrameRequest.installCos17Launcher(cl); // must be a no-op on both controls
      if (!mode.equals("cos17-system")) {
        call(Class.forName("lf"),20201,-1,null);yes(rate()==0,"no launcher on control builds");
      }
      OpFrameRequest.install(cl,false);
      Object caller=new OplusRefreshRatePolicyImpl();
      put(AdaptivePolicy.class,"ready",true);
      put(AdaptivePolicy.class,"interactive",true);
      put(AdaptivePolicy.class,"recentsProtectedSurface",false);
      put(AdaptivePolicy.class,"panelState",WakeGate.PanelState.ON);
      put(AdaptivePolicy.class,"context",new android.content.Context());
      put(AnimationPolicy.class,"thermalHook",true);
      put(AnimationPolicy.class,"thermalKnown",true);
      put(AnimationPolicy.class,"thermalMax",Float.POSITIVE_INFINITY);
      Config.animationHz=90;
      systemCall(caller,120,mode.equals("unsupported")?120:90,"native lower");
      Config.animationHz=165;
      systemCall(caller,120,mode.equals("cos17-system")?165:120,"high only on inspected build");
      if (mode.equals("cos17-system")) {
        Config.animationHz=60;systemCall(caller,120,60,"native60");
        Config.animationHz=120;systemCall(caller,120,120,"native120");
        Config.animationHz=165;systemCall(caller,90,90,"non-120 native request");
        systemCall(new Object(),120,120,"wrong caller");
        call(caller,20201,-2,bundle(0));yes(rate()==0&&nativeApi.lastVelocity==-2,"release");
        yes(OpFrameRequest.status().contains("nativeStarts:5")
            && OpFrameRequest.status().contains("nativeHighAccepted:1")
            && OpFrameRequest.status().contains("nativeEnds:1")
            && OpFrameRequest.status().contains("nativeEndAccepted:1"),"natural starts/releases only; wrong caller ignored");
        nativeApi.accept=false;
        call(caller,20201,-2,bundle(0));
        yes(OpFrameRequest.status().contains("nativeEnds:2")
            && OpFrameRequest.status().contains("nativeEndAccepted:1")
            && OpFrameRequest.status().contains("nativeLastEnd:rejected@"),"rejected release observed without manufacturing retry");
        nativeApi.accept=true;
        Config.animationHz=165;
        systemCall(caller,120,165,"new accepted high after rejected end");
        yes(OpFrameRequest.status().contains("nativeHighAccepted:2")
            && OpFrameRequest.status().contains("nativeLastStart:165/accepted@"),"high native start result");

        call(caller,20202,-1,bundle(120));yes(rate()==120,"system unlock untouched");
        put(AnimationPolicy.class,"thermalMax",120f);systemCall(caller,120,120,"thermal vote");
        put(AnimationPolicy.class,"thermalMax",Float.POSITIVE_INFINITY);
        put(AdaptivePolicy.class,"ime",true);systemCall(caller,120,120,"IME request");put(AdaptivePolicy.class,"ime",false);
        put(AdaptivePolicy.class,"recentsProtectedSurface",true);systemCall(caller,120,120,"protected surface");put(AdaptivePolicy.class,"recentsProtectedSurface",false);
        Config.flags.put("disable_ltpo",true);systemCall(caller,120,120,"fixed");Config.flags.put("disable_ltpo",false);
        PowerManager.powerSave=true;systemCall(caller,120,120,"battery saver");PowerManager.powerSave=false;
        Config.flags.put("refresh",false);systemCall(caller,120,120,"master off");
      }
    }
    if (mode.equals("cos17-launcher")) yes(OpFrameRequest.status().contains("nativeStarts:0")
        && OpFrameRequest.status().contains("nativeEnds:0"),"launcher-only callback never recorded as system");
    else if (!mode.equals("cos17-system")) yes(!OpFrameRequest.status().contains("nativeStarts:"),"controls unchanged");
    System.out.println("PASS "+checks+" COS17 dynamic-frame assertions ("+mode+")");
  }
}
