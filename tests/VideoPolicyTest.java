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
        set(VideoIdlePolicy.class,"active",true);set(VideoIdlePolicy.class,"lease",SystemClock.now+1800);
    }
    public static void main(String[]args)throws Exception{
        String fixture=Files.readString(Path.of(args[0]));
        VideoFrameEvidence.Sample a=VideoFrameEvidence.parse(fixture,"com.google.android.youtube",42);
        yes(a!=null);yes(a.video==306&&a.ui==293);yes(a.videoFrame==5540&&a.uiFrame==1062);
        yes(VideoFrameEvidence.parse(fixture,"other.app",42)==null);
        yes(VideoFrameEvidence.parse(fixture,"com.google.android.youtube",99)==null);
        yes(VideoFrameEvidence.parse("Permission denied","com.google.android.youtube",42)==null);
        yes(VideoFrameEvidence.parse(fixture.replace("isOpaque=true","isOpaque=false"),"com.google.android.youtube",42)==null);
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
        arm();set(VideoIdlePolicy.class,"previous",a);set(VideoIdlePolicy.class,"previousAt",SystemClock.now-1000);
        set(VideoIdlePolicy.class,"lastInput",SystemClock.now-2500L);SurfaceSnapshot.dump=fixture.replace("frame=5540","frame=5570").replace("frame=1062","frame=1074");sample();yes(!VideoIdlePolicy.watching());
        arm();set(VideoIdlePolicy.class,"previous",a);set(VideoIdlePolicy.class,"previousAt",SystemClock.now-1000);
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
        SurfaceSnapshot.dump="Permission denied";
        io.until(SystemClock.now+1000);yes(!VideoIdlePolicy.watching());yes(io.tasks.firstKey()==SystemClock.now+1000);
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
        call("renewLease",new Class<?>[]{long.class,long.class},token,now);
        Runnable oldExpiry=(Runnable)get(VideoIdlePolicy.class,"leaseExpiry");
        yes(oldExpiry!=null && main.tasks.get(now+VideoIdlePolicy.LEASE_MS+1).contains(oldExpiry));
        SystemClock.now=now+1000;
        call("renewLease",new Class<?>[]{long.class,long.class},token,SystemClock.now);
        Runnable newExpiry=(Runnable)get(VideoIdlePolicy.class,"leaseExpiry");
        yes(newExpiry!=oldExpiry && main.tasks.values().stream().noneMatch(list->list.contains(oldExpiry)));
        SystemClock.now=now+VideoIdlePolicy.LEASE_MS+1;
        oldExpiry.run();yes(VideoIdlePolicy.watching());
        main.until(now+1000+VideoIdlePolicy.LEASE_MS+1);yes(!VideoIdlePolicy.watching());
        yes(get(VideoIdlePolicy.class,"leaseExpiry")==null);

        // A pause or screen-off cancels delayed surface reads and expiry timers.
        arm();call("renewLease",new Class<?>[]{long.class,long.class},token,SystemClock.now);
        call("schedule",new Class<?>[]{long.class},1000L);
        Runnable sampleTask=(Runnable)get(VideoIdlePolicy.class,"SAMPLE_TASK");
        yes(io.tasks.values().stream().anyMatch(list->list.contains(sampleTask)));
        call("state",new Class<?>[]{PlaybackState.class},new PlaybackState(2));
        yes(io.tasks.values().stream().noneMatch(list->list.contains(sampleTask)));
        yes(get(VideoIdlePolicy.class,"leaseExpiry")==null && !VideoIdlePolicy.watching());
        arm();token=((java.util.concurrent.atomic.AtomicLong)get(VideoIdlePolicy.class,"GENERATION")).get();
        call("renewLease",new Class<?>[]{long.class,long.class},token,SystemClock.now);
        call("schedule",new Class<?>[]{long.class},1000L);
        VideoIdlePolicy.screen(false);io.until(SystemClock.now);
        yes(io.tasks.values().stream().noneMatch(list->list.contains(sampleTask)));
        yes(get(VideoIdlePolicy.class,"leaseExpiry")==null && !VideoIdlePolicy.watching());
        // Dormant foreground churn never posts evidence work. Retain the latest owner.
        io.tasks.clear();main.tasks.clear();
        for(int n=0;n<100;n++) VideoIdlePolicy.scene("inactive."+n,n+100,true,false);
        yes(io.tasks.isEmpty());yes(get(VideoIdlePolicy.class,"pkg").equals("inactive.99"));

        // Exercise real callback registration/unregistration with a controlled media owner.
        class Controller extends MediaController {
            int registrations, releases, reads;
            Callback current;
            int playback=3;
            @Override public PlaybackState getPlaybackState(){reads++;return new PlaybackState(playback);}
            @Override public void registerCallback(Callback c,Handler h){registrations++;current=c;}
            @Override public void unregisterCallback(Callback c){yes(c==current);releases++;current=null;}
        }
        Controller session=new Controller();
        set(VideoIdlePolicy.class,"controllers",java.util.Collections.singletonList(session));
        call("select",new Class<?>[0]);yes(session.reads==0&&session.registrations==0);
        VideoIdlePolicy.scene("com.google.android.youtube",42,true,true);
        io.until(SystemClock.now);
        yes(session.registrations==1&&session.reads==1&&VideoIdlePolicy.playingVideo());
        MediaController.Callback stale=session.current;
        VideoIdlePolicy.screen(false);io.until(SystemClock.now);
        yes(session.releases==1&&session.current==null&&!VideoIdlePolicy.playingVideo());
        yes(io.tasks.isEmpty());
        stale.onPlaybackStateChanged(new PlaybackState(3));
        call("select",new Class<?>[0]); // active-session list refresh while disabled
        yes(session.reads==1&&session.registrations==1&&io.tasks.isEmpty());
        VideoIdlePolicy.scene("com.google.android.youtube",42,true,true);
        io.until(SystemClock.now);
        yes(session.registrations==2&&session.reads==2&&VideoIdlePolicy.playingVideo());
        stale.onPlaybackStateChanged(new PlaybackState(2));
        stale.onSessionDestroyed();yes(VideoIdlePolicy.playingVideo()&&session.current!=null);
        // Screen off then wake before queued cancellation cannot detach the new scene.
        VideoIdlePolicy.screen(false);
        VideoIdlePolicy.scene("com.google.android.youtube",42,true,true);
        io.until(SystemClock.now);yes(session.releases==1&&VideoIdlePolicy.playingVideo());
        // Feature disable uses the same restoration path as screen-off.
        Config.flags.put("video",false);
        VideoIdlePolicy.scene("com.google.android.youtube",42,true,true);
        io.until(SystemClock.now);
        yes(session.releases==2&&session.current==null&&io.tasks.isEmpty());
        Config.flags.remove("video");
        System.out.println("PASS "+checks+" real-fixture/playback/input/lease/race/vendor-candidate assertions");
    }
}
