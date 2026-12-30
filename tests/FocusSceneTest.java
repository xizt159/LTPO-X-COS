package com.ltpoxcos;
import android.os.*;import java.lang.reflect.*;import com.ltpoxcos.xp.*;import com.android.server.wm.DisplayContent;
public class FocusSceneTest {
 static int checks;static void yes(boolean b){checks++;if(!b)throw new AssertionError("focus "+checks);}static Object get(String n)throws Exception{Field f=AdaptivePolicy.class.getDeclaredField(n);f.setAccessible(true);return f.get(null);}static void set(String n,Object v)throws Exception{Field f=AdaptivePolicy.class.getDeclaredField(n);f.setAccessible(true);f.set(null,v);}static void settle()throws Exception{((Handler)get("worker")).until(SystemClock.now);}
 static final class RejectOnceHandler extends Handler {
  boolean reject=true;
  @Override public boolean post(Runnable task){if(reject){reject=false;return false;}return super.post(task);}
 }
 public static void main(String[]args)throws Exception{
  Method discover=Hook.class.getDeclaredMethod("hasExpectedRateMap",ClassLoader.class);discover.setAccessible(true);yes((Boolean)discover.invoke(null,FocusSceneTest.class.getClassLoader()));Field mode=Hook.class.getDeclaredField("selectedSettingMode");mode.setAccessible(true);mode.setInt(null,2);
  Config.flags.put("app_policies",true);Config.flags.put("video",false);Config.flags.put("ime",false);Config.flags.put("disable_ltpo",false);Config.hz=165;Config.profiles=AppProfiles.parse("com.android.chrome=v120;com.test.mail=v90");
  AdaptivePolicy.install(FocusSceneTest.class.getClassLoader());set("context",new android.content.Context());set("ready",true);DisplayContent display=new DisplayContent();DisplayContent.Window window=new DisplayContent.Window();display.mCurrentFocus=window;Method focus=DisplayContent.class.getDeclaredMethod("updateFocusedWindowLocked",int.class,boolean.class,int.class);yes((Boolean)get("focusHook"));
  int powerReads=PowerManager.interactiveReads;
  XposedBridge.call(focus,display,0,true,0);settle();yes(PowerManager.interactiveReads-powerReads==1);yes(Config.effectiveRate()==120);yes((Integer)get("cap")==120);yes(get("pkg").equals("com.android.chrome"));yes((Boolean)get("sceneFull"));yes((Long)get("sceneReads")==1);
  window.pkg="com.test.mail";XposedBridge.call(focus,display,0,true,0);settle();yes(Config.effectiveRate()==90&&(Integer)get("cap")==90);yes(get("pkg").equals("com.test.mail"));
  powerReads=PowerManager.interactiveReads;
  window.pkg="com.android.chrome";XposedBridge.call(focus,display,0,true,0);window.pkg="com.test.mail";XposedBridge.call(focus,display,0,true,0);settle();yes(PowerManager.interactiveReads-powerReads==1);yes(Config.effectiveRate()==90);yes((Long)get("sceneReads")==4);
  DisplayContent.Task.multi=true;XposedBridge.call(focus,display,0,true,0);settle();yes(!(Boolean)get("sceneFull"));yes(Config.effectiveRate()==165);DisplayContent.Task.multi=false;
  window.pkg="com.android.chrome";XposedBridge.call(focus,display,0,true,0);settle();yes(Config.effectiveRate()==120);window.mAttrs.type=2011;XposedBridge.call(focus,display,0,true,0);settle();yes(Config.effectiveRate()==120&&(Boolean)get("sceneFull"));window.mAttrs.type=0;
  window.pkg="com.test.unconfigured";XposedBridge.call(focus,display,0,true,0);settle();yes(Config.effectiveRate()==165&&(Integer)get("cap")==165);
  Config.flags.put("ime",true);display.provider.shown=true;XposedBridge.call(focus,display,0,true,0);settle();
  yes(get("imeBounds")!=null);yes(get("lastImeBoundsStatus").equals("available"));
  display.provider.mSource.mFrame.top=500;
  yes(((android.graphics.Rect)get("imeBounds")).top==200);
  display.provider.mSource.mFrame=new android.graphics.Rect(0,0,0,0);
  XposedBridge.call(focus,display,0,true,0);settle();yes(get("imeBounds")==null);yes(get("lastImeBoundsStatus").equals("unavailable"));
  display.provider.shown=false;XposedBridge.call(focus,display,0,true,0);settle();yes(get("imeBounds")==null);
  Config.shadeHz=90;window.pkg="com.android.systemui";window.mAttrs.type=2040;
  XposedBridge.call(focus,display,0,true,0);settle();yes((Integer)get("cap")==90);yes((Integer)get("nativeShade")==1);yes((Long)get("shadeStarts")==1L);
  Config.shadeHz=60;XposedBridge.call(focus,display,0,true,0);settle();yes((Integer)get("cap")==60);yes((Integer)get("lastShadeTarget")==60);
  window.pkg="com.android.chrome";window.mAttrs.type=0;XposedBridge.call(focus,display,0,true,0);settle();yes((Integer)get("cap")==120);yes((Long)get("shadeEnds")==1L);
  window.pkg="com.android.systemui";window.mAttrs.type=2000;XposedBridge.call(focus,display,0,true,0);settle();yes((Integer)get("nativeShade")==0);
  PowerManager.interactive=false;XposedBridge.call(focus,display,0,true,0);settle();yes((Integer)get("cap")==0);
  Method sources=AdaptivePolicy.class.getDeclaredMethod("recomputeSourceCounts",boolean.class);
  sources.setAccessible(true);
  String counts=(String)sources.invoke(null,false);
  yes(counts.contains("focus="+get("recomputeRuns")+";"));
  yes(counts.endsWith("direct=0"));
  // The actual focus and surface-traversal hooks share the same immutable
  // keyboard-hidden snapshot and one reusable queue drain.
  Method traversal=DisplayContent.class.getDeclaredMethod("applySurfaceChangesTransaction");
  window.pkg="com.android.chrome";window.mAttrs.type=0;PowerManager.interactive=true;
  XposedBridge.call(focus,display,0,true,0);settle();
  if ((Boolean)get("imeHidePending")) {
    long skipsBefore=(Long)get("sceneApplySkips");
    XposedBridge.call(traversal,display);settle();
    yes((Long)get("sceneApplySkips")==skipsBefore); // pending IME deadline stays on full path
  }
  ((Handler)get("worker")).until(SystemClock.now+1000); // settle earlier IME deadline
  long runs=(Long)get("recomputeRuns"), applied=(Long)get("sceneApplySkips");
  long reused=(Long)get("sceneSnapshotReuses"), dispatched=(Long)get("sceneDispatches");
  long posts=(Long)get("scenePosts"), traversals=(Long)get("traversalCallbacks");
  Object cached=get("lastHiddenScene"), drain=get("sceneDrain");
  powerReads=PowerManager.interactiveReads;
  for(int n=0;n<20;n++){XposedBridge.call(traversal,display);settle();}
  yes(get("lastHiddenScene")==cached);yes(get("sceneDrain")==drain);
  yes((Long)get("sceneSnapshotReuses")-reused==20);
  yes((Long)get("sceneApplySkips")-applied==20);
  yes((Long)get("sceneDispatches")-dispatched==20);
  yes((Long)get("scenePosts")-posts==20);
  yes((Long)get("traversalCallbacks")-traversals==20);
  yes((Long)get("recomputeRuns")-runs==20 && PowerManager.interactiveReads-powerReads==20);
  // A changed live power state must still apply even with the identical snapshot.
  PowerManager.interactive=false;XposedBridge.call(traversal,display);settle();
  yes((Integer)get("cap")==0);
  PowerManager.interactive=true;XposedBridge.call(traversal,display);settle();
  yes((Integer)get("cap")==120);
  // A real process change must not reuse/skip an old snapshot.
  applied=(Long)get("sceneApplySkips");window.mSession.mPid=77;
  XposedBridge.call(focus,display,0,true,0);settle();
  yes((Integer)get("pid")==77 && get("lastHiddenScene")!=cached);
  yes((Long)get("sceneApplySkips")==applied);
  // A burst of callbacks still dispatches only the last snapshot.
  posts=(Long)get("scenePosts");dispatched=(Long)get("sceneDispatches");
  for(int n=0;n<10;n++)XposedBridge.call(traversal,display);
  yes((Long)get("scenePosts")-posts==1);settle();
  yes((Long)get("sceneDispatches")-dispatched==1);
  // Actual queue: canceled open, screen-off, disable and successful show/hide settlement.
  Config.flags.put("ime",true);PowerManager.interactive=true;
  Handler h=(Handler)get("worker");
  long imeRuns=(Long)get("imeTimerRuns"), imeCancels=(Long)get("imeTimerCancels");
  display.provider.shown=true;XposedBridge.call(focus,display,0,true,0);settle();
  yes((Boolean)get("imeHidePending"));
  display.provider.shown=false;XposedBridge.call(focus,display,0,true,0);settle();
  yes(!(Boolean)get("imeHidePending") && (Long)get("imeTimerCancels")==imeCancels+1);
  h.until(SystemClock.now+ImeLatch.SHOW_DELAY_MS+10);
  yes((Long)get("imeTimerRuns")==imeRuns);
  display.provider.shown=true;XposedBridge.call(focus,display,0,true,0);settle();
  yes((Boolean)get("imeHidePending"));
  PowerManager.interactive=false;XposedBridge.call(focus,display,0,true,0);settle();
  yes(!(Boolean)get("imeHidePending") && !(Boolean)get("rawIme") && !(Boolean)get("ime"));
  h.until(SystemClock.now+ImeLatch.SHOW_DELAY_MS+10);
  yes((Long)get("imeTimerRuns")==imeRuns && (Integer)get("cap")==0);
  PowerManager.interactive=true;XposedBridge.call(focus,display,0,true,0);settle();
  yes((Boolean)get("imeHidePending"));
  Config.flags.put("ime",false);XposedBridge.call(focus,display,0,true,0);settle();
  yes(!(Boolean)get("imeHidePending"));
  h.until(SystemClock.now+ImeLatch.SHOW_DELAY_MS+10);
  yes((Long)get("imeTimerRuns")==imeRuns);
  Config.flags.put("ime",true);XposedBridge.call(focus,display,0,true,0);settle();
  h.until(SystemClock.now+ImeLatch.SHOW_DELAY_MS);
  yes((Boolean)get("ime") && (Integer)get("cap")==60);
  AdaptivePolicy.imeScrollInteraction();settle();
  yes((Boolean)get("imeHidePending") && (Integer)get("cap")==120);
  h.until(SystemClock.now+ImeLatch.SCROLL_GRACE_MS);
  yes((Integer)get("cap")==60);
  display.provider.shown=false;XposedBridge.call(focus,display,0,true,0);settle();
  h.until(SystemClock.now+ImeLatch.HIDE_GRACE_MS);
  yes(!(Boolean)get("ime") && !(Boolean)get("imeHidePending") && (Integer)get("cap")==120);
  // A rejected post must not permanently wedge the latest-only drain.
  Handler old=(Handler)get("worker");RejectOnceHandler rejected=new RejectOnceHandler();
  set("worker",rejected);long failures=(Long)get("scenePostFailures");
  window.pkg="com.test.mail";XposedBridge.call(focus,display,0,true,0);
  yes((Long)get("scenePostFailures")-failures==1);
  XposedBridge.call(focus,display,0,true,0);settle();
  yes(get("pkg").equals("com.test.mail") && (Integer)get("cap")==90);
  set("worker",old);
  System.out.println("PASS "+checks+" native focus-event / no-surface-traversal / coalescing / split-screen / keyboard owner / screen-off assertions");
 }
}
