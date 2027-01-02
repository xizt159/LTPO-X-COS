package com.ltpoxcos;

import static com.ltpoxcos.NativeFields.field;

import android.util.SparseArray;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Translates the inspected native 0..90 render/base90 vote pair in a copied
 * vote list. The calling shared policy owns all build, foreground, thermal,
 * mode, cap and profile eligibility. Never mutate the OEM vote objects.
 */
final class PairedVoteAdapterCos17 {
  private PairedVoteAdapterCos17() {}

  static boolean rewrite(SparseArray<Object> copy, int target, int appRenderPriority,
      int appBasePriority, int baselinePriority, Method renderVote) {
    if (appRenderPriority < 0 || appBasePriority < 0 || appRenderPriority == appBasePriority
        || appRenderPriority >= baselinePriority || appBasePriority >= baselinePriority) return false;
    Object render = copy.get(appRenderPriority), base = copy.get(appBasePriority);
    if (render == null || base == null
        || !render.getClass().getSimpleName().equals("RenderVote")
        || !base.getClass().getSimpleName().equals("BaseModeRefreshRateVote")) return false;
    Object range = field(render, "mRefreshRateVote");
    if (range == null) range = render;
    Object min = field(range, "mMinRefreshRate"), max = field(range, "mMaxRefreshRate");
    Object rate = field(base, "mAppRequestBaseModeRefreshRate");
    if (!(min instanceof Number) || !(max instanceof Number) || !(rate instanceof Number)
        || ((Number) min).floatValue() != 0f
        || !near90(((Number) max).floatValue()) || !near90(((Number) rate).floatValue())) return false;
    try {
      Constructor<?> ctor = base.getClass().getDeclaredConstructor(float.class);
      ctor.setAccessible(true);
      // Construct both before making either change; unknown native shape fails closed.
      Object newBase = ctor.newInstance((float) target);
      Object newRender = renderVote.invoke(null, 0f, (float) target);
      if (newBase == null || newRender == null) return false;
      copy.put(appBasePriority, newBase);
      copy.put(appRenderPriority, newRender);
      return true;
    } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
    return false;
  }

  private static boolean near90(float rate) {
    return Math.abs(rate - 90f) < 0.1f;
  }
}
