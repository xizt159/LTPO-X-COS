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
