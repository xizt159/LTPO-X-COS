package com.ltpoxcos;

/** One reversible native setting. The journal must be durable before any native write. */
final class NativeTapOverride {
  interface Access {
    String original();
    String current();
    boolean claim(String original);
    void disown();
    void clear();
    void write(String value);
  }

  private NativeTapOverride() {}

  static String sync(boolean enabled, Access access) {
    String original = access.original();
    if (original != null && !valid(original))
      throw new IllegalStateException("Invalid tap override journal");

    if (!enabled) {
      if (original == null) return "inactive";
      if ("1".equals(original) && "0".equals(access.current())) {
        access.write("1");
        if (!"1".equals(access.current()))
          throw new IllegalStateException("Native tap restore not confirmed");
        access.clear();
        return "restored";
      }
      // Already off at activation, or native value changed independently. No write.
      access.clear();
      return "released";
    }

    if (original != null) {
      // Never fight the native setting or replay a possibly interrupted activation.
      // Keep restoration available across process death and restart.
      if ("0".equals(access.current()))
        return "1".equals(original) ? "managed-off" : "already-off";
      if ("1".equals(original)) access.disown();
      return "external-change";
    }

    String current = access.current();
    if (!valid(current)) return "unsupported-value";
    if (!access.claim(current)) return "journal-exists";
    if ("0".equals(current)) return "already-off";

    // Recheck after the durable claim: preserve a native change concurrent with activation.
    if (!"1".equals(access.current())) {
      access.disown();
      return "external-change";
    }
    access.write("0");
    if (!"0".equals(access.current()))
      throw new IllegalStateException("Native tap override not confirmed");
    return "managed-off";
  }

  private static boolean valid(String value) {
    return "0".equals(value) || "1".equals(value);
  }
}
