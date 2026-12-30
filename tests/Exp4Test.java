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
   yes(AodTrace.snapshot().contains("partial-light-adjust 1->0 levels=34/72 target=51"));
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
  if(args.length>0&&args[0].equals("aod-followup")){
   android.os.Build.MODEL="CPH2747";android.os.Build.DISPLAY="CPH2747_16.0.10.601(EX01)";
   Config.flags.put("aod",true);
   AodTrace.install(Exp4Test.class.getClassLoader());
   yes(AodPolicy.featureBindingStatus().contains("aod-followup=bound:2/2"));
   com.oplus.systemui.aod.utils.OplusOSAodManager light=new com.oplus.systemui.aod.utils.OplusOSAodManager();
   call(light,"setAODLightMode",new Class<?>[]{int.class},1);
   yes(light.calls==1&&light.mode==1&&AodTrace.snapshot().contains("panel-light-mode [1]"));
   com.oplus.systemui.aod.aodclock.off.AodClockLayout layout=new com.oplus.systemui.aod.aodclock.off.AodClockLayout();
   String before=AodTrace.snapshot();
   call(layout,"performLayoutUpdate",new Class<?>[]{boolean.class},true);
   yes(layout.layoutCalls==1&&before.equals(AodTrace.snapshot()));
   layout.mFirstShowFromSleep=true;
   call(layout,"performLayoutUpdate",new Class<?>[]{boolean.class},false);
   yes(layout.layoutCalls==2&&AodTrace.snapshot().contains("firstSleep=1 firstHide=0"));
   com.oplus.systemui.aod.aodclock.off.AodUpdateManager update=new com.oplus.systemui.aod.aodclock.off.AodUpdateManager();
   update.mShowClockFromAwake=true;
   call(update,"setHideAlarm",new Class<?>[0]);
   yes(update.calls==1&&AodTrace.snapshot().contains("hide-alarm [] fromAwake=1"));
   com.oplus.systemui.aod.display.AODDisplayUtil display=new com.oplus.systemui.aod.display.AODDisplayUtil();
   for(int i=0;i<300;i++)AodTrace.record("phase","x");
   AodTrace.publishOnDreamStop();
   yes(!AodTrace.collecting());
   String capped=AodTrace.snapshot();
   for(Runnable r:Config.listeners)r.run();
   yes(capped.equals(AodTrace.snapshot()));
   Config.flags.put("shorten_initial_aod",true);
   for(Runnable r:Config.listeners)r.run();
   yes(!AodTrace.collecting()&&capped.equals(AodTrace.snapshot()));
   Config.flags.put("fixed_brightness",true);
   for(Runnable r:Config.listeners)r.run();
   Config.flags.put("fixed_brightness",false);
   for(Runnable r:Config.listeners)r.run();
   call(display,"setOriginalSleepReason",new Class<?>[]{int.class},4);
   yes(AodTrace.collecting()&&AodTrace.snapshot().contains("capture=1/3")&&AodTrace.snapshot().contains("events=1/240"));
   Config.flags.put("fixed_brightness",true);
   for(Runnable r:Config.listeners)r.run();
   call(display,"setOriginalSleepReason",new Class<?>[]{int.class},4);
   yes(AodTrace.snapshot().contains("capture=2/3"));
   Config.flags.put("fixed_brightness",false);
   for(Runnable r:Config.listeners)r.run();
   call(display,"setOriginalSleepReason",new Class<?>[]{int.class},4);
   yes(AodTrace.snapshot().contains("capture=3/3"));
   Config.flags.put("shorten_initial_aod",false);
   for(Runnable r:Config.listeners)r.run();
   call(display,"setOriginalSleepReason",new Class<?>[]{int.class},4);
   yes(!AodTrace.collecting()&&AodTrace.snapshot().contains("capture=3/3"));
   System.out.println("PASS "+checks+" AOD follow-up observer and bounded rearm assertions");return;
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
   yes(AodTrace.snapshot().contains("initial-aod native:off"));
   Config.flags.put("shorten_initial_aod",true);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,false);yes(d.requestedDuration==1800&&d.requestCalls==2);
   yes(AodTrace.snapshot().contains("initial-aod 2200->1800"));
   call(d,"requestScreenStateWhileDreamingStart",sig,2100,reason,false);yes(d.requestedDuration==2100);
   yes(AodTrace.snapshot().contains("initial-aod native:duration=2100"));
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,"other",false);yes(d.requestedDuration==2200);
   call(d,"requestScreenStateWhileDreamingStart",sig,2200,reason,true);yes(d.requestedDuration==2200);
   yes(AodTrace.snapshot().contains("initial-aod native:reshow"));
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
   System.out.println("PASS "+checks+" initial-AOD opt-in duration, firmware, native mode and untouched fallback assertions");
   return;
  }
  if(args.length>0&&args[0].equals("transition-trace")){
   AodTrace.install(Exp4Test.class.getClassLoader());
   yes(AodPolicy.featureBindingStatus().contains("transition-trace=bound:10/10"));
   com.oplus.systemui.aod.display.AODDisplayUtil display=new com.oplus.systemui.aod.display.AODDisplayUtil();
   call(display,"onDreamingStart",new Class<?>[]{boolean.class},false);
   call(display,"startOffForAODAnim",new Class<?>[0]);
   yes(display.calls==2&&display.mOriginalSleepReason==4&&display.mAODProcessType==2002);
   yes((Integer)call(display,"getSMTDurationFromDreamingStartToMaskIn",new Class<?>[0])==2100);
   yes((Long)call(display,"getDurationForceOFF",new Class<?>[0])==500L);
   com.oplus.systemui.aod.anim.OplusAODMaskAnimController mask=new com.oplus.systemui.aod.anim.OplusAODMaskAnimController();
   yes(call(mask,"addMaskOffForRealAodAnimation",new Class<?>[]{android.view.View.class,long.class},null,2100L) instanceof java.util.ArrayList);
   yes(mask.delay==2100L);
   com.oplus.systemui.aod.display.AODDisplayUtil$3 listener=new com.oplus.systemui.aod.display.AODDisplayUtil$3();
   call(listener,"onMaskOffForRealAodInAnimationStart",new Class<?>[0]);
   call(listener,"onMaskOffForRealAodInAnimationEnd",new Class<?>[0]);
   call(listener,"onMaskOffForRealAodOutAnimationStart",new Class<?>[]{long.class},500L);
   call(listener,"onMaskOffForRealAodOutAnimationEnd",new Class<?>[0]);
   yes(listener.calls==4);
   com.oplus.systemui.aod.OplusDozeServiceExImpl ex=new com.oplus.systemui.aod.OplusDozeServiceExImpl();
   call(ex,"startShow",new Class<?>[]{boolean.class},false);yes(ex.calls==1);
   String observed=AodTrace.snapshot();
   yes(observed.contains("transition-dream r=4 proc=2002 type=2 init=1 off=1 kg=0 rs=0"));
   yes(observed.contains("transition-off r=4")&&observed.contains("mask-delay 2100"));
   yes(observed.contains("force-off-duration 500")&&observed.contains("mask-build delay=2100"));
   yes(observed.contains("mask-in-start")&&observed.contains("mask-in-end")&&observed.contains("real-show false"));
   yes(observed.contains("mask-out-start 500")&&observed.contains("mask-out-end"));
   display.mOriginalSleepReason=2;
   call(display,"onDreamingStart",new Class<?>[]{boolean.class},false);
   for(int i=0;i<60;i++) AodTrace.record("screen-state","["+i+"]"+ "x".repeat(75));
   String busy=AodTrace.snapshot();
   yes(busy.contains("transition-dream r=4")&&busy.contains("transition-dream r=2"));
   yes(busy.contains("screen-state [59]")&&busy.length()<=3401);
   Config.ready=false;
   call(display,"startOffForAODAnim",new Class<?>[0]);
   yes(display.calls==4&&AodTrace.snapshot().equals(busy));Config.ready=true;
   for(int i=0;i<25;i++)AodTrace.recordTransition("phase","item"+i+";");
   String bounded=AodTrace.snapshot();
   yes(bounded.contains("phase=25")&&bounded.contains("item7;")&&bounded.contains("item24;")&&!bounded.contains("item6;"));
   yes(bounded.length()<=3401);
   AodTrace.publishOnDreamStop();
   yes(AodTrace.snapshot().contains("reports=1/8"));
   System.out.println("PASS "+checks+" read-only AOD transition signatures, state, timing and bounded history assertions");
   return;
  }
  if(args.length>0&&args[0].equals("trace-limit")){
   for(int i=0;i<400;i++)AodTrace.record("show-state","["+i+"]");
   String capped=AodTrace.snapshot();
   yes(capped.contains("events=240/240")&&capped.contains("show-state=240"));
   yes(capped.split("\n").length==29&&capped.contains("[239]")&&!capped.contains("[240]"));
   yes(!AodTrace.collecting());
   AodTrace.publishOnDreamStop();
   yes(AodTrace.snapshot().contains("reports=1/8"));
   String finished=AodTrace.snapshot();AodTrace.publishOnDreamStop();yes(finished.equals(AodTrace.snapshot()));
   System.out.println("PASS "+checks+" AOD trace collection and final export budget assertions");
   return;
  }
  for(int reason:new int[]{0,3,99,-1})yes(!AodLiftPolicy.blocked(true,reason));yes(AodLiftPolicy.blocked(true,1));yes(AodLiftPolicy.blocked(true,2));yes(!AodLiftPolicy.blocked(false,1));
  AodPolicy.install(Exp4Test.class.getClassLoader(),"com.android.systemui");yes(AodPolicy.hookStatus().contains("lift=bound:1/1"));Config.flags.put("aod",true);Config.flags.put("block_lift",true);
  com.oplus.systemui.aod.display.SmoothTransitionController support =
      new com.oplus.systemui.aod.display.SmoothTransitionController();
  support.isSupportPanoramic=true;support.isSupportPanoramicAllDay=true;
  Config.flags.put("panoramic",false);Config.flags.put("all_day",false);
  call(support,"initSmoothTransitionState",new Class<?>[0]);
  yes(AodPolicy.hookStatus().contains("supportFields=request=0000 pre=1010 post=1010"));
  yes(support.isSupportPanoramic&&!support.isSupportPanoramicByPanelFeature
      &&support.isSupportPanoramicAllDay&&!support.isSupportPanoramicAllDayByPanelFeature);
  String observed=AodTrace.snapshot();call(support,"initSmoothTransitionState",new Class<?>[0]);
  yes(AodTrace.snapshot().equals(observed));
  Config.flags.put("panoramic",true);call(support,"setPanoramicSupportedByRemote",new Class<?>[0]);
  yes(AodPolicy.hookStatus().contains("request=1100 pre=1010 post=1110"));
  yes(support.isSupportPanoramicByPanelFeature&&!support.isSupportPanoramicAllDayByPanelFeature);
  Config.flags.put("all_day",true);call(support,"setPanoramicSupportedByRemote",new Class<?>[0]);
  yes(AodPolicy.hookStatus().contains("request=1111 pre=1110 post=1111"));
  yes(support.isSupportPanoramicAllDayByPanelFeature);
  Config.flags.put("panoramic",false);Config.flags.put("all_day",false);
  java.lang.reflect.Field main=AodPolicy.class.getDeclaredField("MAIN");main.setAccessible(true);
  Config.fire();((android.os.Handler)main.get(null)).until(android.os.SystemClock.now);
  yes(support.isSupportPanoramic&&!support.isSupportPanoramicByPanelFeature
      &&support.isSupportPanoramicAllDay&&!support.isSupportPanoramicAllDayByPanelFeature);
  yes(AodPolicy.hookStatus().contains("request=0000 pre=1010 post=1010"));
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
  // Passive observers leave native calls/results untouched; terminal trace includes actual adjusted value.
  Config.flags.put("aod",true);Config.flags.put("running_brightness",true);Config.numbers.put("multiplier",50);
  int calls=ex.calls;call(ex,"onDreamingStarted",new Class<?>[]{boolean.class},true);yes(ex.calls==calls+1);
  call(ex,"setDozeScreenBrightness",ints,80);yes(ex.sent==80);
  call(modern,"setDozeScreenBrightness",ints,80);yes(modern.level==40);
  yes(AodTrace.snapshot().contains("terminal-int 80->40 running mult=50"));
  yes(AodTrace.snapshot().contains("dream-start [true] aod=true run=true:50"));
  yes(AodTrace.snapshot().contains("vendor-int [80]"));
  com.oplus.systemui.aod.aodclock.constant.AodData data=com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE;
  call(data,"setAodIsInShow",new Class<?>[]{boolean.class},true);yes(data.mAodIsInShow);
  yes(AodTrace.snapshot().contains("show-state [true]"));
  Config.ready=false;String unready=AodTrace.snapshot();call(ex,"setDozeScreenBrightness",ints,100);yes(ex.sent==100&&AodTrace.snapshot().equals(unready));Config.ready=true;
  for(int i=0;i<40;i++)call(data,"setAodIsInShow",new Class<?>[]{boolean.class},i%2==0);
  yes(AodTrace.snapshot().split("\n").length==29);
  yes(AodTrace.snapshot().contains("show-state=41"));
  call(ex,"onDreamingStopped",new Class<?>[0]);
  yes(AodTrace.snapshot().contains("reports=1/8"));
  for(int i=0;i<7;i++)call(ex,"onDreamingStopped",new Class<?>[0]);
  yes(AodTrace.snapshot().contains("reports=8/8"));
  String stopped=AodTrace.snapshot();call(ex,"onDreamingStopped",new Class<?>[0]);call(modern,"setDozeScreenBrightness",ints,80);
  yes(modern.level==40&&AodTrace.snapshot().equals(stopped));
  yes(AodTrace.snapshot().length()<3000);
  long reportDeadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(12);
  String report;
  do {
    Thread.sleep(25);
    report=android.content.ContentResolver.reports.getOrDefault("systemui","");
  } while(!report.contains("reports=8/8")&&System.nanoTime()<reportDeadline);
  yes(report.contains("aodDiagnostics=4")&&report.contains("aodTrace=1")&&report.contains("reports=8/8"));
  yes(report.length()<=4096);
  System.out.println("PASS "+checks+" exp4 motion-only gate / fixed brightness priority and sentinels / retired battery flag / native status scope assertions");
 }
}
