package com.ltpoxcos;

import android.content.Context;
import java.lang.reflect.Field;

/** Shared AOD policy-facing access to configuration and native state. */
final class AodAccess {
  /** Exact firmware gate shared by the experimental native adapters. */
  static boolean verifiedWorkshopFirmware() {
    return FirmwareCompatibility.workshopAod();
  }

  /** Shared configuration values for full-screen and partial brightness adapters. */
  static int fixedLevel() {
    return Config.number("fixed", 80, 2, 255);
  }

  static int runningMultiplier() {
    return Config.number("multiplier", 100, 25, 300);
  }

  static Context context(Object owner) {
    return AodStateAdapterOplus.context(owner);
  }

  static Object data(Context c) {
    return AodStateAdapterOplus.data(c);
  }

  static boolean panoramic(Context c) {
    return AodStateAdapterOplus.panoramic(c);
  }

  static int showing(Context c) {
    return AodStateAdapterOplus.showing(c);
  }

  static boolean asleep(Context c) {
    return AodStateAdapterOplus.asleep(c);
  }

  static boolean pocketClear(Context c) {
    return AodStateAdapterOplus.pocketClear(c);
  }

  static String partialPowerSaving(Context c) {
    return AodStateAdapterOplus.partialPowerSaving(c);
  }

  static Field field(Object owner, String name, Class<?> type) throws Exception {
    return AodStateAdapterOplus.field(owner, name, type);
  }

  static boolean predicate(Object owner, String name) throws Exception {
    return AodStateAdapterOplus.predicate(owner, name);
  }
}
