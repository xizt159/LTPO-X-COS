package com.ltpoxcos;
import android.os.*;import android.util.SparseArray;import com.ltpoxcos.xp.*;import java.lang.reflect.*;import com.android.server.display.mode.*;
public class AppPolicyTest {
 static int checks;static void yes(boolean b){checks++;if(!b)throw new AssertionError("app policy "+checks);}static void set(String n,Object v)throws Exception{Field f=AdaptivePolicy.class.getDeclaredField(n);f.setAccessible(true);f.set(null,v);}static Object get(String n)throws Exception{Field f=AdaptivePolicy.class.getDeclaredField(n);f.setAccessible(true);return f.get(null);}
 static final class TestRange {final float min,max;TestRange(float lo,float hi){min=lo;max=hi;}}
 static final class TestRanges {final TestRange physical,render;TestRanges(float physicalMax,float renderMax){physical=new TestRange(0,physicalMax);render=new TestRange(0,renderMax);}}
 static final class TestSpecs {final TestRanges primary,appRequest;TestSpecs(){this(165,165);}TestSpecs(float physical,float render){primary=new TestRanges(physical,render);appRequest=new TestRanges(144,165);}}
 static void scene(String pkg,boolean full)throws Exception{Class<?> c=Class.forName("com.ltpoxcos.AdaptivePolicy$Scene");Constructor<?> ctor=c.getDeclaredConstructor(String.class,int.class,boolean.class,boolean.class);ctor.setAccessible(true);Method m=AdaptivePolicy.class.getDeclaredMethod("scene",c);m.setAccessible(true);m.invoke(null,ctor.newInstance(pkg,42,false,full));}
 static boolean hasRate(Object o,float min,float max){if(o instanceof RateVote){RateVote r=(RateVote)o;return r.min==min&&Math.abs(r.max-max)<.02f;}if(o instanceof CombinedVote)for(Object v:((CombinedVote)o).mVotes)if(hasRate(v,min,max))return true;return false;}
 public static void main(String[] args)throws Exception{
  Method discover=Hook.class.getDeclaredMethod("hasExpectedRateMap",ClassLoader.class);discover.setAccessible(true);yes((Boolean)discover.invoke(null,AppPolicyTest.class.getClassLoader()));yes(Hook.rateMapStatus().startsWith("ready:"));ClassLoader missingRateUtils=new ClassLoader(AppPolicyTest.class.getClassLoader()){@Override protected Class<?> loadClass(String name,boolean resolve)throws ClassNotFoundException{if(name.equals("com.android.server.wm.OplusRefreshRateUtils"))throw new ClassNotFoundException(name);return super.loadClass(name,resolve);}};yes(!(Boolean)discover.invoke(null,missingRateUtils));yes(Hook.rateMapStatus().equals("adapter-error:ClassNotFoundException"));yes((Boolean)discover.invoke(null,AppPolicyTest.class.getClassLoader()));
  Method aodHook=AodPolicy.class.getDeclaredMethod("hook",ClassLoader.class,String.class,String.class,Class.class,Class[].class,XC_MethodHook.class);aodHook.setAccessible(true);aodHook.invoke(null,AppPolicyTest.class.getClassLoader(),"java.lang.String","notARealMethod",void.class,new Class<?>[0],new XC_MethodHook(){});yes(AodPolicy.hookStatus().contains("failures=1"));yes(AodPolicy.hookStatus().contains("NoSuchMethodException"));aodHook.invoke(null,AppPolicyTest.class.getClassLoader(),"java.lang.String","toString",String.class,new Class<?>[0],new XC_MethodHook(){});yes(AodPolicy.hookStatus().contains("exactHooks=1/2,failures=1"));Field systemMode=Hook.class.getDeclaredField("selectedSettingMode");systemMode.setAccessible(true);systemMode.setInt(null,3);
  TestSpecs specs=new TestSpecs();AdaptivePolicy.clampResolvedRanges(specs,120);yes(specs.primary.physical.max==120&&specs.primary.render.max==120);yes(specs.appRequest.physical.max==120&&specs.appRequest.render.max==120);
  Config.flags.put("app_policies",true);Config.flags.put("video",false);Config.flags.put("ime",false);Config.hz=120;Config.profiles=AppProfiles.parse("com.test.fixed=f165;com.test.variable=v90;com.test.follow=follow;com.test.system=system");
  for(int rate:new int[]{165,144,120,90,60})for(String mode:new String[]{"f","v"}){AppProfiles.Rule r=AppProfiles.rule(mode+rate);yes(r!=null&&r.rate==rate&&r.fixed()==mode.equals("f"));}for(String bad:new String[]{"f55","v48","f0165","F165","f+165","fixed165","v-1",""})yes(AppProfiles.rule(bad)==null);yes(AppProfiles.packageName("com.test.app"));yes(!AppProfiles.packageName("com.test;other"));yes(!AppProfiles.packageName("com\\test"));yes(AppProfiles.parse("com.test.one=f90;com.test.two=invalid").size()==1);
  AdaptivePolicy.install(AppPolicyTest.class.getClassLoader());DisplayModeDirector director=new DisplayModeDirector();set("context",new android.content.Context());set("director",director);set("ready",true);Object thermal=new Object(),fod=new Object(),nativePeak=new Object();director.mVotesStorage.votes.put(9,nativePeak);director.mVotesStorage.votes.put(10,nativePeak);director.mVotesStorage.votes.put(21,thermal);director.mVotesStorage.votes.put(24,fod);Method votes=VotesStorage.class.getDeclaredMethod("getVotes",int.class);Method recompute=AdaptivePolicy.class.getDeclaredMethod("recompute");recompute.setAccessible(true);int ceilingPriority=(Integer)get("priority");
  Method watchCamera=AdaptivePolicy.class.getDeclaredMethod("watchCameraActivity",android.content.Context.class);watchCamera.setAccessible(true);watchCamera.invoke(null,new android.content.Context());Config.cameraHz=90;scene("com.test.camera",true);yes((Integer)get("cap")==120);android.app.AppOpsManager.listener.onOpActiveChanged("android:camera",42,"com.test.camera",true);recompute.invoke(null);yes((Integer)get("cap")==90);android.app.AppOpsManager.listener.onOpActiveChanged("android:camera",42,"com.test.camera",false);recompute.invoke(null);yes((Integer)get("cap")==120);Config.cameraHz=0;
  Config.flags.put("disable_ltpo",true);scene("com.test.other",true);yes(Config.effectiveRate()==120&&!Config.explicitProfile());SparseArray<?> globalCap=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(hasRate(globalCap.get(ceilingPriority),0,120.01f));Config.hz=60;scene("com.test.other",true);SparseArray<?> lowGlobalCap=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(hasRate(lowGlobalCap.get(ceilingPriority),0,60.01f));Config.hz=120;scene("com.test.other",true);scene("com.test.variable",true);yes(Config.effectiveRate()==90&&!Config.fixed());SparseArray<?> copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(copy.get(9)==null);yes(copy.get(21)==thermal&&copy.get(24)==fod);yes(hasRate(copy.get(10),0,90.01f));yes(!hasRate(copy.get(10),90,90.01f));yes(director.mVotesStorage.votes.get(9)==nativePeak&&director.mVotesStorage.votes.get(10)==nativePeak);
  scene("com.test.fixed",true);yes(Config.effectiveRate()==165&&Config.fixed());NativeIdlePolicy.install(AppPolicyTest.class.getClassLoader());com.oplus.vrr.OPlusExternalRefreshRateManager manager=new com.oplus.vrr.OPlusExternalRefreshRateManager();Method touch=manager.getClass().getDeclaredMethod("handleTouchIdleConfig",boolean.class);XposedBridge.call(touch,manager,false);com.oplus.vrr.bean.TouchIdleBean sent=com.oplus.vrr.OPlusSurfaceFlingerController.sent;yes(!sent.mEnable&&!sent.mHwEnable&&!sent.mSwEnable);yes(manager.mTouchIdleBean.mEnable&&manager.mTouchIdleBean.mHwEnable&&manager.mTouchIdleBean.mSwEnable);yes(sent!=manager.mTouchIdleBean);set("ime",true);NativeIdlePolicy.refresh();sent=com.oplus.vrr.OPlusSurfaceFlingerController.sent;yes(sent.mEnable&&sent.mSwEnable);set("ime",false);NativeIdlePolicy.refresh();yes(!com.oplus.vrr.OPlusSurfaceFlingerController.sent.mEnable);scene("com.test.variable",true);yes(com.oplus.vrr.OPlusSurfaceFlingerController.sent.mEnable&&com.oplus.vrr.OPlusSurfaceFlingerController.sent.mHwEnable);scene("com.test.fixed",true);copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(hasRate(copy.get(10),165,165.01f));yes(!hasRate(copy.get(ceilingPriority),0,120.01f));yes(copy.get(21)==thermal&&copy.get(24)==fod);
  set("ime",true);set("cap",60);copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(!hasRate(copy.get(10),165,165.01f));yes(hasRate(copy.get(20),0,60.01f));set("ime",false);
  scene("com.test.other",true);Config.hz=90;Config.flags.put("battery_saver_cap",true);set("cap",90);copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(hasRate(copy.get(20),0,90.01f));yes(hasRate(copy.get(10),0,90.01f));
  BatteryDisplayPolicy.updateBatterySaver(true);recompute.invoke(null);yes((Integer)get("cap")==60);copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(hasRate(copy.get(20),0,60.01f));BatteryDisplayPolicy.updateBatterySaver(false);Config.flags.put("battery_saver_cap",false);Config.hz=120;
  set("launcherPackages",java.util.Collections.singleton("com.oplus.launcher"));yes(AdaptivePolicy.isLauncherPackage("com.oplus.launcher"));yes(!AdaptivePolicy.isLauncherPackage("com.android.systemui"));Config.animationHz=165;Config.launcherHz=0;set("launcherPackages",java.util.Collections.singleton("com.test.launcher"));scene("com.test.launcher",true);yes((Integer)get("cap")==165&&(Boolean)get("animationOverrideActive"));copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(hasRate(copy.get(10),0,165.01f));Method animationTarget=AnimationPolicy.class.getDeclaredMethod("targetRate");animationTarget.setAccessible(true);yes((Integer)animationTarget.invoke(null)==165);
  Config.launcherHz=120;scene("com.test.launcher",true);yes((Integer)get("cap")==120);yes((Integer)animationTarget.invoke(null)==120);
  Config.launcherHz=165;scene("com.test.launcher",true);yes((Integer)get("cap")==165&&!((Boolean)get("animationOverrideActive")));yes((Integer)animationTarget.invoke(null)==165);
  Config.profiles=AppProfiles.parse("com.test.launcher=v120");scene("com.test.launcher",true);yes((Integer)get("cap")==165);yes(AdaptivePolicy.hasSpecialRateFor("com.test.launcher"));yes(AdaptivePolicy.rateForPackage("com.test.launcher")==165);yes(AdaptivePolicy.configuredSceneRate()==165);
  Method defaultRateHook=Hook.class.getDeclaredMethod("hookDefaultWindowRate",ClassLoader.class);defaultRateHook.setAccessible(true);defaultRateHook.invoke(null,AppPolicyTest.class.getClassLoader());com.android.server.wm.OplusRefreshRatePolicyImpl pickerPolicy=new com.android.server.wm.OplusRefreshRatePolicyImpl();pickerPolicy.mPickRefreshRateData.name="com.test.launcher";yes((Integer)XposedBridge.call(pickerPolicy.getClass().getDeclaredMethod("getWindowPreferredModeId",int.class),pickerPolicy,3)==7);
  Config.launcherHz=0;Config.profiles=AppProfiles.parse("com.test.launcher=v90");scene("com.test.launcher",true);yes((Integer)get("cap")==90&&!((Boolean)get("animationOverrideActive")));yes((Integer)animationTarget.invoke(null)==90);
  Config.profiles=AppProfiles.parse("com.test.fixed=f165;com.test.variable=v90;com.test.follow=follow;com.test.system=system");Config.launcherHz=0;set("launcherPackages",java.util.Collections.emptySet());scene("com.test.other",true);
  scene("com.test.follow",true);yes(Config.effectiveRate()==120&&!Config.fixed());Config.hz=144;scene("com.test.follow",true);yes(Config.effectiveRate()==144&&!Config.fixed());scene("com.test.fixed",false);yes(Config.effectiveRate()==144);scene("com.test.system",true);yes(!Config.explicitProfile()&&!Config.fixed());copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(copy.get(9)==nativePeak);scene("com.test.other",true);yes(Config.effectiveRate()==144&&Config.fixed());
  Config.flags.put("app_policies",false);scene("com.test.fixed",true);yes(Config.effectiveRate()==144);Config.flags.put("refresh",false);copy=(SparseArray<?>)XposedBridge.call(votes,director.mVotesStorage,0);yes(copy.get(10)==nativePeak);yes(copy.get(21)==thermal);
  Config.flags.put("refresh",true);Config.flags.put("app_policies",true);Config.profiles=AppProfiles.parse("com.test.variable=v90;com.test.fixed=f90");Method preferredRate=pickerPolicy.getClass().getDeclaredMethod("getWindowPreferredModeId",int.class);scene("com.test.variable",true);pickerPolicy.mPickRefreshRateData.name="com.test.variable";yes((Integer)XposedBridge.call(preferredRate,pickerPolicy,4)==4);scene("com.test.fixed",true);pickerPolicy.mPickRefreshRateData.name="com.test.fixed";yes((Integer)XposedBridge.call(preferredRate,pickerPolicy,4)==1);
  yes(Hook.bindingStatus().contains("native-idle.configure=bound:1"));
  yes(Hook.bindingStatus().contains("native-idle.backlight-recheck=bound:1"));
  yes(Hook.bindingStatus().contains("video-idle.input="));
  NativeReservePolicy.install(AppPolicyTest.class.getClassLoader());
  yes(Hook.bindingStatus().contains("native-reserve.panel-write=adapter-error:ClassNotFoundException"));
  yes(Hook.bindingStatus().contains("native-reserve.config=bound:1"));
  AnimationPolicy.install(AppPolicyTest.class.getClassLoader());
  String animationStatus=AnimationPolicy.status();
  yes(animationStatus.contains("requestBinding:bound:1"));
  yes(animationStatus.contains("boostBinding:bound:1"));
  yes(animationStatus.contains("launcherRateIdBinding:bound:1"));
  yes(animationStatus.contains("defaultMaxBinding:bound:1"));
  Method diagnosticSnapshot = AdaptivePolicy.class.getDeclaredMethod("diagnosticSnapshot");
  diagnosticSnapshot.setAccessible(true);
  String rateSnapshot = (String) diagnosticSnapshot.invoke(null);
  yes(rateSnapshot.contains("requestedDefaultMax="));
  yes(rateSnapshot.contains("effectiveAppRate="));
  yes(rateSnapshot.contains("vendorAppRequest="));
  yes(rateSnapshot.contains("panelRate=unverified"));
  yes(rateSnapshot.contains("capReason="));
  yes(rateSnapshot.contains("resolvedPhysicalMax="));
  yes(rateSnapshot.contains("resolvedRenderMax="));
  yes(rateSnapshot.contains("animationRate="));
  yes(rateSnapshot.contains("animationVotes="));
  Config.hz=120;Config.animationHz=90;Config.launcherHz=165;
  Config.flags.put("ime",false);Config.flags.put("video",false);
  Config.profiles=AppProfiles.parse("com.test.launcher=follow;com.test.other=follow");
  set("launcherPackages",java.util.Collections.singleton("com.test.launcher"));
  scene("com.test.launcher",true);
  com.android.server.wm.OplusRefreshRateCore animCore=com.android.server.wm.OplusRefreshRateCore.INSTANCE;
  Method animUpdate=animCore.getClass().getDeclaredMethod("updateVoteLocked",int.class,com.android.server.wm.OplusRefreshRateCore.Vote.class);
  XposedBridge.call(animUpdate,animCore,80,null);
  com.android.server.wm.OplusRefreshRateCore.Vote nativeLauncher=new com.android.server.wm.OplusRefreshRateCore.Vote(120f);
  nativeLauncher.mRequestSource="com.test.launcher";
  XposedBridge.call(animUpdate,animCore,85,nativeLauncher);
  yes(animCore.votes.get(85).mRefreshRate==90f);
  yes(AnimationPolicy.trackedVoteStatus().contains("launcher:90Hz"));
  XposedBridge.call(animUpdate,animCore,80,null);
  yes(animCore.votes.get(85).mRefreshRate==90f);
  scene("com.test.other",true);
  yes((Integer)get("cap")==120);
  director.desiredSpecs=new TestSpecs(90,90);
  XposedBridge.call(director.getClass().getDeclaredMethod("getDesiredDisplayModeSpecs",int.class),director,0);
  rateSnapshot=(String)diagnosticSnapshot.invoke(null);
  yes(rateSnapshot.contains("capReason=app/default"));
  yes(rateSnapshot.contains("resolvedPhysicalMax=90.0"));
  yes(rateSnapshot.contains("resolvedRenderMax=90.0"));
  XposedBridge.call(animUpdate,animCore,80,null);
  yes(animCore.votes.get(85)==nativeLauncher);
  yes(AnimationPolicy.trackedVoteStatus().contains("launcher:none"));
  XposedBridge.call(animUpdate,animCore,85,nativeLauncher);
  yes(animCore.votes.get(85)==nativeLauncher);
  yes(AnimationPolicy.trackedVoteStatus().contains("launcher:none"));
  Config.shadeHz=90;Config.flags.put("shade_open",true);recompute.invoke(null);
  yes((Integer)get("cap")==90);
  yes(((String)diagnosticSnapshot.invoke(null)).contains("capReason=surface: shade=90"));
  Config.flags.put("shade_open",false);recompute.invoke(null);
  yes((Integer)get("cap")==120);
  yes(((String)diagnosticSnapshot.invoke(null)).contains("capReason=app/default"));
  Method finishReport = AdaptivePolicy.class.getDeclaredMethod("finishRateStatusPublication", String.class, boolean.class);
  finishReport.setAccessible(true);
  set("pendingRateStatus", "current");
  finishReport.invoke(null, "old", true);
  yes(get("pendingRateStatus").equals("current"));
  finishReport.invoke(null, "current", false);
  yes(get("pendingRateStatus").equals("") && get("failedRateStatus").equals("current"));
  yes((Long)get("nextRateStatusAttempt") == SystemClock.elapsedRealtime() + 60000);
  set("pendingRateStatus", "current");
  finishReport.invoke(null, "current", true);
  yes(get("lastPublishedRateStatus").equals("current") && get("failedRateStatus").equals(""));
  System.out.println("PASS "+checks+" per-app profiles / foreground isolation / copied user votes / fixed-variable / thermal-FOD / IME / hook-binding assertions");
 }
}
