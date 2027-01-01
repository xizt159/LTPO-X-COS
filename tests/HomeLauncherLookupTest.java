package com.ltpoxcos;

import android.app.ActivityManager;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import java.util.Arrays;
import java.util.Collections;

public final class HomeLauncherLookupTest {
  private static int checks;
  private static final String STOCK = "com.android.launcher", THIRD = "de.example.home";
  private static final Context context = new Context();
  private static void yes(boolean value, String message) {
    checks++; if (!value) throw new AssertionError(message);
  }
  private static ResolveInfo home(String p, String name) {
    ResolveInfo r = new ResolveInfo();
    r.activityInfo.packageName = p;
    r.activityInfo.name = name;
    return r;
  }
  private static void set(int user, ResolveInfo resolved, String role, ResolveInfo... candidates) {
    PackageManager.homeDefaults.put(user, resolved);
    PackageManager.homeCandidates.put(user, Arrays.asList(candidates));
    RoleManager.holders.put(user, role == null ? Collections.emptyList() : Collections.singletonList(role));
  }
  private static Object field(String name) throws Exception {
    java.lang.reflect.Field f = AdaptivePolicy.class.getDeclaredField(name);
    f.setAccessible(true);
    return f.get(null);
  }
  private static void setField(String name, Object value) throws Exception {
    java.lang.reflect.Field f = AdaptivePolicy.class.getDeclaredField(name);
    f.setAccessible(true);
    f.set(null, value);
  }
  static final class RenderVote {
    final Range mRefreshRateVote;
    RenderVote(float min, float max) { mRefreshRateVote = new Range(min,max); }
  }
  static final class Range {
    final float mMinRefreshRate, mMaxRefreshRate;
    Range(float min,float max){mMinRefreshRate=min;mMaxRefreshRate=max;}
  }
  static final class BaseModeRefreshRateVote {
    final float mAppRequestBaseModeRefreshRate;
    BaseModeRefreshRateVote(float rate){mAppRequestBaseModeRefreshRate=rate;}
  }
  private static void thermal(float max, boolean known) throws Exception {
    for (String name : new String[]{"thermalHook","thermalKnown","thermalMax"}) {
      java.lang.reflect.Field f=AnimationPolicy.class.getDeclaredField(name);f.setAccessible(true);
      if(name.equals("thermalMax"))f.setFloat(null,max);
      else f.setBoolean(null,name.equals("thermalHook") || known);
    }
  }
  private static void voteChecks() throws Exception {
    // Match the exact Test 4 shape in the director's own native vote storage.
    com.android.server.display.mode.DisplayModeDirector director=new com.android.server.display.mode.DisplayModeDirector();
    setField("director",director);setField("appRenderPriority",7);setField("appBasePriority",6);
    java.lang.reflect.Method getVotes=director.mVotesStorage.getClass().getDeclaredMethod("getVotes",int.class);
    RenderVote nativeRender=new RenderVote(0f,90f);
    BaseModeRefreshRateVote nativeBase=new BaseModeRefreshRateVote(90f);
    Object thermalVote=new Object(),fodVote=new Object(),userPeak=new Object();
    director.mVotesStorage.votes.put(6,nativeBase);director.mVotesStorage.votes.put(7,nativeRender);
    director.mVotesStorage.votes.put(9,userPeak);director.mVotesStorage.votes.put(21,thermalVote);director.mVotesStorage.votes.put(24,fodVote);
    // Balanced: default and launcher equal 120. No existing high-surface path.
    Config.hz=120;
    java.lang.reflect.Method recompute=AdaptivePolicy.class.getDeclaredMethod("recompute");recompute.setAccessible(true);recompute.invoke(null);
    thermal(Float.POSITIVE_INFINITY,true);
    yes(field("launcher120VoteOwner").equals(THIRD),"verified default launcher eligible at 120");
    android.util.SparseArray<?> copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7) instanceof com.android.server.display.mode.RateVote,"native render copy raised");
    com.android.server.display.mode.RateVote raised=(com.android.server.display.mode.RateVote)copy.get(7);
    yes(raised.min==0&&raised.max==120f,"min remains adaptive, max120");
    yes(((BaseModeRefreshRateVote)copy.get(6)).mAppRequestBaseModeRefreshRate==120f,"matching base preference");
    yes(copy.get(9)==userPeak && copy.get(21)==thermalVote && copy.get(24)==fodVote,"user physical peak and safety votes preserved");
    yes(director.mVotesStorage.votes.get(6)==nativeBase&&director.mVotesStorage.votes.get(7)==nativeRender,"native storage untouched");
    thermal(90f,true);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==nativeRender&&copy.get(6)==nativeBase,"live thermal cap blocks");
    thermal(Float.POSITIVE_INFINITY,false);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==nativeRender,"unknown thermal blocks");
    thermal(Float.POSITIVE_INFINITY,true);
    RenderVote fixed=new RenderVote(90f,90f);director.mVotesStorage.votes.put(7,fixed);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==fixed&&copy.get(6)==nativeBase,"explicit nonzero min preserved");
    director.mVotesStorage.votes.put(7,nativeRender);
    BaseModeRefreshRateVote mismatch=new BaseModeRefreshRateVote(60f);director.mVotesStorage.votes.put(6,mismatch);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==nativeRender&&copy.get(6)==mismatch,"nonmatching base not changed");
    director.mVotesStorage.votes.put(6,nativeBase);
    setField("rawIme",true);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==nativeRender,"IME guard");
    setField("rawIme",false);
    setField("recentsProtectedSurface",true);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==nativeRender,"protected scene guard");
    setField("recentsProtectedSurface",false);
    Config.flags.put("refresh",false);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,0);
    yes(copy.get(7)==nativeRender,"master disabled");
    Config.flags.put("refresh",true);
    copy=(android.util.SparseArray<?>)com.ltpoxcos.xp.XposedBridge.call(getVotes,director.mVotesStorage,1);
    yes(copy.get(7)==nativeRender,"other display unchanged");
    Config.hz=90;recompute.invoke(null);
  }
  private static void integration(ResolveInfo stock, ResolveInfo third) throws Exception {
    android.os.Build.MODEL="CPH2747";
    android.os.Build.DISPLAY="CPH2747_17.0.2.301(EX01)";
    android.os.Build.VERSION.SDK_INT=37;
    set(0, stock, STOCK, stock);
    Config.flags.put("app_policies", true);
    Config.flags.put("video", false);
    Config.flags.put("ime", false);
    Config.flags.put("disable_ltpo", false);
    Config.hz=90;Config.launcherHz=120;
    AdaptivePolicy.install(HomeLauncherLookupTest.class.getClassLoader());
    setField("context", context);
    java.lang.reflect.Method init=AdaptivePolicy.class.getDeclaredMethod("initialize");
    init.setAccessible(true);init.invoke(null);
    Handler worker=(Handler)field("worker");
    com.android.server.wm.DisplayContent display=new com.android.server.wm.DisplayContent();
    com.android.server.wm.DisplayContent.Window window=new com.android.server.wm.DisplayContent.Window();
    display.mCurrentFocus=window;
    java.lang.reflect.Method focus=display.getClass().getDeclaredMethod("updateFocusedWindowLocked",int.class,boolean.class,int.class);
    window.pkg=THIRD;
    com.ltpoxcos.xp.XposedBridge.call(focus,display,0,true,0);
    worker.until(android.os.SystemClock.now);
    yes(!AdaptivePolicy.isLauncherPackage(THIRD) && (Integer)field("cap")==90, "ordinary foreground before role change");
    set(0, third, THIRD, stock);
    RoleManager.emit("android.app.role.HOME",0);
    worker.until(android.os.SystemClock.now);
    yes(AdaptivePolicy.isLauncherPackage(THIRD) && (Integer)field("cap")==120, "role change applies launcher policy to same foreground without reboot");
    yes(((String)field("reason")).contains("launcher=120"), "launcher reason");
    voteChecks();
    int reads=PackageManager.reads;
    for(int i=0;i<20;i++) com.ltpoxcos.xp.XposedBridge.call(focus,display,0,true,0);
    worker.until(android.os.SystemClock.now);
    yes(reads==PackageManager.reads, "repeated focus no PM queries");
    window.pkg="normal.app";
    com.ltpoxcos.xp.XposedBridge.call(focus,display,0,true,0);
    worker.until(android.os.SystemClock.now);
    yes((Integer)field("cap")==90 && reads==PackageManager.reads, "normal app not promoted or queried when listener ready");
    window.pkg=THIRD;
    com.ltpoxcos.xp.XposedBridge.call(focus,display,0,true,0);
    worker.until(android.os.SystemClock.now);
    set(0, stock, STOCK, stock, third);
    RoleManager.emit("android.app.role.HOME",0);
    worker.until(android.os.SystemClock.now);
    yes(!AdaptivePolicy.isLauncherPackage(THIRD) && (Integer)field("cap")==90, "switch back drops former default policy");
    window.pkg=STOCK;
    com.ltpoxcos.xp.XposedBridge.call(focus,display,0,true,0);
    worker.until(android.os.SystemClock.now);
    yes((Integer)field("cap")==120, "stock launcher preserved");
  }
  public static void main(String[] args) throws Exception {
    ResolveInfo stock = home(STOCK, STOCK + ".Launcher"), third = home(THIRD, THIRD + ".Home");
    set(0, stock, STOCK, stock);
    HomeLauncherLookup.Result r = HomeLauncherLookup.read(context);
    yes(r.resolved && r.packages.equals(Collections.singleton(STOCK)), "stock default");

    // Exact Test 3 discrepancy: third-party resolved HOME/role but not query result.
    set(0, third, THIRD, stock);
    r = HomeLauncherLookup.read(context);
    yes(r.resolved && r.packages.contains(THIRD) && r.packages.contains(STOCK), "verified third-party plus stock Recents");
    yes(r.status.contains("via:role"), "role provenance");
    try { r.packages.clear(); throw new AssertionError("mutable cache"); }
    catch (UnsupportedOperationException expected) { checks++; }

    set(0, stock, STOCK, stock, third);
    r = HomeLauncherLookup.read(context);
    yes(!r.packages.contains(THIRD), "former default not recognized");
    set(0, third, STOCK, stock);
    yes(!HomeLauncherLookup.read(context).packages.contains(THIRD), "role mismatch");
    RoleManager.holders.put(0, Arrays.asList(STOCK, THIRD));
    yes(!HomeLauncherLookup.read(context).resolved, "ambiguous role");
    set(0, home("android", "com.android.internal.app.ResolverActivity"), null, stock);
    yes(!HomeLauncherLookup.read(context).resolved, "resolver not default");
    set(0, home("com.android.settings", "x.FallbackHome"), "com.android.settings", stock);
    yes(!HomeLauncherLookup.read(context).resolved, "fallback home excluded");
    third.activityInfo.exported = false;
    set(0, third, THIRD, stock);
    yes(!HomeLauncherLookup.read(context).resolved, "nonexported excluded");
    third.activityInfo.exported = true;

    set(0, third, THIRD, stock);
    PackageManager.failQuery = true;
    yes(HomeLauncherLookup.read(context).packages.equals(Collections.singleton(THIRD)), "role verified even query fails");
    PackageManager.failQuery = false;
    RoleManager.failRead = true;
    yes(!HomeLauncherLookup.read(context).resolved, "unverified third-party not promoted");
    set(0, third, THIRD, stock, third);
    yes(HomeLauncherLookup.read(context).status.contains("via:query"), "role bridge fallback verified by query");
    RoleManager.failRead = false;
    PackageManager.failResolve = true;
    yes(!HomeLauncherLookup.read(context).resolved, "resolve fails closed");
    PackageManager.failResolve = false;

    set(10, home("other.user.home", "other.user.Home"), "other.user.home");
    ActivityManager.user = 10;
    r = HomeLauncherLookup.read(context);
    yes(r.packages.equals(Collections.singleton("other.user.home")), "foreground Android user scoped, no prior user");
    PackageManager.switchDuringResolve = true;
    yes(HomeLauncherLookup.read(context).packages.isEmpty(), "user changes mid lookup discard results");
    PackageManager.switchDuringResolve = false;
    ActivityManager.user = -1;
    yes(HomeLauncherLookup.read(context).packages.isEmpty(), "unknown user");
    ActivityManager.user = 0;

    Handler worker = new Handler(Looper.getMainLooper());
    int[] changes = {0};
    yes(HomeLauncherLookup.listen(context, worker, () -> changes[0]++), "role registered");
    yes(RoleManager.observedUser == -1, "all-users role listener");
    RoleManager.emit("android.app.role.BROWSER", 0);
    RoleManager.emit("android.app.role.HOME", 0);
    worker.until(android.os.SystemClock.now + 1);
    yes(changes[0] == 1, "only HOME role triggers");
    RoleManager.failListener = true;
    yes(!HomeLauncherLookup.listen(context, worker, () -> {}), "listener failure nonfatal");
    RoleManager.failListener = false;
    integration(stock, third);
    System.out.println("HomeLauncherLookupTest: " + checks + " checks PASS");
  }
}
