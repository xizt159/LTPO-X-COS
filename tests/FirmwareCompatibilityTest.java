package com.ltpoxcos;

import android.util.SparseArray;
import java.lang.reflect.Method;

/** Equivalence to the pre-extraction gates, and native adapter failure boundaries. */
public final class FirmwareCompatibilityTest {
  private static int checks;
  private static void check(boolean ok, String label) {
    checks++;
    if (!ok) throw new AssertionError(label);
  }

  // Frozen baseline predicates from main, independent of production helpers.
  private static boolean oldCos17(String m, String d, int sdk) {
    return "CPH2747".equals(m) && sdk == 37
        && ("CPH2747_17.0.2.301".equals(d) || "CPH2747_17.0.2.301(EX01)".equals(d));
  }
  private static boolean oldDynamic(String m, String d, int sdk) {
    if (d == null) return false;
    if (oldCos17(m, d, sdk)) return true;
    String prefix;
    if ("CPH2745".equals(m) && sdk == 37) prefix = "CPH2745_17.0.2.301";
    else if ("CPH2747".equals(m) && sdk == 36) prefix = "CPH2747_16.0.10.601";
    else return false;
    return d.equals(prefix) || d.startsWith(prefix + "(");
  }
  private static void gates() {
    String[] models = {null, "", "CPH2747", "CPH2745", "CPH2749", "cph2747"};
    String[] displays = {null, "", "CPH2747_17.0.2.301", "CPH2747_17.0.2.301(EX01)",
        "CPH2747_17.0.2.301(EX02)", "CPH2747_17.0.2.302(EX01)",
        "CPH2745_17.0.2.301", "CPH2745_17.0.2.301(EX01)", "CPH2745_17.0.2.301(",
        "CPH2745_17.0.2.302(EX01)", "CPH2747_16.0.10.601", "CPH2747_16.0.10.601(EX01)",
        "CPH2747_16.0.10.601(EX02)", "CPH2747_16.0.10.602(EX01)", "unknown"};
    String[] increments = {null, "", "B.R4T3.9e0c88_1d54cf4_1d4dd3d", "other"};
    for (String m : models) for (String d : displays) for (int sdk : new int[]{35,36,37,38})
      for (String i : increments) {
        String label = m + "/" + d + "/" + sdk + "/" + i;
        boolean dyn = oldDynamic(m,d,sdk);
        boolean c86 = "CPH2745".equals(m) && sdk == 37
            && (dyn || "B.R4T3.9e0c88_1d54cf4_1d4dd3d".equals(i));
        boolean aod = "CPH2747".equals(m) && "CPH2747_16.0.10.601(EX01)".equals(d);
        check(FirmwareCompatibility.cos17Cph2747(m,d,sdk) == oldCos17(m,d,sdk), "COS17 " + label);
        check(FirmwareCompatibility.dynamicFrameBuild(m,d,sdk) == dyn, "dynamic " + label);
        check(FirmwareCompatibility.c86(m,d,sdk,i) == c86, "C86 " + label);
        check(FirmwareCompatibility.dynamicFrameSupported(m,d,sdk,i) == (c86 || dyn), "supported " + label);
        check(FirmwareCompatibility.workshopAod(m,d) == aod, "AOD " + label);
      }
  }

  static class Parent { private final int value = 42; }
  static final class Child extends Parent {}
  static final class Range {
    private final float mMinRefreshRate, mMaxRefreshRate;
    Range(float min, float max) { mMinRefreshRate = min; mMaxRefreshRate = max; }
  }
  static final class RenderVote {
    private final Range mRefreshRateVote;
    RenderVote(float min, float max) { mRefreshRateVote = new Range(min,max); }
  }
  static final class BaseModeRefreshRateVote {
    private final float mAppRequestBaseModeRefreshRate;
    private BaseModeRefreshRateVote(float rate) { mAppRequestBaseModeRefreshRate = rate; }
  }
  private static RenderVote render(float min, float max) { return new RenderVote(min,max); }
  private static RenderVote absent(float min, float max) { return null; }
  private static RenderVote failing(float min, float max) { throw new IllegalStateException(); }
  private static Method factory(String name) throws Exception {
    Method m = FirmwareCompatibilityTest.class.getDeclaredMethod(name,float.class,float.class);
    m.setAccessible(true);
    return m;
  }
  private static void unchanged(SparseArray<Object> copy, Object render, Object base, String label) {
    check(copy.get(1) == render && copy.get(2) == base, label);
  }
  private static void adapter() throws Exception {
    check(Integer.valueOf(42).equals(NativeFields.field(new Child(),"value")), "inherited private field");
    check(NativeFields.field(new Child(),"unknown") == null, "unknown field");
    check(NativeFields.field(null,"value") == null, "null target");
    Object render = new RenderVote(0,90), base = new BaseModeRefreshRateVote(90);
    SparseArray<Object> original = new SparseArray<>();
    original.put(1,render); original.put(2,base);
    Object unrelated = new Object(); original.put(3,unrelated);
    for (int target : new int[]{120,165}) {
      SparseArray<Object> copy = original.clone();
      check(PairedVoteAdapterCos17.rewrite(copy,target,1,2,4,factory("render")), "valid pair");
      check(copy.get(1) != render && copy.get(2) != base, "replacement instances");
      check(((RenderVote)copy.get(1)).mRefreshRateVote.mMaxRefreshRate == target, "new render");
      check(((RenderVote)copy.get(1)).mRefreshRateVote.mMinRefreshRate == 0, "zero floor preserved");
      check(((BaseModeRefreshRateVote)copy.get(2)).mAppRequestBaseModeRefreshRate == target, "new base");
      check(copy.get(3) == unrelated, "unrelated vote preserved");
      unchanged(original,render,base,"original votes");
      check(((RenderVote)render).mRefreshRateVote.mMaxRefreshRate == 90
          && ((BaseModeRefreshRateVote)base).mAppRequestBaseModeRefreshRate == 90, "original values");
    }
    for (String name : new String[]{"absent","failing"}) {
      SparseArray<Object> copy = original.clone();
      check(!PairedVoteAdapterCos17.rewrite(copy,165,1,2,4,factory(name)), "factory " + name);
      unchanged(copy,render,base,"atomic failure " + name);
    }
    for (int[] p : new int[][]{{-1,2,4},{1,-1,4},{1,1,4},{1,2,2},{1,2,1},{5,2,6}}) {
      SparseArray<Object> copy = original.clone();
      check(!PairedVoteAdapterCos17.rewrite(copy,165,p[0],p[1],p[2],factory("render")), "priority");
      unchanged(copy,render,base,"invalid priority unchanged");
    }
    for (Object bad : new Object[]{null,new Object(),new RenderVote(1,90),new RenderVote(0,120)}) {
      SparseArray<Object> copy = original.clone(); copy.put(1,bad);
      check(!PairedVoteAdapterCos17.rewrite(copy,165,1,2,4,factory("render")), "invalid render");
      unchanged(copy,bad,base,"invalid render unchanged");
    }
    SparseArray<Object> copy = original.clone();
    Object badBase = new BaseModeRefreshRateVote(60); copy.put(2,badBase);
    check(!PairedVoteAdapterCos17.rewrite(copy,165,1,2,4,factory("render")), "invalid base");
    unchanged(copy,render,badBase,"invalid base unchanged");
  }
  public static void main(String[] args) throws Exception {
    gates(); adapter();
    System.out.println("PASS " + checks + " firmware gate equivalence / native reflection / paired-vote assertions");
  }
}
