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
}
