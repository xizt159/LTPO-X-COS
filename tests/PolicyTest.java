package com.ltpoxcos;
import java.util.Arrays;
import java.util.Map;
public class PolicyTest {
 static int checks;
 static void yes(boolean v){checks++;if(!v)throw new AssertionError("check "+checks);}
 static void eq(int a,int b){checks++;if(a!=b)throw new AssertionError(a+" != "+b);}
 static String layer(String pkg,int pid,int id,long frame){return "layer: format:YUV dataspace:BT709 name:SurfaceView["+pkg+"/Player]\n"
  +"  Layer ["+id+"] SurfaceView["+pkg+"/Player](BLAST)#7\nownerPid="+pid+" frame="+frame+" bounds={0,0,1080,800}\n"
  +"isVisible=true isOpaque=true blend=NONE (1) alpha=1.000000\nrequestedFrameRate: {30 Hz}\n";}
 public static void main(String[]args){
  eq(7,RateProfile.highRateId(id->id==7?165:0));
  eq(9,RateProfile.highRateId(id->id==9?165:id==4?144:0));
  eq(4,RateProfile.highRateId(id->id==4?144:id==3?120:0));
  eq(-1,RateProfile.highRateId(id->id==8||id==9?165:0));
  eq(-1,RateProfile.highRateId(id->0));
  eq(-1,RateProfile.highRateId(id->{throw new IllegalArgumentException();}));
  eq(4,RateProfile.rateId(144,Map.of(60,2,120,3,144,4,165,7),2));
  eq(4,RateProfile.rateId(165,Map.of(60,2,120,3,144,4),2));
  eq(2,RateProfile.rateId(60,Map.of(60,2,120,3),9));
  Map<String,Boolean> cameras=Map.of("com.oplus.camera",true);
  yes(LockCameraPolicy.active(true,true,true,"com.android.systemui",java.util.Collections.emptySet()));
  yes(LockCameraPolicy.active(true,true,false,"com.oplus.camera",cameras.keySet()));
  yes(!LockCameraPolicy.active(true,false,true,"com.android.systemui",java.util.Collections.emptySet()));
  yes(!LockCameraPolicy.active(false,true,true,"com.android.systemui",java.util.Collections.emptySet()));
  yes(!LockCameraPolicy.active(true,true,false,"com.example.app",cameras.keySet()));
  eq(120,LockCameraPolicy.ceiling(165,true));eq(90,LockCameraPolicy.ceiling(90,true));eq(165,LockCameraPolicy.ceiling(165,false));
  eq(165,DisplayRatePolicy.apply(120,165,144,0,0,true,false,false,false));
  eq(144,DisplayRatePolicy.apply(120,0,144,0,0,false,true,false,false));
  eq(90,DisplayRatePolicy.apply(165,0,0,90,0,false,false,true,false));
  eq(165,DisplayRatePolicy.apply(120,0,0,0,165,false,false,false,true));
  eq(144,DisplayRatePolicy.apply(120,165,144,0,0,true,true,false,false));
  eq(165,DisplayRatePolicy.apply(165,0,0,0,0,true,true,true,true));
  yes(DisplayRatePolicy.isShadeTitle("NotificationShade"));
  yes(DisplayRatePolicy.isShadeTitle("NotificationShadeWindow"));
  yes(DisplayRatePolicy.isShadeTitle("com.android.systemui.QuickSettingsWindow"));
  yes(DisplayRatePolicy.isShadeTitle("Quick Settings"));
  yes(!DisplayRatePolicy.isShadeTitle("System UI"));
  yes(DisplayRatePolicy.cameraActive(144,true,true,true,false));
  yes(!DisplayRatePolicy.cameraActive(144,false,true,true,false));
  yes(!DisplayRatePolicy.cameraActive(144,true,false,true,false));
  yes(!DisplayRatePolicy.cameraActive(144,true,true,false,false));
  yes(!DisplayRatePolicy.cameraActive(144,true,true,true,true));
  WakeGate wake=new WakeGate();
  yes(!wake.wantsLock(WakeGate.PanelState.ON,true,false,0,false));
  yes(wake.wantsLock(WakeGate.PanelState.ON,false,false,1000,false));
  yes(wake.wantsLock(WakeGate.PanelState.OFF,false,false,1010,false));
  yes(wake.wantsLock(WakeGate.PanelState.ON,true,false,1100,false));
  eq(900,(int)wake.remaining(1100));
  yes(wake.wantsLock(WakeGate.PanelState.ON,true,false,1900,false));
  yes(!wake.wantsLock(WakeGate.PanelState.ON,true,false,2000,false));
  WakeGate unlock=new WakeGate();
  yes(unlock.wantsLock(WakeGate.PanelState.ON,true,true,10,false));
  yes(unlock.wantsLock(WakeGate.PanelState.ON,true,false,20,false));
  eq(900,(int)unlock.remaining(20));
  yes(unlock.wantsLock(WakeGate.PanelState.ON,true,false,300,true));
  eq(620,(int)unlock.remaining(300));
  yes(!unlock.wantsLock(WakeGate.PanelState.ON,true,false,920,false));
  yes(!unlock.wantsLock(WakeGate.PanelState.DOZE,false,false,1000,false));
  yes(!unlock.wantsLock(WakeGate.PanelState.OTHER,true,false,1100,false));
  for(int mode:new int[]{165})for(int peak:new int[]{165}){
   int[] nativeTable={10,33,33,peak,33,peak,33,peak,33,peak,33,0,0};int[] saved=nativeTable.clone();
   int[] idle=RateProfile.reserveIdleTable(mode,nativeTable);yes(idle!=null&&idle!=nativeTable);yes(Arrays.equals(nativeTable,saved));
   eq(10,idle[0]);eq(0,idle[11]);eq(0,idle[12]);for(int i=1;i<=10;i++)eq(1,idle[i]);
  }
  yes(RateProfile.reserveIdleTable(120,new int[13])==null);
  yes(RateProfile.reserveIdleTable(144,new int[10])==null);
  yes(RateProfile.reserveIdleTable(144,null)==null);
  yes(RateProfile.reserveIdleTable(144,new int[]{10,33,33,144,33,144,33,144,33,144,33,0,1})==null);
  eq(165,AdaptiveState.effective(true,false));eq(60,AdaptiveState.effective(true,true));
  eq(0,AdaptiveState.effective(false,true));eq(0,AdaptiveState.effective(false,false));
  ImeLatch ime=new ImeLatch();yes(!ime.observe(true,0));eq(300,(int)ime.deadline());yes(!ime.observe(true,100));yes(!ime.value(299));yes(ime.value(300));
  yes(ime.observe(false,310));yes(ime.value(409));yes(!ime.value(410));
  yes(!ime.observe(true,1000));yes(ime.value(1300));yes(ime.scrollInteraction(1350));
  yes(ime.scrolling(1849));yes(!ime.scrolling(1850));eq(-1,(int)ime.deadline());
  yes(ime.observe(false,1900));eq(2000,(int)ime.deadline());yes(ime.value(1999));yes(!ime.value(2000));
  yes(!ime.observe(true,2100));yes(!ime.value(2399));yes(ime.value(2400));
  for(int key=0;key<20;key++){long at=2500+100*key;yes(ime.observe(true,at));yes(ime.observe(false,at+5));yes(ime.observe(true,at+20));}
  ime.clear();yes(!ime.value(10000));eq(-1,(int)ime.deadline());
  yes(!ime.observe(true,11000));ime.clear();yes(!ime.value(12000));
  ReapplyCooldown cooldown=new ReapplyCooldown();
  yes(cooldown.begin(100));yes(!cooldown.begin(100));yes(!cooldown.available(100));
  cooldown.finish(150,true);yes(!cooldown.available(3149));eq(1,(int)cooldown.remaining(3149));
  yes(cooldown.available(3150));yes(cooldown.begin(3150));cooldown.finish(3151,false);
  yes(cooldown.available(3151));yes(cooldown.begin(3151));cooldown.finish(3152,true);
  yes(!cooldown.begin(3152));yes(cooldown.begin(6152));
  System.out.println("PASS "+checks+" profile/IME assertions");
 }
}
