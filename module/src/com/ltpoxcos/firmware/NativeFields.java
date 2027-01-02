package com.ltpoxcos;

import java.lang.reflect.Field;

/** Existing superclass-aware native field lookup; inaccessible/unknown shape returns null. */
final class NativeFields {
  private NativeFields() {}

  static Object field(Object o, String name) {
    if (o == null) return null;
    for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
      try {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
      } catch (NoSuchFieldException ignored) {
      } catch (Throwable ignored) {
        return null;
      }
    return null;
  }
  /** Legacy Hook lookup: keep looking in superclasses even after access errors. */
  static Object fieldContinuing(Object obj, String name) {
    if (obj == null) {
      return null;
    }
    Class<?> c = obj.getClass();
    while (c != null) {
      try {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(obj);
      } catch (Throwable ignored) {
        c = c.getSuperclass();
      }
    }
    return null;
  }
}
