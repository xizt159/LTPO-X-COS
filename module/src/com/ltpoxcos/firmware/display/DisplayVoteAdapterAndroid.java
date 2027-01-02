package com.ltpoxcos;

import static com.ltpoxcos.NativeFields.field;

import android.util.SparseArray;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Native Android vote construction and resolved range translation.
 * The caller owns eligibility, cap selection, locking and exception recovery.
 */
final class DisplayVoteAdapterAndroid {
  private DisplayVoteAdapterAndroid() {}

  static void addCeiling(SparseArray<Object> copy, int slot, float physical, float render,
      Method physicalVote, Method renderVote, Constructor<?> combined) throws Exception {
    List<Object> all = new ArrayList<>();
    Object old = copy.get(slot);
    if (old != null) all.add(old);
    all.add(physicalVote.invoke(null, 0f, physical + 0.01f));
    all.add(renderVote.invoke(null, 0f, render + 0.01f));
    copy.put(slot, combined.newInstance(all));
  }

  static void clampResolvedRanges(Object specs, float ceiling) throws Exception {
    clampRangePair(field(specs, "primary"), ceiling);
    Object appRequest = field(specs, "appRequest");
    if (appRequest != null) clampRangePair(appRequest, ceiling);
  }

  private static void clampRangePair(Object ranges, float ceiling) throws Exception {
    if (ranges == null) throw new IllegalStateException("refresh-ranges-unavailable");
    boolean physical = clampRangeMax(field(ranges, "physical"), ceiling);
    boolean render = clampRangeMax(field(ranges, "render"), ceiling);
    if (!physical || !render) throw new IllegalStateException("refresh-ranges-unavailable");
  }

  private static boolean clampRangeMax(Object range, float ceiling) throws Exception {
    if (range == null) return false;
    Field max = null;
    for (Class<?> c = range.getClass(); c != null && max == null; c = c.getSuperclass()) {
      try {
        max = c.getDeclaredField("max");
      } catch (NoSuchFieldException ignored) {
      }
    }
    if (max == null) return false;
    max.setAccessible(true);
    Object value = max.get(range);
    if (!(value instanceof Number)) throw new IllegalStateException("refresh-range-max-type");
    float current = ((Number) value).floatValue();
    if (current > ceiling) {
      if (max.getType() == float.class) max.setFloat(range, ceiling);
      else if (max.getType() == Float.class) max.set(range, Float.valueOf(ceiling));
      else if (max.getType() == double.class) max.setDouble(range, ceiling);
      else if (max.getType() == Double.class) max.set(range, Double.valueOf(ceiling));
      else throw new IllegalStateException("refresh-range-max-type");
    }
    return true;
  }

}
