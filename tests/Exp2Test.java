package com.ltpoxcos;
import android.os.*;
import com.ltpoxcos.xp.*;
import java.lang.reflect.*;
public class Exp2Test {
 static int checks;static void yes(boolean value){checks++;if(!value)throw new AssertionError("exp2 "+checks);}
 static Object get(Class<?> c,String n)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);return f.get(null);}
 static Object call(Object o,String n,Class<?>[] types,Object...args)throws Exception{return XposedBridge.call(o.getClass().getDeclaredMethod(n,types),o,args);}
 public static void main(String[] args)throws Exception{
  VideoFrameEvidence.Sample a=new VideoFrameEvidence.Sample(10,20,100,100),b=new VideoFrameEvidence.Sample(10,20,136,125);
  yes(!VideoFrameEvidence.stablePlayback(a,b,1000));yes(VideoFrameEvidence.stablePlayback(a,b,1000,true));yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(10,20,136,173),1000,true));yes(!VideoFrameEvidence.stablePlayback(a,new VideoFrameEvidence.Sample(10,20,100,125),1000,true));
  String root="  Layer [293] VRI-test.app/Main#0\nownerPid=42 frame=100 isVisible=true\n";
  RootFrame first=RootFrame.parse(root,"test.app",42);yes(first!=null);yes(RootFrame.same(first,RootFrame.parse(root,"test.app",42)));yes(!RootFrame.same(first,RootFrame.parse(root.replace("frame=100","frame=101"),"test.app",42)));yes(RootFrame.parse(root,"other.app",42)==null);yes(RootFrame.same(first,RootFrame.parse(root+root,"test.app",42)));
  Config.hz=144;Config.flags.put("gate144",true);SystemClock.now=10000;Handler main=new Handler();Idle144Policy.start(main,()->{});Idle144Policy.interaction();SurfaceSnapshot.dump=root+root;Idle144Policy.scene("test.app",42,true,true);
  Handler io=(Handler)get(Idle144Policy.class,"io");io.until(11000);yes(!Idle144Policy.active());io.until(12500);yes(Idle144Policy.active());yes(Idle144Policy.owner("test.app"));yes(!Idle144Policy.owner("other.app"));yes(Idle144Policy.status().contains("nextSampleDelayMs:2000"));
  int queued=io.tasks.values().stream().mapToInt(java.util.List::size).sum();long due=io.tasks.firstKey();
  for(int n=0;n<100;n++) Idle144Policy.scene("test.app",42,true,true);
  yes(io.tasks.values().stream().mapToInt(java.util.List::size).sum()==queued);
  yes(io.tasks.firstKey()==due); // preserve the existing sampling interval

  Method discover=Hook.class.getDeclaredMethod("hasExpectedRateMap",ClassLoader.class);discover.setAccessible(true);yes((Boolean)discover.invoke(null,Exp2Test.class.getClassLoader()));Field selectedMode=Hook.class.getDeclaredField("selectedSettingMode");selectedMode.setAccessible(true);selectedMode.setInt(null,2);
  Method install=Hook.class.getDeclaredMethod("hookDefaultWindowRate",ClassLoader.class);install.setAccessible(true);install.invoke(null,Exp2Test.class.getClassLoader());yes(Hook.bindingStatus().contains("default-window-rate=bound:"));Method bindAll=Hook.class.getDeclaredMethod("hookAll",String.class,Class.class,String.class,XC_MethodHook.class);bindAll.setAccessible(true);bindAll.invoke(null,"test-missing",Exp2Test.class,"missingMethod",new XC_MethodHook(){});yes(Hook.bindingStatus().contains("test-missing=not-found"));com.android.server.wm.OplusRefreshRatePolicyImpl nativePolicy=new com.android.server.wm.OplusRefreshRatePolicyImpl();nativePolicy.mPickRefreshRateData.name="test.app";yes((Integer)call(nativePolicy,"getWindowPreferredModeId",new Class<?>[]{int.class},4)==3);selectedMode.setInt(null,3);yes((Integer)call(nativePolicy,"getWindowPreferredModeId",new Class<?>[]{int.class},4)==3);selectedMode.setInt(null,2);nativePolicy.mPickRefreshRateData.name="other.app";yes((Integer)call(nativePolicy,"getWindowPreferredModeId",new Class<?>[]{int.class},4)==4);nativePolicy.mPickRefreshRateData.name="test.app";
  Method allowed=AnimationPolicy.class.getDeclaredMethod("allowed",int.class);allowed.setAccessible(true);allowed.invoke(null,85);yes(!Idle144Policy.active());Field interactionAt=Idle144Policy.class.getDeclaredField("interactionAt");interactionAt.setAccessible(true);interactionAt.setLong(null,SystemClock.now-1200);Method setIdle=Idle144Policy.class.getDeclaredMethod("setIdle",boolean.class);setIdle.setAccessible(true);setIdle.invoke(null,true);yes(Idle144Policy.active());
  Config.flags.put("disable_ltpo",true);yes(!Idle144Policy.active());Config.flags.remove("disable_ltpo");yes(Idle144Policy.active());
  Idle144Policy.interaction();yes(!Idle144Policy.active());yes((Integer)call(nativePolicy,"getWindowPreferredModeId",new Class<?>[]{int.class},4)==4);io.until(15000);yes(Idle144Policy.active());SurfaceSnapshot.dump=root.replace("frame=100","frame=101");io.until(15500);yes(Idle144Policy.active());io.until(16700);yes(!Idle144Policy.active());io.until(17700);yes(Idle144Policy.active());
  SurfaceSnapshot.dump="unrecognized dump";Idle144Policy.interaction();io.until(18900);yes(!Idle144Policy.active());yes(Idle144Policy.status().contains("failureStreak:1"));yes(Idle144Policy.status().contains("nextSampleDelayMs:1000"));io.until(19900);yes(Idle144Policy.status().contains("failureStreak:2"));yes(Idle144Policy.status().contains("nextSampleDelayMs:2000"));SurfaceSnapshot.dump=root+root;Idle144Policy.interaction();io.until(21100);yes(Idle144Policy.status().contains("failureStreak:0"));yes(Idle144Policy.status().contains("nextSampleDelayMs:1000"));Idle144Policy.scene("test.app",42,true,false);yes(!Idle144Policy.active());Config.hz=165;Config.flags.clear();
  io.until(30000);Config.hz=144;Config.flags.put("gate144",true);Idle144Policy.interaction();Idle144Policy.scene("test.app",42,true,true);
  io.until(32200);yes(Idle144Policy.active());yes(Idle144Policy.status().contains("nextSampleDelayMs:2000"));
  io.until(36200);yes(Idle144Policy.active());yes(Idle144Policy.status().contains("nextSampleDelayMs:3000"));
  SurfaceSnapshot.dump=root.replace("frame=100","frame=101");io.until(39200);yes(!Idle144Policy.active());yes(Idle144Policy.status().contains("nextSampleDelayMs:1000"));
  SurfaceSnapshot.dump=root;io.until(41200);yes(Idle144Policy.active());Idle144Policy.interaction();yes(!Idle144Policy.active());
  Idle144Policy.scene("test.app",42,true,false);
  io.until(SystemClock.now);
  yes(io.tasks.isEmpty());yes(Idle144Policy.status().contains("nextSampleDelayMs:0"));
  // Inactive scenes can change owner repeatedly without scheduling evidence work.
  long disabledSamples=(Long)get(Idle144Policy.class,"samples");
  for(int n=0;n<100;n++) Idle144Policy.scene("inactive."+n,n+100,true,false);
  yes(io.tasks.isEmpty());yes((Long)get(Idle144Policy.class,"samples")==disabledSamples);
  yes(get(Idle144Policy.class,"pkg").equals("inactive.99"));
  Idle144Policy.scene("test.app",42,true,true);
  yes(!io.tasks.isEmpty()); // activation still schedules fresh evidence
  Idle144Policy.scene("test.app",42,true,false);
  io.until(SystemClock.now);
  yes(io.tasks.isEmpty());yes(!Idle144Policy.active());
  Config.hz=165;Config.flags.clear();
  yes(!ScopeRestart.COMMAND.contains("system_server"));yes(ScopeRestart.COMMAND.contains("com.android.systemui"));
  System.out.println("PASS "+checks+" exp2 ambient/144-transition/wallpaper/double-tap assertions");
 }
}
