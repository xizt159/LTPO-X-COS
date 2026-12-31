package com.ltpoxcos;
import com.ltpoxcos.xp.*;
public final class Exp4Test {
 static int checks;static void yes(boolean b){checks++;if(!b)throw new AssertionError("exp4 "+checks);}
 static Object call(Object o,String n,Class<?>[] types,Object...args)throws Exception{return XposedBridge.call(o.getClass().getDeclaredMethod(n,types),o,args);}
 // Independent integer and named-float terminal setters observed in OxygenOS 16.
 public static class ModernService {
  public int level;public float normalized;public boolean forward;
  public void setDozeScreenBrightness(int v){level=v;if(forward)try{call(this,"setDozeScreenBrightnessFloat",new Class<?>[]{float.class},v/100f);}catch(Exception e){throw new AssertionError(e);}}
  public void setDozeScreenBrightnessFloat(float v){normalized=v;}
 }
 public static class LegacyWithAliases {
  public int level;public float legacy,normalized;
  public void setDozeScreenBrightness(int v){level=v;}
  public void setDozeScreenBrightness(float v){legacy=v;}
  public void setDozeScreenBrightnessFloat(float v){normalized=v;}
 }
 public static class IntOnly {public int level;public void setDozeScreenBrightness(int v){level=v;}}
 public static class FloatOnly {public float normalized;public void setDozeScreenBrightnessFloat(float v){normalized=v;}}
 public static class Missing {public int setDozeScreenBrightness(int v){return v;}}
 public static void main(String[] args)throws Exception{
  if(args.length>0&&args[0].equals("partial-light")){
   ClassLoader cl=Exp4Test.class.getClassLoader();
   AodPanelLightPolicy.install(cl);
   yes(AodPolicy.featureBindingStatus().contains("partial-brightness=unsupported-firmware"));
   android.os.Build.MODEL="CPH2747";android.os.Build.DISPLAY="CPH2747_16.0.10.601(EX01)";
   AodPanelLightPolicy.install(cl);
   yes(AodPolicy.featureBindingStatus().contains("partial-brightness=bound:2/2"));
   com.oplus.systemui.aod.sensor.backlight.OplusWorkShopAODLightController sensor=
       new com.oplus.systemui.aod.sensor.backlight.OplusWorkShopAODLightController();
   com.oplus.systemui.aod.aodclock.constant.AodData data=com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE;
   com.oplus.systemui.aod.aodclock.constant.AodOptionsManager opts=data.mAodOptionsMgr;
   android.os.PowerManager.interactive=false;data.mAodIsInShow=true;
   Config.flags.put("aod",true);Config.flags.put("running_brightness",true);
   Config.numbers.put("multiplier",150);
   Class<?>[] sig={android.hardware.SensorEvent.class};
   android.hardware.SensorEvent event=new android.hardware.SensorEvent();
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==1);
   Config.flags.put("partial_aod_light",true);
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);
   call(sensor.manager,"setAODLightMode",new Class<?>[]{int.class},1);yes(sensor.manager.mode==1);
   Config.numbers.put("multiplier",50);
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==1);
   sensor.nativeMode=0;sensor.isDarkEnv=false;
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==1);
   Config.numbers.put("multiplier",100);
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);
   Config.flags.put("fixed_brightness",true);Config.numbers.put("fixed",20);
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==1);
   opts.full=true;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);opts.full=false;
   opts.energy=false;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);opts.energy=true;
   opts.timed=true;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);opts.timed=false;
   sensor.isFullScreenWithMultiLightSensor=true;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);sensor.isFullScreenWithMultiLightSensor=false;
   data.mAodIsInShow=false;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);data.mAodIsInShow=true;
   android.os.PowerManager.interactive=true;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);android.os.PowerManager.interactive=false;
   Config.ready=false;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);Config.ready=true;
   sensor.isDarkEnv=true;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);sensor.isDarkEnv=false;
   sensor.levelOfDark=90;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);sensor.levelOfDark=34;
   sensor.repeat=2;call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);sensor.repeat=1;
   sensor.fail=true;try{call(sensor,"onAodLightSensorChanged",sig,event);yes(false);}catch(java.lang.reflect.InvocationTargetException expected){}
   call(sensor.manager,"setAODLightMode",new Class<?>[]{int.class},0);yes(sensor.manager.mode==0);
   sensor.fail=false;Config.flags.put("fixed_brightness",false);Config.flags.put("running_brightness",false);
   call(sensor,"onAodLightSensorChanged",sig,event);yes(sensor.manager.mode==0);
   yes(AodPanelLightPolicy.chooseMode(0,20,80,40)==0);
   yes(AodPanelLightPolicy.chooseMode(1,20,80,40)==1);
   yes(AodPanelLightPolicy.chooseMode(2,34,72,100)==2);
   System.out.println("PASS "+checks+" partial AOD native light mode scope and guard assertions");return;
  }
  if(args.length>0&&args[0].equals("initial-aod")){
   ClassLoader cl=Exp4Test.class.getClassLoader();
   AodLockTransitionPolicy.install(cl);
   yes(AodPolicy.featureBindingStatus().contains("initial-aod=unsupported-firmware"));
   android.os.Build.MODEL="CPH2747";android.os.Build.DISPLAY="CPH2747_16.0.10.601(EX01)";
   AodLockTransitionPolicy.install(cl);
   yes(AodPolicy.featureBindingStatus().contains("initial-aod=bound:1/1"));
   com.oplus.systemui.aod.display.AODDisplayUtil d=new com.oplus.systemui.aod.display.AODDisplayUtil();
   d.mAODProcessType=2001;d.mDozeWithOffPolicy=0;
   com.oplus.systemui.aod.aodclock.constant.AodData data=com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE;
   com.oplus.systemui.aod.aodclock.constant.AodOptionsManager opts=data.mAodOptionsMgr;
   Config.flags.put("aod",true);
   Class<?>[] sig={int.class,String.class,boolean.class};String reason="PROCESS_TYPE_WORKSHOP_DIMMING";
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);
   Config.flags.put("shorten_initial_aod",true);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==1200&&d.requestCalls==2);
   call(d,"requestScreenStateWhileDreamingStart",sig,2100,reason,false);yes(d.requestedDuration==2100);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,"other",false);yes(d.requestedDuration==2200);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,true);yes(d.requestedDuration==2200);
   d.mOriginalSleepReason=2;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mOriginalSleepReason=4;
   d.mAODProcessType=2003;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mAODProcessType=2001;
   d.mPerformAodType=3;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mPerformAodType=2;
   d.mDozeWithOffPolicy=1;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mDozeWithOffPolicy=0;
   d.mIsAodProcessTypeInit=false;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mIsAodProcessTypeInit=true;
   d.mKgShowingWhileGoingToSleep=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mKgShowingWhileGoingToSleep=false;
   d.reshowDreamWhileDreaming=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.reshowDreamWhileDreaming=false;
   d.mFPDelayAuth=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mFPDelayAuth=false;
   d.mWindowAlreadyShown=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);d.mWindowAlreadyShown=false;
   opts.full=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);opts.full=false;
   opts.enabled=false;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);opts.enabled=true;
   opts.energy=false;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);opts.energy=true;
   opts.immediate=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);opts.immediate=false;
   opts.timed=true;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);opts.timed=false;
   data.mAodOptionsMgr=null;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);data.mAodOptionsMgr=opts;
   Config.ready=false;call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);Config.ready=true;
   Config.flags.put("aod",false);call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);
   Config.flags.put("aod",true);Config.flags.put("shorten_initial_aod",false);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==2200);
   yes(d.requestCalls==23&&d.mAODProcessType==2001&&d.mOriginalSleepReason==4);
   yes(AodPolicy.featureBindingStatus().contains("initial-aod-trace=bound:3/3"));
   android.util.Log.trace=true;android.os.SystemClock.now=1000;
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==2200&&android.util.Log.last.equals("request duration=2200 elapsed=0ms"));
   android.os.SystemClock.now=1450;
   call(d.mOplusAODMaskAnimController,"pauseAodMaskAnim",new Class<?>[0]);
   yes(d.mOplusAODMaskAnimController.paused&&android.util.Log.last.contains("pauseAodMaskAnim elapsed=450ms"));
   android.os.SystemClock.now=3200;
   call(d.mOplusAODMaskAnimController,"isAnimatorPaused",new Class<?>[0]);
   yes(android.util.Log.last.contains("isAnimatorPaused elapsed=2200ms result=true"));
   call(d.mOplusAODMaskAnimController,"resumeAodMaskAnim",new Class<?>[0]);
   yes(!d.mOplusAODMaskAnimController.paused&&android.util.Log.last.contains("resumeAodMaskAnim elapsed=2200ms"));
   android.os.SystemClock.now=10000;
   String last=android.util.Log.last;
   call(d.mOplusAODMaskAnimController,"pauseAodMaskAnim",new Class<?>[0]);
   yes(android.util.Log.last.equals(last));
   Config.flags.put("shorten_initial_aod",true);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==1200&&android.util.Log.last.equals("request duration=1200 elapsed=0ms"));
   Config.flags.put("shorten_initial_aod",false);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==2200&&android.util.Log.last.equals("request duration=2200 elapsed=0ms"));
   Config.flags.put("shorten_initial_aod",true);
   opts.full=true;
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==2200);
   opts.full=false;
   d.mOriginalSleepReason=2;
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==2200);
   d.mOriginalSleepReason=4;
   // Normal enabled behavior must not depend on tracing; disable must restore native.
   android.util.Log.trace=false;
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==1200);
   Config.flags.put("shorten_initial_aod",false);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==2200);
   Config.flags.put("shorten_initial_aod",true);
   Config.flags.put("aod",false);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);
   yes(d.requestedDuration==2200);
   Config.flags.put("aod",true);

   last=android.util.Log.last;
   call(d.mOplusAODMaskAnimController,"resumeAodMaskAnim",new Class<?>[0]);
   yes(android.util.Log.last.equals(last)&&!d.mOplusAODMaskAnimController.paused);

   System.out.println("PASS "+checks+" initial-AOD opt-in duration, firmware, native mode and untouched fallback assertions");
   return;
  }
  for(int reason:new int[]{0,3,99,-1})yes(!AodLiftPolicy.blocked(true,reason));yes(AodLiftPolicy.blocked(true,1));yes(AodLiftPolicy.blocked(true,2));yes(!AodLiftPolicy.blocked(false,1));
  android.os.Build.MODEL="CPH2747";android.os.Build.DISPLAY="CPH2747_16.0.10.601(EX01)";
  AodPolicy.install(Exp4Test.class.getClassLoader(),"com.android.systemui");yes(AodPolicy.hookStatus().contains("lift=bound:1/1"));Config.flags.put("aod",true);Config.flags.put("block_lift",true);
  com.oplus.systemui.aod.display.SmoothTransitionController support =
      new com.oplus.systemui.aod.display.SmoothTransitionController();
  support.isSupportPanoramic=true;support.isSupportPanoramicAllDay=true;
  Config.flags.put("panoramic",false);Config.flags.put("all_day",false);
  call(support,"initSmoothTransitionState",new Class<?>[0]);
  yes(support.isSupportPanoramic&&!support.isSupportPanoramicByPanelFeature
      &&support.isSupportPanoramicAllDay&&!support.isSupportPanoramicAllDayByPanelFeature);
  Config.flags.put("panoramic",true);call(support,"setPanoramicSupportedByRemote",new Class<?>[0]);
  yes(support.isSupportPanoramicByPanelFeature&&!support.isSupportPanoramicAllDayByPanelFeature);
  Config.flags.put("all_day",true);call(support,"setPanoramicSupportedByRemote",new Class<?>[0]);
  yes(support.isSupportPanoramicAllDayByPanelFeature);
  Config.flags.put("panoramic",false);Config.flags.put("all_day",false);
  java.lang.reflect.Field main=AodPolicy.class.getDeclaredField("MAIN");main.setAccessible(true);
  Config.fire();((android.os.Handler)main.get(null)).until(android.os.SystemClock.now);
  yes(support.isSupportPanoramic&&!support.isSupportPanoramicByPanelFeature
      &&support.isSupportPanoramicAllDay&&!support.isSupportPanoramicAllDayByPanelFeature);
  com.oplus.systemui.aod.display.OplusWakeUpController controller=com.oplus.systemui.aod.display.OplusWakeUpController.INSTANCE;
  for(int reason:new int[]{1,2})call(controller,"notifyWakeUpCallback",new Class<?>[]{int.class},reason);yes(controller.motionCalls==0);
  for(int reason:new int[]{0,99})call(controller,"notifyWakeUpCallback",new Class<?>[]{int.class},reason);yes(controller.motionCalls==2);
  Config.flags.put("block_lift",false);call(controller,"notifyWakeUpCallback",new Class<?>[]{int.class},1);yes(controller.motionCalls==3);
  Config.flags.put("block_lift",true);Config.flags.put("aod",false);call(controller,"notifyWakeUpCallback",new Class<?>[]{int.class},2);yes(controller.motionCalls==4);
  for(float v:new float[]{-1f,0f,2f,Float.POSITIVE_INFINITY})yes(AodValues.fixed(v,80)==v);yes(Float.isNaN(AodValues.fixed(Float.NaN,80)));
  yes(AodValues.fixed(.1f,80)==AodValues.fixed(.9f,80));yes(AodValues.fixed(.2f,255)==1f);yes(AodValues.fixed(.2f,1)>0f);
  yes(AodValues.fixedInitial(0,80)==0);yes(AodValues.fixedInitial(-1,80)==-1);yes(AodValues.fixedInitial(256,80)==256);
  Config.flags.put("aod",true);Config.flags.put("fixed_brightness",true);Config.flags.put("running_brightness",true);Config.numbers.put("multiplier",160);
  com.android.systemui.doze.DozeService service=new com.android.systemui.doze.DozeService();
  for(float v:new float[]{.1f,.8f}){call(service,"setDozeScreenBrightness",new Class<?>[]{float.class},v);yes(Math.abs(service.sent-79f/254)<.00001f);}
  call(service,"setDozeScreenBrightness",new Class<?>[]{float.class},0f);yes(service.sent==0f);
  com.oplus.systemui.aod.OplusDozeServiceExImpl ex=new com.oplus.systemui.aod.OplusDozeServiceExImpl();yes((Integer)call(ex,"setBrightnessBeforeDozing",new Class<?>[0])==80);
  Config.flags.put("fixed_brightness",false);call(service,"setDozeScreenBrightness",new Class<?>[]{float.class},.25f);yes(Math.abs(service.sent-.4f)<.0001f);
  Config.flags.put("aod",false);call(service,"setDozeScreenBrightness",new Class<?>[]{float.class},.25f);yes(service.sent==.25f);
  Config.flags.put("aod",true);Config.flags.put("battery_only",true);Config.flags.put("panoramic",false);com.oplus.systemui.statusbar.phone.KeyguardStatusBarViewExImpl bar=new com.oplus.systemui.statusbar.phone.KeyguardStatusBarViewExImpl();
  yes((Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},true));yes((Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},false));
  Config.flags.put("battery_only",false);yes((Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},true));
  yes(AodPolicy.featureBindingStatus().contains("brightness-terminal=bound:legacy-float"));
  yes(AodBrightnessPolicy.bindTerminals(ModernService.class).equals("bound:int+named-float"));
  yes(AodBrightnessPolicy.bindTerminals(LegacyWithAliases.class).equals("bound:legacy-float"));
  yes(AodBrightnessPolicy.bindTerminals(IntOnly.class).equals("bound:int"));
  yes(AodBrightnessPolicy.bindTerminals(FloatOnly.class).equals("bound:named-float"));
  yes(AodBrightnessPolicy.bindTerminals(Missing.class).equals("signature-not-found"));
  ModernService modern=new ModernService();Class<?>[] ints={int.class},floats={float.class};
  Config.flags.put("aod",true);Config.flags.put("running_brightness",true);Config.flags.put("fixed_brightness",false);Config.numbers.put("multiplier",50);
  call(modern,"setDozeScreenBrightness",ints,80);yes(modern.level==40);
  call(modern,"setDozeScreenBrightnessFloat",floats,.8f);yes(Math.abs(modern.normalized-.4f)<.00001f);
  for(int v:new int[]{-1,0,256,1024}){call(modern,"setDozeScreenBrightness",ints,v);yes(modern.level==v);}
  call(modern,"setDozeScreenBrightness",ints,1);yes(modern.level==1);
  Config.numbers.put("multiplier",300);call(modern,"setDozeScreenBrightness",ints,200);yes(modern.level==255);
  Config.numbers.put("multiplier",50);
  Config.flags.put("initial_dark",true);Config.flags.put("initial_bright",true);
  int initial=(Integer)call(ex,"setBrightnessBeforeDozing",new Class<?>[0]);
  call(modern,"setDozeScreenBrightness",ints,initial);yes(modern.level==initial);
  call(modern,"setDozeScreenBrightness",ints,initial);yes(modern.level==Math.round(initial*.5f));
  Config.flags.put("initial_dark",false);Config.flags.put("initial_bright",false);
  Config.flags.put("fixed_brightness",true);Config.numbers.put("fixed",80);
  call(modern,"setDozeScreenBrightness",ints,140);yes(modern.level==80);
  call(modern,"setDozeScreenBrightnessFloat",floats,.8f);yes(Math.abs(modern.normalized-79f/254)<.00001f);
  for(int v:new int[]{-1,0,256}){call(modern,"setDozeScreenBrightness",ints,v);yes(modern.level==v);}
  Config.flags.put("fixed_brightness",false);modern.forward=true;
  call(modern,"setDozeScreenBrightness",ints,80);yes(modern.level==40&&Math.abs(modern.normalized-.4f)<.00001f);
  modern.forward=false;
  call(modern,"setDozeScreenBrightnessFloat",floats,.8f);yes(Math.abs(modern.normalized-.4f)<.00001f);
  LegacyWithAliases both=new LegacyWithAliases();
  call(both,"setDozeScreenBrightness",floats,.8f);yes(Math.abs(both.legacy-.4f)<.00001f);
  call(both,"setDozeScreenBrightness",ints,80);yes(both.level==80);
  call(both,"setDozeScreenBrightnessFloat",floats,.8f);yes(both.normalized==.8f);
  Config.flags.put("running_brightness",false);call(modern,"setDozeScreenBrightness",ints,80);yes(modern.level==80);
  Config.flags.put("running_brightness",true);Config.flags.put("aod",false);
  call(modern,"setDozeScreenBrightness",ints,80);yes(modern.level==80);
  call(modern,"setDozeScreenBrightnessFloat",floats,.8f);yes(modern.normalized==.8f);
  // The retired observer-only hooks must not be installed; native methods still run.
  java.lang.reflect.Field hooksField=XposedBridge.class.getDeclaredField("hooks");
  hooksField.setAccessible(true);
  java.util.Map<?,?> hooks=(java.util.Map<?,?>)hooksField.get(null);
  for(Object key:hooks.keySet()) {
    java.lang.reflect.Method method=(java.lang.reflect.Method)key;
    String owner=method.getDeclaringClass().getName();
    String name=method.getName();
    if(owner.startsWith("com.oplus.systemui.aod.")) {
      yes(!java.util.Arrays.asList("onDreamingStarted","onDreamingStopped",
          "setOriginalSleepReason","onScreenStateChanged","setDozeScreenState",
          "prepareSmtWhileGoingToSleepEarly","showClock","hideClock","startShowAod",
          "setAodIsInShow","setHideAlarm","setShowClockFromAwake","setBrightnessForFallbackStrategy",
          "setAodBrightness","onDreamingStart","startOffForAODAnim",
          "getSMTDurationFromDreamingStartToMaskIn","getDurationForceOFF",
          "addMaskOffForRealAodAnimation","onMaskOffForRealAodInAnimationStart",
          "onMaskOffForRealAodInAnimationEnd","onMaskOffForRealAodOutAnimationStart",
          "onMaskOffForRealAodOutAnimationEnd","startShow","performLayoutUpdate").contains(name));
      if(name.equals("setDozeScreenBrightness")) yes(false);
    }
  }
  Config.flags.put("aod",true);Config.flags.put("running_brightness",true);Config.numbers.put("multiplier",50);
  int calls=ex.calls;call(ex,"onDreamingStarted",new Class<?>[]{boolean.class},true);yes(ex.calls==calls+1);
  call(ex,"setDozeScreenBrightness",ints,80);yes(ex.sent==80);
  call(modern,"setDozeScreenBrightness",ints,80);yes(modern.level==40);
  com.oplus.systemui.aod.aodclock.constant.AodData data=com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE;
  call(data,"setAodIsInShow",new Class<?>[]{boolean.class},true);yes(data.mAodIsInShow);
  long reportDeadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(12);
  String report;
  do {
    Thread.sleep(25);
    report=android.content.ContentResolver.reports.getOrDefault("systemui","");
  } while(!report.contains("exactHooks=")&&System.nanoTime()<reportDeadline);
  yes(report.contains("aodDiagnostics=4")&&report.contains("exactHooks=")&&report.contains("brightness-terminal=bound:legacy-float"));
  yes(report.contains("partial-brightness=bound:2/2")&&report.contains("initial-aod=bound:1/1"));
  yes(!report.contains("aodTrace")&&!report.contains("supportFields")&&!report.contains("transition-trace")&&!report.contains("aod-followup"));
  yes(report.length()<=4096);
  int writes=android.content.ContentResolver.writes.get();
  for(int i=0;i<8;i++)call(ex,"onDreamingStopped",new Class<?>[0]);
  yes(android.content.ContentResolver.writes.get()==writes&&android.content.ContentResolver.reports.get("systemui").equals(report));
  System.out.println("PASS "+checks+" exp4 motion-only gate / fixed brightness priority and sentinels / retired battery flag / native status scope assertions");
 }
}
