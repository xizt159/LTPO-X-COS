package com.ltpoxcos;
import android.os.*;
import com.ltpoxcos.xp.*;
import java.lang.reflect.*;
import java.nio.file.*;
public final class Exp3Test {
 static int checks;static void yes(boolean b){checks++;if(!b)throw new AssertionError("exp3 "+checks);}
 static Object call(Object o,String n,Class<?>[] t,Object...args)throws Exception{return XposedBridge.call(o.getClass().getDeclaredMethod(n,t),o,args);}
 static Handler main(Class<?> c)throws Exception{Field f=c.getDeclaredField("MAIN");f.setAccessible(true);return (Handler)f.get(null);}
 public static void main(String[]args)throws Exception{
  String dump=Files.readString(Path.of(args[0]));RootFrame a=RootFrame.parse(dump,"com.android.settings",12637);yes(a!=null&&a.id==1476&&a.frame==357);yes(RootFrame.parse(dump.replaceFirst("frame=357","frame=358"),"com.android.settings",12637)==null);yes(RootFrame.parse(dump.replaceFirst("\\[1476\\]","[1477]"),"com.android.settings",12637)==null);
  // Initial status must survive package hook installation before Application.attach.
  Config.ready=false;Config.contextAvailable=false;
  AodDiagnostics.publishWhenReady("aod");
  yes(!android.content.ContentResolver.reports.containsKey("aod"));
  Config.contextAvailable=true;Config.fire();
  yes(!android.content.ContentResolver.reports.containsKey("aod"));
  Config.ready=true;Config.fire();
  long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
  while(!android.content.ContentResolver.reports.containsKey("aod")&&System.nanoTime()<until)Thread.sleep(20);
  yes(android.content.ContentResolver.reports.getOrDefault("aod","").contains("aodDiagnostics=4"));
  AodTapSequence.clear();yes(AodTapSequence.tap(0,false)==0);yes(AodTapSequence.tap(20,false)==0);yes(AodTapSequence.tap(160,false)==1);yes(AodTapSequence.tap(165,true)==1);yes(AodTapSequence.tap(400,true)==2);yes(AodTapSequence.tap(410,true)==0);AodTapSequence.clear();yes(AodTapSequence.tap(0,false)==0);yes(AodTapSequence.tap(751,false)==0);yes(AodTapSequence.tap(951,false)==1);
  // Exact native AOD event times from the OxygenOS diagnostic export.
  AodTapSequence.clear();yes(AodTapSequence.tap(71744,false)==0);yes(AodTapSequence.tap(72395,false)==1);
  yes(AodTapSequence.tap(71744,true)==0);yes(AodTapSequence.tap(72400,true)==1);yes(AodTapSequence.tap(72600,true)==2);
  AodTapSequence.clear();yes(AodTapSequence.tap(1000,false)==0);yes(AodTapSequence.tap(1750,false)==1);
  AodBackdropPolicy.install(Exp3Test.class.getClassLoader());yes(AodPolicy.featureBindingStatus().contains("backdrop=bound:3/3"));Config.flags.put("aod",true);Config.flags.put("hide_wallpaper",true);PowerManager.interactive=false;
  com.android.systemui.scrim.ScrimView behind=new com.android.systemui.scrim.ScrimView();call(behind,"setViewAlpha",new Class<?>[]{float.class},.1f);call(behind,"setTint",new Class<?>[]{int.class},123);yes(behind.alpha==1f);yes(behind.tint==0xff000000);android.graphics.Canvas canvas=new android.graphics.Canvas();call(behind,"onDraw",new Class<?>[]{android.graphics.Canvas.class},canvas);yes(canvas.color==0xff000000&&behind.draws==0);
  for(boolean allDay:new boolean[]{true,false}){Config.flags.put("all_day",allDay);android.graphics.Canvas c=new android.graphics.Canvas();call(behind,"onDraw",new Class<?>[]{android.graphics.Canvas.class},c);yes(c.color==0xff000000);}
  com.android.systemui.scrim.ScrimView front=new com.android.systemui.scrim.ScrimView();front.id=2;call(front,"setViewAlpha",new Class<?>[]{float.class},.3f);yes(front.alpha==.3f);android.graphics.Canvas frontCanvas=new android.graphics.Canvas();call(front,"onDraw",new Class<?>[]{android.graphics.Canvas.class},frontCanvas);yes(front.draws==1&&frontCanvas.color==0);
  PowerManager.interactive=true;Config.fire();main(AodBackdropPolicy.class).until(SystemClock.now);yes(behind.alpha==.1f&&behind.tint==123);android.graphics.Canvas awakeCanvas=new android.graphics.Canvas();call(behind,"onDraw",new Class<?>[]{android.graphics.Canvas.class},awakeCanvas);yes(behind.draws==1&&awakeCanvas.color==0);
  PowerManager.interactive=false;Config.flags.put("hide_wallpaper",false);Config.fire();main(AodBackdropPolicy.class).until(SystemClock.now);call(behind,"setViewAlpha",new Class<?>[]{float.class},.2f);yes(behind.alpha==.2f);
  // Inactive refresh must not dirty an unmodified native view.
  int redrawn=behind.invalidations;
  Config.fire();main(AodBackdropPolicy.class).until(SystemClock.now);
  yes(behind.invalidations==redrawn);
  // A draw-only override (no native alpha/tint setter called) still needs a redraw on restore.
  com.android.systemui.scrim.ScrimView drawOnly=new com.android.systemui.scrim.ScrimView();
  Config.flags.put("hide_wallpaper",true);
  call(drawOnly,"onDraw",new Class<?>[]{android.graphics.Canvas.class},new android.graphics.Canvas());
  int drawn=drawOnly.invalidations;
  Config.flags.put("hide_wallpaper",false);
  Config.fire();main(AodBackdropPolicy.class).until(SystemClock.now);
  yes(drawOnly.invalidations==drawn+1);
  Config.fire();main(AodBackdropPolicy.class).until(SystemClock.now);
  yes(drawOnly.invalidations==drawn+1);
  PanoramicStatusPolicy.install(Exp3Test.class.getClassLoader());yes(AodPolicy.featureBindingStatus().contains("panoramic-status=bound:1/1"));com.oplus.systemui.statusbar.phone.KeyguardStatusBarViewExImpl bar=new com.oplus.systemui.statusbar.phone.KeyguardStatusBarViewExImpl();yes(!(Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},true));yes(bar.calls==0);yes((Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},false));yes(bar.calls==1);Config.flags.put("panoramic",false);yes((Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},true));Config.flags.put("panoramic",true);com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.panoramic=false;yes((Boolean)call(bar,"hookDozingState",new Class<?>[]{boolean.class},true));com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.panoramic=true;
  AodTapSequence.clear();AodPolicy.install(Exp3Test.class.getClassLoader(),"com.android.systemui");yes(AodPolicy.featureBindingStatus().contains("tap-callback=bound:"));yes(AodPolicy.featureBindingStatus().contains("tap-double-click=bound:1/1"));Config.flags.put("block_tap",true);PowerManager.interactive=false;PowerManager.wakes=0;com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.mAodIsInShow=false;
  yes(!AodPolicy.featureBindingStatus().contains("tap-native-double-observer"));
  com.oplus.systemui.keyguard.gesture.OplusDoubleClickSleep$OnDoubleClickListener nativeDouble=new com.oplus.systemui.keyguard.gesture.OplusDoubleClickSleep$OnDoubleClickListener();
  SystemClock.now=9800;
  yes((Boolean)call(nativeDouble,"onDoubleTap",new Class<?>[]{android.view.MotionEvent.class},new android.view.MotionEvent(1)));
  yes(nativeDouble.calls==1&&PowerManager.wakes==0);
  Config.flags.put("block_tap",false);
  yes((Boolean)call(nativeDouble,"onDoubleTap",new Class<?>[]{android.view.MotionEvent.class},new android.view.MotionEvent(1)));
  yes(nativeDouble.calls==2);
  Config.flags.put("block_tap",true);


  com.oplus.systemui.aod.display.OplusWakeUpController$AodSingleClickWakeUpCallback taps=new com.oplus.systemui.aod.display.OplusWakeUpController$AodSingleClickWakeUpCallback();Class<?>[] types={com.android.systemui.keyguard.OplusBlackScreenGestureEvent.class};Object event=new com.android.systemui.keyguard.OplusBlackScreenGestureEvent();SystemClock.now=10000;call(taps,"onClick",types,event);yes(taps.calls==0&&PowerManager.wakes==0);SystemClock.now=10160;call(taps,"onClick",types,event);yes(taps.calls==1&&PowerManager.wakes==0);
  com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.mAodIsInShow=true;SystemClock.now=10165;call(taps,"onClick",types,event);yes(PowerManager.wakes==0);SystemClock.now=10400;call(taps,"onClick",types,event);yes(PowerManager.wakes==1&&PowerManager.interactive);
  PowerManager.interactive=false;com.oplus.systemui.aod.display.OplusWakeUpController.INSTANCE.proximityNear=true;SystemClock.now=10800;call(taps,"onClick",types,event);yes(PowerManager.wakes==1);com.oplus.systemui.aod.display.OplusWakeUpController.INSTANCE.proximityNear=false;
  Config.flags.put("block_tap",false);SystemClock.now=11000;call(taps,"onClick",types,event);yes(taps.calls==2);
  // Keyguard's delayed single-tap confirmation must not advance native AOD gesture state.
  AodTapSequence.clear();Config.flags.put("block_tap",true);PowerManager.interactive=false;PowerManager.wakes=0;com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.mAodIsInShow=false;
  int originalClicks=taps.calls, originalKeyguardCalls=nativeDouble.calls;
  Class<?>[] motionTypes={android.view.MotionEvent.class};
  SystemClock.now=20000;call(taps,"onClick",types,event);yes(taps.calls==originalClicks);
  SystemClock.now=20305;yes((Boolean)call(nativeDouble,"onSingleTapConfirmed",motionTypes,new android.view.MotionEvent(1)));
  yes(nativeDouble.calls==originalKeyguardCalls);
  SystemClock.now=20651;call(taps,"onClick",types,event);yes(taps.calls==originalClicks+1&&PowerManager.wakes==0);
  com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.mAodIsInShow=true;
  SystemClock.now=20956;yes((Boolean)call(nativeDouble,"onSingleTapConfirmed",motionTypes,new android.view.MotionEvent(1)));yes(PowerManager.wakes==0);
  SystemClock.now=21100;call(taps,"onClick",types,event);yes(PowerManager.wakes==1);
  // Awake and disabled callbacks retain native keyguard behavior.
  yes(!(Boolean)call(nativeDouble,"onSingleTapConfirmed",motionTypes,new android.view.MotionEvent(1)));
  Config.flags.put("block_tap",false);PowerManager.interactive=false;
  yes(!(Boolean)call(nativeDouble,"onSingleTapConfirmed",motionTypes,new android.view.MotionEvent(1)));
  yes(nativeDouble.calls==originalKeyguardCalls+2);
  // No native adapter: retain the original keyguard fallback.
  Config.flags.put("block_tap",true);AodTapSequence.clear();
  com.oplus.systemui.aod.aodclock.constant.AodData.INSTANCE.mAodIsInShow=false;
  SystemClock.now=22000;yes(AodTapPolicy.blockKeyguardConfirmed(nativeDouble,new android.view.MotionEvent(1),false));
  SystemClock.now=22200;yes(!AodTapPolicy.blockKeyguardConfirmed(nativeDouble,new android.view.MotionEvent(1),false));
  Config.flags.put("block_tap",false);
  ClassLoader missingPanoramic = new ClassLoader(Exp3Test.class.getClassLoader()) {
   @Override protected Class<?> loadClass(String name,boolean resolve)throws ClassNotFoundException {
    if(name.equals("com.oplus.systemui.statusbar.phone.KeyguardStatusBarViewExImpl"))throw new ClassNotFoundException(name);
    return super.loadClass(name,resolve);
   }
  };
  PanoramicStatusPolicy.install(missingPanoramic);yes(AodPolicy.featureBindingStatus().contains("panoramic-status=adapter-error:ClassNotFoundException"));
  ClassLoader missingTapCallbacks = new ClassLoader(Exp3Test.class.getClassLoader()) {
   @Override protected Class<?> loadClass(String name,boolean resolve)throws ClassNotFoundException {
    if(name.startsWith("com.oplus.systemui.aod.display.OplusWakeUpController$AodSingleClickWakeUpCallback")||name.startsWith("com.oplus.systemui.aod.scene."))throw new ClassNotFoundException(name);
    return super.loadClass(name,resolve);
   }
  };
  AodPolicy.install(missingTapCallbacks,"com.android.systemui");yes(AodPolicy.featureBindingStatus().contains("tap-callback=not-found"));
  until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
  while(!android.content.ContentResolver.reports.containsKey("systemui")&&System.nanoTime()<until)Thread.sleep(20);
  String exported=android.content.ContentResolver.reports.getOrDefault("systemui","");
  yes(exported.contains("aodDiagnostics=4")&&exported.contains("tap-callback=")&&!exported.contains("tapTraceCount"));
  System.out.println("PASS "+checks+" exp3 live-SF-duplicate/opaque-backdrop/LuckyTool-path/two-stage-tap assertions");
 }
}
