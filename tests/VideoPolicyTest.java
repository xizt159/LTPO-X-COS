package com.ltpoxcos;
import java.lang.reflect.*;
import java.nio.file.*;
import android.os.*;
import android.view.*;
import android.media.session.*;
import com.ltpoxcos.xp.XposedBridge;

public class VideoPolicyTest {
    static int checks;
    static void yes(boolean b){checks++;if(!b)throw new AssertionError("video check "+checks);}
    static void set(Class<?> c,String n,Object v)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);f.set(null,v);}
    static Object get(Class<?> c,String n)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);return f.get(null);}
    static Object call(String n,Class<?>[] types,Object...args)throws Exception{Method m=VideoIdlePolicy.class.getDeclaredMethod(n,types);m.setAccessible(true);return m.invoke(null,args);}
    static void sample()throws Exception{call("sample",new Class<?>[0]);}
    static void arm()throws Exception{
        set(VideoIdlePolicy.class,"pkg","com.google.android.youtube");set(VideoIdlePolicy.class,"pid",42);
        set(VideoIdlePolicy.class,"full",true);set(VideoIdlePolicy.class,"enabled",true);set(VideoIdlePolicy.class,"playing",true);
        set(VideoIdlePolicy.class,"held",false);set(VideoIdlePolicy.class,"lastInput",SystemClock.now-10000L);
        set(VideoIdlePolicy.class,"mode",VideoMode.BATTERY);set(VideoIdlePolicy.class,"targetRate",60);set(VideoIdlePolicy.class,"active",true);set(VideoIdlePolicy.class,"lease",SystemClock.now+1800);
    }
    public static void main(String[]args)throws Exception{
        String fixture=Files.readString(Path.of(args[0]));
        VideoFrameEvidence.Sample a=VideoFrameEvidence.parse(fixture,"com.google.android.youtube",42);
        yes(a!=null);yes(a.video==306&&a.ui==293);yes(a.videoFrame==5540&&a.uiFrame==1062);
        yes(VideoFrameEvidence.parse(fixture,"other.app",42)==null);
        yes(VideoFrameEvidence.parse(fixture,"com.google.android.youtube",99)==null);
        yes(VideoFrameEvidence.parse("Permission denied","com.google.android.youtube",42)==null);
        yes(VideoFrameEvidence.parse(fixture.replace("isOpaque=true","isOpaque=false"),"com.google.android.youtube",42)==null);
        VideoFrameEvidence.Inspection info=new VideoFrameEvidence.Inspection();
        yes(VideoFrameEvidence.parse(fixture,"com.google.android.youtube",42,info)!=null);
        yes(info.result.equals("matched")&&info.videoAccepted==1&&info.uiAccepted==1);
        yes(info.surfaceNames>0&&info.surfaceOwner>0&&info.yuvNames>0&&info.surfaceBlend>0);
        info=new VideoFrameEvidence.Inspection();
        yes(VideoFrameEvidence.parse(fixture,"com.google.android.youtube",99,info)==null);
        yes(info.surfaceNames>0&&info.surfaceOwner==0&&info.videoAccepted==0);
        info=new VideoFrameEvidence.Inspection();
        yes(VideoFrameEvidence.parse(fixture.replace("isOpaque=true","isOpaque=false"),"com.google.android.youtube",42,info)==null);
        yes(info.surfaceYuv>0&&info.surfaceOpaque==0&&info.videoAccepted==0);
        info=new VideoFrameEvidence.Inspection();
        yes(VideoFrameEvidence.parse(fixture.replace("VRI-com.google.android.youtube/","Other-com.google.android.youtube/"),"com.google.android.youtube",42,info)==null);
        yes(info.videoAccepted==1&&info.uiAccepted==0);
        yes(!info.status().contains("com.google.android.youtube"));
        // Synthetic alternate naming fixture, not a captured VLC dump.
        String activityFixture=fixture.replace("VRI-com.google.android.youtube/","com.google.android.youtube/");
        info=new VideoFrameEvidence.Inspection();
        VideoFrameEvidence.Sample alternate=VideoFrameEvidence.parse(activityFixture,"com.google.android.youtube",42,info);
        yes(alternate!=null&&alternate.ui==293&&alternate.video==306);
        yes(info.uiNames==0&&info.activityUiAccepted==1&&info.uiPath.equals("activity-window"));
        yes(VideoFrameEvidence.parse(activityFixture.replace("HomeActivity#293","HomeActivity(BLAST)#293"),"com.google.android.youtube",42)!=null);
        yes(VideoFrameEvidence.parse(activityFixture.replace("HomeActivity#293","OtherActivity#293"),"com.google.android.youtube",42)==null);
        yes(VideoFrameEvidence.parse(activityFixture.replaceFirst("ownerPid=42","ownerPid=99"),"com.google.android.youtube",42)==null);
        yes(VideoFrameEvidence.parse(activityFixture.replaceFirst("isVisible=true","isVisible=false"),"com.google.android.youtube",42)==null);
        yes(VideoFrameEvidence.parse(activityFixture.replaceFirst("visible reason= buffer=87209310950210","visible reason= no-buffer"),"com.google.android.youtube",42)==null);
        yes(VideoFrameEvidence.parse(activityFixture.replaceFirst("alpha=1.000000","alpha=0.500000"),"com.google.android.youtube",42)==null);
        String extraUi=activityFixture.substring(0,activityFixture.indexOf("  Layer [306]")).replace("[293]","[294]").replace("#293","#294");
        info=new VideoFrameEvidence.Inspection();
        yes(VideoFrameEvidence.parse(activityFixture+"\n"+extraUi,"com.google.android.youtube",42,info)==null);
        yes(info.activityUiAccepted==2);
        // Original VRI match still wins; overlapping fallback doesn't override it.
        info=new VideoFrameEvidence.Inspection();
        yes(VideoFrameEvidence.parse(fixture+"\n"+extraUi,"com.google.android.youtube",42,info)!=null&&info.uiPath.equals("vri"));
        yes(VideoFrameEvidence.stablePlayback(alternate,VideoFrameEvidence.parse(activityFixture.replace("frame=5540","frame=5564"),"com.google.android.youtube",42),1000));
        String photosFixture=fixture.replace("com.google.android.youtube","com.google.android.apps.photos");
        VideoFrameEvidence.Sample photos=VideoFrameEvidence.parse(photosFixture,"com.google.android.apps.photos",42);
        yes(photos!=null&&photos.videoFrame==5540);
        VideoFrameEvidence.Sample b=VideoFrameEvidence.parse(fixture.replace("frame=5540","frame=5570"),"com.google.android.youtube",42);
        yes(VideoFrameEvidence.stablePlayback(a,b,1000));
        yes(VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(306,293,5570,1065),1000));
        yes(VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(306,293,5570,1068),1000));
        yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(306,293,5570,1069),1000));
        yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(306,293,5570,1061),1000));
        yes(!VideoFrameEvidence.stablePlayback(a,a,1000));
        yes(!VideoFrameEvidence.stablePlayback(a,b,100));yes(!VideoFrameEvidence.stablePlayback(a,b,3000));
        yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(306,293,5570,1074),1000));
        yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(306,293,5705,1062),1000));
        yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(307,293,5570,1062),1000));
        yes(!VideoFrameEvidence.stablePlayback(null,b,1000));

        yes(VideoFrameEvidence.stablePlayback(new VideoFrameEvidence.Sample(498,488,2371,692),new VideoFrameEvidence.Sample(498,488,2405,696),1135));
        yes(VideoFrameEvidence.stablePlayback(new VideoFrameEvidence.Sample(498,488,2405,696),new VideoFrameEvidence.Sample(498,488,2439,699),1114));
        yes(VideoFrameEvidence.stablePlayback(new VideoFrameEvidence.Sample(498,488,2439,699),new VideoFrameEvidence.Sample(498,488,2473,702),1163));
        yes(VideoFrameEvidence.stablePlayback(new VideoFrameEvidence.Sample(498,488,2473,702),new VideoFrameEvidence.Sample(498,488,2508,707),1161));

        Handler main=new Handler(),io=new Handler();set(VideoIdlePolicy.class,"main",main);set(VideoIdlePolicy.class,"io",io);
        final int[] notifications={0};set(VideoIdlePolicy.class,"changed",(Runnable)()->notifications[0]++);
        VideoIdlePolicy.installInput(VideoPolicyTest.class.getClassLoader());yes((Boolean)get(VideoIdlePolicy.class,"inputHook"));
        arm();set(VideoIdlePolicy.class,"playing",false);yes(!(Boolean)call("eligible",new Class<?>[0]));
        set(VideoIdlePolicy.class,"pkg","com.google.android.apps.photos");yes((Boolean)call("eligible",new Class<?>[0]));
        SystemClock.now=10000;set(VideoIdlePolicy.class,"active",false);set(VideoIdlePolicy.class,"previous",null);set(VideoIdlePolicy.class,"pending",false);
        SurfaceSnapshot.dump=photosFixture;sample();yes(!VideoIdlePolicy.watching());
        SystemClock.now=11000;SurfaceSnapshot.dump=photosFixture.replace("frame=5540","frame=5570").replace("frame=1062","frame=1065");
        sample();yes(VideoIdlePolicy.watching());yes(VideoIdlePolicy.playingVideo());
        SystemClock.now=10000;arm();set(VideoIdlePolicy.class,"active",false);SurfaceSnapshot.dump=fixture;sample();yes(!VideoIdlePolicy.watching());
        SystemClock.now=11000;SurfaceSnapshot.dump=fixture.replace("frame=5540","frame=5570").replace("frame=1062","frame=1065");sample();yes(VideoIdlePolicy.watching());
        yes(VideoIdlePolicy.watchingPackage("com.google.android.youtube"));yes(!VideoIdlePolicy.watchingPackage("other.app"));
        set(VideoIdlePolicy.class,"full",false);yes(!VideoIdlePolicy.watching());set(VideoIdlePolicy.class,"full",true);
        set(VideoIdlePolicy.class,"playing",false);yes(!VideoIdlePolicy.watching());set(VideoIdlePolicy.class,"playing",true);
        SystemClock.now=13000;yes(!VideoIdlePolicy.watching());

        arm();Method input=com.android.server.wm.PointerEventDispatcher.class.getDeclaredMethod("onInputEvent",InputEvent.class);
        Object dispatcher=new com.android.server.wm.PointerEventDispatcher();
        io.tasks.clear();
        for(int i=0;i<20;i++) XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE));
        yes(io.tasks.size()==1&&io.tasks.firstEntry().getValue().size()==1);
        io.until(SystemClock.now);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN));yes(!VideoIdlePolicy.watching());yes(VideoIdlePolicy.recentInteraction());
        SystemClock.now+=5000;yes(VideoIdlePolicy.recentInteraction()); // A finger held still must not be capped.
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_UP));yes(VideoIdlePolicy.recentInteraction());
        SystemClock.now+=2001;yes(!VideoIdlePolicy.recentInteraction());
        arm();call("state",new Class<?>[]{PlaybackState.class},new PlaybackState(2));yes(!VideoIdlePolicy.watching());
        arm();VideoIdlePolicy.scene("other.app",99,true,true);yes(!VideoIdlePolicy.watching());
        arm();VideoIdlePolicy.screen(false);yes(!VideoIdlePolicy.watching());
        arm();set(VideoIdlePolicy.class,"previous",a);set(VideoIdlePolicy.class,"previousAt",SystemClock.now-1000);set(VideoIdlePolicy.class,"previousGeneration",((java.util.concurrent.atomic.AtomicLong)get(VideoIdlePolicy.class,"GENERATION")).get());
        set(VideoIdlePolicy.class,"lastInput",SystemClock.now-2500L);SurfaceSnapshot.dump=fixture.replace("frame=5540","frame=5570").replace("frame=1062","frame=1074");sample();yes(!VideoIdlePolicy.watching());
        arm();set(VideoIdlePolicy.class,"previous",a);set(VideoIdlePolicy.class,"previousAt",SystemClock.now-1000);set(VideoIdlePolicy.class,"previousGeneration",((java.util.concurrent.atomic.AtomicLong)get(VideoIdlePolicy.class,"GENERATION")).get());
        SurfaceSnapshot.dump=fixture.replace("frame=5540","frame=5570");
        SurfaceSnapshot.duringRead=()->{try{XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN));}catch(Exception e){throw new RuntimeException(e);}};
        sample();yes(!VideoIdlePolicy.watching());SurfaceSnapshot.duringRead=null;

        Method discover=Hook.class.getDeclaredMethod("hasExpectedRateMap",ClassLoader.class);discover.setAccessible(true);
        yes((Boolean)discover.invoke(null,VideoPolicyTest.class.getClassLoader()));set(Hook.class,"selectedSettingMode",2);
        Method install=Hook.class.getDeclaredMethod("hookDefaultWindowRate",ClassLoader.class);install.setAccessible(true);install.invoke(null,VideoPolicyTest.class.getClassLoader());
        com.android.server.wm.OplusRefreshRatePolicyImpl policy=new com.android.server.wm.OplusRefreshRatePolicyImpl();
        Method candidate=policy.getClass().getDeclaredMethod("getWindowPreferredModeId",int.class);
        arm();set(Hook.class,"selectedSettingMode",3);yes((Integer)XposedBridge.call(candidate,policy,7)==2);set(Hook.class,"selectedSettingMode",2);
        arm();for(int request:new int[]{1,3,4,7})yes((Integer)XposedBridge.call(candidate,policy,request)==2);
        yes((Integer)XposedBridge.call(candidate,policy,2)==2);yes((Integer)XposedBridge.call(candidate,policy,6)==6);
        policy.mPickRefreshRateData.name="com.android.systemui";yes((Integer)XposedBridge.call(candidate,policy,7)==7);
        policy.mPickRefreshRateData.name="com.google.android.youtube";set(VideoIdlePolicy.class,"playing",false);yes((Integer)XposedBridge.call(candidate,policy,7)==7);
        arm();XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN));yes((Integer)XposedBridge.call(candidate,policy,7)==7);
        Hook.refreshVideoPolicy();yes(policy.refreshed>0);
        // The actual adaptive policy must cap only verified watching, and release on input.
        set(AdaptivePolicy.class,"worker",main);set(AdaptivePolicy.class,"context",new android.content.Context());
        set(AdaptivePolicy.class,"ready",true);set(AdaptivePolicy.class,"interactive",true);set(AdaptivePolicy.class,"ime",false);
        set(AdaptivePolicy.class,"pkg","com.google.android.youtube");set(AdaptivePolicy.class,"pid",42);set(AdaptivePolicy.class,"sceneFull",true);
        Method recompute=AdaptivePolicy.class.getDeclaredMethod("recompute");recompute.setAccessible(true);
        set(VideoIdlePolicy.class,"changed",(Runnable)()->{try{recompute.invoke(null);}catch(Exception e){throw new RuntimeException(e);}});
        arm();recompute.invoke(null);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN));main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==165);
        arm();recompute.invoke(null);call("state",new Class<?>[]{PlaybackState.class},new PlaybackState(2));main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==165);
        arm();set(AdaptivePolicy.class,"rawIme",true);recompute.invoke(null);yes((Integer)get(AdaptivePolicy.class,"cap")==165);yes(!VideoIdlePolicy.watching());
        set(AdaptivePolicy.class,"rawIme",false);
        ImeLatch imeLatch=(ImeLatch)get(AdaptivePolicy.class,"IME");imeLatch.clear();
        imeLatch.observe(true,SystemClock.now);SystemClock.now+=ImeLatch.SHOW_DELAY_MS;imeLatch.value(SystemClock.now);
        arm();set(AdaptivePolicy.class,"rawIme",true);set(AdaptivePolicy.class,"ime",true);recompute.invoke(null);yes((Integer)get(AdaptivePolicy.class,"cap")==60);yes(!VideoIdlePolicy.watching());
        set(VideoIdlePolicy.class,"imeTouchSlopSquared",100f);
        set(AdaptivePolicy.class,"imeBounds",new android.graphics.Rect(0,200,1000,1000));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN,100,300));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE,300,100));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_UP,300,100));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN,100,100));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE,102,102));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE,120,100));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==165);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_UP,120,100));
        main.until(SystemClock.now+ImeLatch.SCROLL_GRACE_MS);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE,150,100));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN,100,100));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_CANCEL,100,100));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE,300,100));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_SCROLL));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==165);
        main.until(SystemClock.now+ImeLatch.SCROLL_GRACE_MS);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        set(AdaptivePolicy.class,"imeBounds",null);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN,100,100));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE,300,100));
        main.until(SystemClock.now);yes((Integer)get(AdaptivePolicy.class,"cap")==60);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_UP,300,100));
        set(AdaptivePolicy.class,"rawIme",false);imeLatch.clear();
        set(AdaptivePolicy.class,"ime",false);recompute.invoke(null);yes((Integer)get(AdaptivePolicy.class,"cap")==165);
        arm();set(AdaptivePolicy.class,"sceneFull",false);recompute.invoke(null);yes((Integer)get(AdaptivePolicy.class,"cap")==165);
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        ((java.util.concurrent.atomic.AtomicBoolean)get(VideoIdlePolicy.class,"INPUT_SCHEDULE_POSTED")).set(false);
        arm();set(VideoIdlePolicy.class,"playing",false);long inputAt=SystemClock.now;
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE));
        yes(io.tasks.isEmpty());yes((Long)get(VideoIdlePolicy.class,"lastInput")==inputAt);

        arm();set(VideoIdlePolicy.class,"active",false);set(VideoIdlePolicy.class,"previous",null);
        SurfaceSnapshot.dump=fixture;sample();yes(io.tasks.firstKey()==SystemClock.now+500);
        SurfaceSnapshot.dump=fixture.replace("frame=5540","frame=5555").replace("frame=1062","frame=1063");
        io.until(SystemClock.now+500);yes(VideoIdlePolicy.watching());
        String evaluated = VideoIdlePolicy.status();
        yes(evaluated.contains("lastEvaluation:{sample:"));
        yes(evaluated.contains(",mode:Battery,ceilingHz:60,videoFps:30.0"));
        yes(evaluated.contains("outcome:confirmed"));
        // Live lease can vanish when leaving playback; previous evaluation stays observable.
        int lastSamples = (int)(long)(Long)get(VideoIdlePolicy.class,"snapshots");
        call("invalidate",new Class<?>[]{String.class},"test-foreground-switch");
        yes(!VideoIdlePolicy.watching());
        yes(VideoIdlePolicy.status().contains("lastEvaluation:{sample:" + lastSamples + ",ageMs:0,mode:Battery,ceilingHz:60"));
        SurfaceSnapshot.dump="Permission denied";
        io.until(SystemClock.now+1000);yes(!VideoIdlePolicy.watching());yes(io.tasks.firstKey()==SystemClock.now+1000);
        yes(VideoIdlePolicy.status().contains("outcome:no-visible-video,surfaceEvidence:{result:layer-count-mismatch,headers:0"));
        io.until(SystemClock.now+1000);yes(io.tasks.firstKey()==SystemClock.now+2000);
        io.until(SystemClock.now+2000);yes(io.tasks.firstKey()==SystemClock.now+4000);
        io.until(SystemClock.now+4000);yes(io.tasks.firstKey()==SystemClock.now+4000);
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_MOVE));
        io.until(SystemClock.now);yes(io.tasks.firstKey()==SystemClock.now+VideoIdlePolicy.QUIET_MS+20);
        call("state",new Class<?>[]{PlaybackState.class},new PlaybackState(2));
        call("state",new Class<?>[]{PlaybackState.class},new PlaybackState(3));
        yes(io.tasks.firstKey()==SystemClock.now);
        // A renewed evidence lease must have exactly one live expiry;
        // a dequeued stale runnable must not invalidate the newer lease.
        call("invalidate",new Class<?>[]{String.class},"test-reset");
        io.tasks.clear();main.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        set(VideoIdlePolicy.class,"changed",(Runnable)()->notifications[0]++);
        arm();set(VideoIdlePolicy.class,"active",false);
        long now=SystemClock.now;
        long token=((java.util.concurrent.atomic.AtomicLong)get(VideoIdlePolicy.class,"GENERATION")).get();
        call("renewLease",new Class<?>[]{long.class,long.class,int.class},token,now,60);
        Runnable oldExpiry=(Runnable)get(VideoIdlePolicy.class,"leaseExpiry");
        yes(oldExpiry!=null && main.tasks.get(now+VideoIdlePolicy.LEASE_MS+1).contains(oldExpiry));
        SystemClock.now=now+1000;
        call("renewLease",new Class<?>[]{long.class,long.class,int.class},token,SystemClock.now,60);
        Runnable newExpiry=(Runnable)get(VideoIdlePolicy.class,"leaseExpiry");
        yes(newExpiry!=oldExpiry && main.tasks.values().stream().noneMatch(list->list.contains(oldExpiry)));
        SystemClock.now=now+VideoIdlePolicy.LEASE_MS+1;
        oldExpiry.run();yes(VideoIdlePolicy.watching());
        main.until(now+1000+VideoIdlePolicy.LEASE_MS+1);yes(!VideoIdlePolicy.watching());
        yes(get(VideoIdlePolicy.class,"leaseExpiry")==null);

        // A pause or screen-off cancels delayed surface reads and expiry timers.
        arm();call("renewLease",new Class<?>[]{long.class,long.class,int.class},token,SystemClock.now,60);
        call("schedule",new Class<?>[]{long.class},1000L);
        Runnable sampleTask=(Runnable)get(VideoIdlePolicy.class,"SAMPLE_TASK");
        yes(io.tasks.values().stream().anyMatch(list->list.contains(sampleTask)));
        call("state",new Class<?>[]{PlaybackState.class},new PlaybackState(2));
        yes(io.tasks.values().stream().noneMatch(list->list.contains(sampleTask)));
        yes(get(VideoIdlePolicy.class,"leaseExpiry")==null && !VideoIdlePolicy.watching());
        arm();token=((java.util.concurrent.atomic.AtomicLong)get(VideoIdlePolicy.class,"GENERATION")).get();
        call("renewLease",new Class<?>[]{long.class,long.class,int.class},token,SystemClock.now,60);
        call("schedule",new Class<?>[]{long.class},1000L);
        VideoIdlePolicy.screen(false);io.until(SystemClock.now);
        yes(io.tasks.values().stream().noneMatch(list->list.contains(sampleTask)));
        yes(get(VideoIdlePolicy.class,"leaseExpiry")==null && !VideoIdlePolicy.watching());
        // Cinema mode is opt-in and requires cadence + physical timing + exact OEM ID.
        yes(VideoMode.cadence(23.976)==24 && VideoMode.cadence(25)==25);
        yes(VideoMode.cadence(29.97)==30 && VideoMode.cadence(59.94)==60);
        yes(VideoMode.cadence(24.5)==0 && VideoMode.cadence(0)==0);
        VideoMode.CadenceWindow window=new VideoMode.CadenceWindow();
        // 23.4 fps from one interval: ambiguous alone, but pooled cadence resolves to 24.
        yes(window.add(1,12,500)==0);
        yes(window.add(1,24,1026)==0);
        yes(window.add(1,24,974)==24);
        yes(!window.consistent(24)); // 24.64 individually suggests 25; require old confirmation.
        yes(window.add(1,24,1000)==24);
        yes(window.status(24).contains("samples:3"));
        yes(window.add(1,30,1000)==0&&!window.ready());
        yes(window.add(1,30,1000)==0);
        yes(window.add(1,30,1000)==30);
        yes(window.add(2,24,1000)==0&&!window.ready());
        yes(window.add(2,25,1000)==0);
        yes(window.add(2,25,1000)==25);
        window.reset(3);
        yes(window.add(3,24,1000)==0);
        yes(window.add(3,25,1000)==0);
        yes(window.add(3,24,980)==0); // 24.497 fps, between families.
        window.reset(4);
        yes(window.add(4,23,983)==0);
        yes(window.add(4,23,983)==0);
        yes(window.add(4,23,983)==0); // persistently 23.4 is not assumed to be 24.
        yes(window.add(4,0,1000)==0&&!window.ready());
        window.reset(5);
        yes(window.add(5,12,500)==0);
        yes(window.add(5,24,1000)==0);
        yes(window.add(5,24,1000)==24 && window.consistent(24));
        yes(!window.consistent(25));
        yes(window.add(6,24,1000)==0&&!window.consistent(24));
        yes(VideoMode.matches(120,24) && !VideoMode.matches(60,24));
        yes(VideoMode.matches(60,30) && VideoMode.matches(60,60));
        yes(!VideoMode.matches(120,25) && !VideoMode.matches(144,50));
        set(VideoIdlePolicy.class,"displays",new android.hardware.display.DisplayManager());
        set(Hook.class,"rateIds",java.util.Map.of(60,2,90,1,120,3,144,4,165,7));
        yes((Integer)call("cinemaTarget",new Class<?>[]{double.class},24d)==120);
        yes((Integer)call("cinemaTarget",new Class<?>[]{double.class},30d)==60);
        yes((Integer)call("cinemaTarget",new Class<?>[]{double.class},25d)==0);
        yes((Integer)call("cinemaTarget",new Class<?>[]{double.class},50d)==0);
        // A 120-Hz ceiling may lower a 165-Hz candidate but must never promote 60/90.
        arm();set(Config.class,"selectedVideoMode",VideoMode.CINEMA);
        set(VideoIdlePolicy.class,"mode",VideoMode.CINEMA);
        set(VideoIdlePolicy.class,"targetRate",120);
        policy.mPickRefreshRateData.reqRate=0;
        yes((Integer)XposedBridge.call(candidate,policy,7)==3);
        yes(Hook.videoCandidateStatus().contains("pickedId:7,returnedId:3,decision:lowered"));
        yes((Integer)XposedBridge.call(candidate,policy,2)==2);
        yes(Hook.videoCandidateStatus().contains("pickedId:2,returnedId:2,decision:native-at-or-below-ceiling"));
        yes((Integer)XposedBridge.call(candidate,policy,1)==1);
        yes((Integer)XposedBridge.call(candidate,policy,6)==6);
        yes(Hook.videoCandidateStatus().contains("pickedId:6,returnedId:6,decision:unmapped"));
        policy.mPickRefreshRateData.reqRate=3;
        yes((Integer)XposedBridge.call(candidate,policy,7)==7);
        yes(Hook.videoCandidateStatus().contains("pickedId:7,returnedId:7,decision:window-request-or-unknown"));
        policy.mPickRefreshRateData.reqRate=-1;
        call("invalidate",new Class<?>[]{String.class},"cinema-test");
        yes(!VideoIdlePolicy.watching());
        set(Config.class,"selectedVideoMode",VideoMode.BATTERY);
        set(Config.class,"hz",90);
        yes((Integer)call("cinemaTarget",new Class<?>[]{double.class},24d)==0);
        set(Config.class,"hz",165);
        set(Hook.class,"rateIds",java.util.Map.of(60,2,90,1,165,7));
        yes((Integer)call("cinemaTarget",new Class<?>[]{double.class},24d)==0);
        // Verify the ordinary Provider diagnostic snapshot, not only the dumpsys status.
        // A new sampler result alone must not make the report key change.
        Method snapshot = AdaptivePolicy.class.getDeclaredMethod("diagnosticSnapshot");
        snapshot.setAccessible(true);
        Method reportKey = AdaptivePolicy.class.getDeclaredMethod("rateStatusKey");
        reportKey.setAccessible(true);
        arm();
        String before = (String) reportKey.invoke(null);
        long oldReportSample = VideoIdlePolicy.reportEvaluationSample();
        set(VideoIdlePolicy.class,"active",false);
        set(VideoIdlePolicy.class,"previous",null);
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        SurfaceSnapshot.dump=fixture;sample();
        SurfaceSnapshot.dump=fixture.replace("frame=5540","frame=5555").replace("frame=1062","frame=1063");
        io.until(SystemClock.now+500);
        yes(VideoIdlePolicy.reportEvaluationSample()==oldReportSample);
        yes(before.equals((String)reportKey.invoke(null)));
        String during = (String) snapshot.invoke(null);
        yes(during.contains("videoPolicy={mode:Battery,targetHz:60"));
        yes(during.contains("lastEvaluation:{sample:"));
        yes(during.contains("ceilingHz:60,videoFps:30.0"));
        // Direct foreground change: normal recompute can publish the last sample once,
        // even when rate policy has not otherwise changed.
        VideoIdlePolicy.scene("com.example.monitoring",43,true,true);
        yes(VideoIdlePolicy.reportEvaluationSample()>oldReportSample);
        yes(!before.equals((String)reportKey.invoke(null)));
        String afterKey = (String)reportKey.invoke(null);
        VideoIdlePolicy.scene("com.example.monitoring",43,true,true);
        yes(afterKey.equals((String)reportKey.invoke(null)));
        String after = (String)snapshot.invoke(null);
        yes(after.contains("videoPolicy={mode:Battery,targetHz:0"));
        yes(after.contains("ceilingHz:60,videoFps:30.0"));
        yes(after.contains("surfaceEvidence:{result:matched,headers:"));
        yes(after.contains("videoAccepted:1,uiAccepted:1"));
        yes(after.contains("mediaObserverRegistered:") && after.contains("candidate"));
        call("invalidate",new Class<?>[]{String.class},"alternate-ui-reset");
        set(Hook.class,"rateIds",java.util.Map.of(60,2,90,1,120,3,144,4,165,7));
        io.tasks.clear();main.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        arm();set(Config.class,"selectedVideoMode",VideoMode.CINEMA);
        set(VideoIdlePolicy.class,"mode",VideoMode.CINEMA);
        set(VideoIdlePolicy.class,"active",false);set(VideoIdlePolicy.class,"previous",null);
        SurfaceSnapshot.dump=activityFixture;sample();
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5552");
        io.until(SystemClock.now+500);yes(VideoIdlePolicy.targetRate()==0);
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5575");
        io.until(SystemClock.now+1000);yes(VideoIdlePolicy.targetRate()==0);
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5600");
        io.until(SystemClock.now+1000);yes(VideoIdlePolicy.targetRate()==0);
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5624");
        io.until(SystemClock.now+1000);
        yes(VideoIdlePolicy.targetRate()==120);
        yes(VideoIdlePolicy.status().contains("uiPath:activity-window"));
        yes(VideoIdlePolicy.status().contains("ceilingHz:120,videoFps:24.0"));
        yes(VideoIdlePolicy.status().contains("cadenceWindow:{samples:3,durationMs:3000,fps:24.0,family:24.0}"));
        XposedBridge.call(input,dispatcher,new MotionEvent(MotionEvent.ACTION_DOWN));
        yes(VideoIdlePolicy.targetRate()==0);
        // The last confirmed lease survives a later unconfirmed result/scene exit.
        yes(VideoIdlePolicy.status().contains("lastConfirmed:{sample:"));
        yes(VideoIdlePolicy.status().substring(VideoIdlePolicy.status().indexOf("lastConfirmed:")).contains("mode:Cinema,ceilingHz:120"));
        // Clear cadence on a new scene; simulate a strong 24 FPS window using
        // variable dump duration and precise dump midpoints. No fourth interval.
        call("invalidate",new Class<?>[]{String.class},"midpoint-reset");
        io.tasks.clear();main.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        arm();set(VideoIdlePolicy.class,"mode",VideoMode.CINEMA);
        set(VideoIdlePolicy.class,"active",false);set(VideoIdlePolicy.class,"previous",null);
        long origin=SystemClock.now;
        SurfaceSnapshot.duringRead=()->SystemClock.now+=100;
        SurfaceSnapshot.dump=activityFixture;sample();
        yes((Long)get(VideoIdlePolicy.class,"previousAt")==origin+50);
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        // Midpoints: +50, +550, +1550, +2550; completed reads at different times.
        SystemClock.now=origin+400;SurfaceSnapshot.duringRead=()->SystemClock.now+=300;
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5552");sample();
        yes(VideoIdlePolicy.targetRate()==0);
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        SystemClock.now=origin+1500;SurfaceSnapshot.duringRead=()->SystemClock.now+=100;
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5576");sample();
        yes(VideoIdlePolicy.targetRate()==0);
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        SystemClock.now=origin+2400;SurfaceSnapshot.duringRead=()->SystemClock.now+=300;
        SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5600");sample();
        yes(VideoIdlePolicy.targetRate()==120);
        yes(VideoIdlePolicy.status().contains("durationMs:2500,fps:24.0,family:24.0"));
        yes(VideoIdlePolicy.status().contains("lastReadMs:300"));
        // A generation change between samples invalidates the old endpoints
        // even when scene/input did not execute a sampler reset.
        long prevGeneration=(Long)get(VideoIdlePolicy.class,"previousGeneration");
        call("invalidate",new Class<?>[]{String.class},"generation-gap");
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        SurfaceSnapshot.duringRead=null;
        SystemClock.now=origin+3500;SurfaceSnapshot.dump=activityFixture.replace("frame=5540","frame=5624");
        sample();yes(VideoIdlePolicy.targetRate()==0);
        yes((Long)get(VideoIdlePolicy.class,"previousGeneration")!=prevGeneration);
        yes(VideoIdlePolicy.status().contains("outcome:first-sample"));
        // Changed configuration cannot initiate/renew sampling before scene update.
        set(Config.class,"selectedVideoMode",VideoMode.SYSTEM);
        int reads=SurfaceSnapshot.reads;sample();yes(SurfaceSnapshot.reads==reads);
        yes(!VideoIdlePolicy.watching());
        set(Config.class,"selectedVideoMode",VideoMode.CINEMA);
        // One slow native read releases the lease and suspends the video
        // sampler for the current process, including subsequent modes/scenes.
        arm();set(VideoIdlePolicy.class,"mode",VideoMode.CINEMA);
        set(VideoIdlePolicy.class,"targetRate",120);
        io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        SurfaceSnapshot.duringRead=()->SystemClock.now+=900;
        reads=SurfaceSnapshot.reads;sample();yes(SurfaceSnapshot.reads==reads+1);
        yes(VideoIdlePolicy.targetRate()==0 && io.tasks.isEmpty());
        yes(VideoIdlePolicy.status().contains("readSuspended:native-read-slow"));
        yes(VideoIdlePolicy.status().contains("outcome:native-read-slow"));
        yes(VideoIdlePolicy.status().substring(VideoIdlePolicy.status().indexOf("lastConfirmed:")).contains("mode:Cinema,ceilingHz:120"));
        reads=SurfaceSnapshot.reads;sample();yes(SurfaceSnapshot.reads==reads);
        set(Config.class,"selectedVideoMode",VideoMode.BATTERY);
        VideoIdlePolicy.scene("com.example.video",43,true,true);
        io.until(SystemClock.now+10000);yes(SurfaceSnapshot.reads==reads);
        // Simulate process restart for the independent failed-read case.
        set(VideoIdlePolicy.class,"readSuspended","none");
        arm();io.tasks.clear();set(VideoIdlePolicy.class,"pending",false);
        SurfaceSnapshot.duringRead=()->{throw new IllegalStateException("test native failure");};
        reads=SurfaceSnapshot.reads;sample();yes(SurfaceSnapshot.reads==reads+1);
        yes(VideoIdlePolicy.targetRate()==0&&io.tasks.isEmpty());
        yes(VideoIdlePolicy.status().contains("readSuspended:native-read-failed"));
        reads=SurfaceSnapshot.reads;sample();yes(SurfaceSnapshot.reads==reads);
        SurfaceSnapshot.duringRead=null;
        System.out.println("PASS "+checks+" real-fixture/playback/input/lease/race/vendor-candidate/export assertions");
    }
}
