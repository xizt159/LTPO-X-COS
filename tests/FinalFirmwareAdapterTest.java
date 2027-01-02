package com.ltpoxcos;

import com.ltpoxcos.xp.XposedBridge;
import com.android.server.wm.OplusRefreshRateDCController;
import com.android.server.wm.OplusRefreshRatePolicyImpl;
import com.oplus.vrr.OPlusExternalRefreshRateManager;
import java.lang.reflect.Method;

/** Exercise the final extracted native rate discovery, DC and picker boundaries. */
public final class FinalFirmwareAdapterTest {
  private static int n;
  private static void yes(boolean condition, String reason) {
    n++;
    if (!condition) throw new AssertionError(reason);
  }

  private static void picker() {
    ClassLoader cl = FinalFirmwareAdapterTest.class.getClassLoader();
    yes(RatePickerAdapterOplus.discover(cl),"known mapping");
    for (int[] pair : new int[][]{{60,2},{90,1},{120,3},{144,4},{165,7},{185,8}}) {
      yes(RatePickerAdapterOplus.mappedRate(pair[0]),"rate discovered");
      yes(RatePickerAdapterOplus.rateId(pair[0])==pair[1],"native ID retained");
    }
    yes(!RatePickerAdapterOplus.mappedRate(1),"no invented ID");
    try {
      RatePickerAdapterOplus.rateIds().put(1,99);
      throw new AssertionError("map mutable");
    } catch (UnsupportedOperationException expected) { n++; }
    yes("".equals(RatePickerAdapterOplus.candidatePackage(null)),"missing owner");
    yes(RatePickerAdapterOplus.candidateWindowRequestRate(null)==-1,"missing native request");
    OplusRefreshRatePolicyImpl policy=new OplusRefreshRatePolicyImpl();
    policy.mPickRefreshRateData.name="com.test.reader";
    yes("com.test.reader".equals(RatePickerAdapterOplus.candidatePackage(policy.mPickRefreshRateData)),"owner");
    yes(RatePickerAdapterOplus.explicitUserOverrideRate(policy,"com.test.reader",3)==0,"native default");
    policy.mConfigs.override=3;
    yes(RatePickerAdapterOplus.explicitUserOverrideRate(policy,"com.test.reader",3)==3,"explicit native cap");
    yes(RatePickerAdapterOplus.explicitUserOverrideRate(null,"com.test.reader",3)==-1,"unknown policy");
    ClassLoader absent = new ClassLoader(cl) {
      @Override protected Class<?> loadClass(String name,boolean resolve) throws ClassNotFoundException {
        if (name.equals("com.android.server.wm.OplusRefreshRateUtils")) throw new ClassNotFoundException(name);
        return super.loadClass(name,resolve);
      }
    };
    yes(!RatePickerAdapterOplus.discover(absent),"unknown firmware signature");
    yes(RatePickerAdapterOplus.status().equals("adapter-error:ClassNotFoundException"),"native failure label");
    yes(RatePickerAdapterOplus.discover(cl),"recovery");
  }

  private static void dc() throws Exception {
    ClassLoader cl = FinalFirmwareAdapterTest.class.getClassLoader();
    DcRateAdapterOplus.installRateCap(cl);
    DcRateAdapterOplus.installBrightnessPreserve(cl);
    OplusRefreshRateDCController dc = new OplusRefreshRateDCController();
    Method set = dc.getClass().getDeclaredMethod("setLimitMaxRefreshRateId",int.class);
    Method get = dc.getClass().getDeclaredMethod("getDCLimitRefreshRateId",int.class);
    Config.flags.put("low_light",false);
    XposedBridge.call(set,dc,3);
    yes(dc.limit==3 && (Integer)XposedBridge.call(get,dc,7)==3,"native rate cap preserved");
    Config.flags.put("low_light",true);
    XposedBridge.call(set,dc,3);
    yes(dc.limit==0 && (Integer)XposedBridge.call(get,dc,7)==7,"existing no-cap sentinel");
    Config.flags.put("low_light",false);
    DcRateAdapterOplus.refresh();
    yes(dc.limit==3 && (Integer)XposedBridge.call(get,dc,7)==3,"original limit restored");
    OPlusExternalRefreshRateManager manager = new OPlusExternalRefreshRateManager();
    Method reset = manager.getClass().getDeclaredMethod("handleDcModeStatus");
    XposedBridge.call(reset,manager);
    yes(manager.resetWrites==1,"native brightness behavior when disabled");
    Config.flags.put("low_light",true);
    XposedBridge.call(reset,manager);
    yes(manager.resetWrites==1,"existing bounded DC reset guard");
    manager.mCurrentEPMode=1;
    XposedBridge.call(reset,manager);
    yes(manager.resetWrites==2,"other mode untouched");
    manager.mCurrentEPMode=2;manager.mIsGameDcFpsEnable=false;
    XposedBridge.call(reset,manager);
    yes(manager.resetWrites==3,"native inactive DC untouched");
    manager.mIsGameDcFpsEnable=true;manager.mStateLock=null;
    XposedBridge.call(reset,manager);
    yes(manager.resetWrites==4,"unknown lock untouched");
    Config.flags.clear();
  }

  public static void main(String[] args) throws Exception {
    picker(); dc();
    System.out.println("PASS "+n+" native rate-picker / DC adapter assertions");
  }
}
