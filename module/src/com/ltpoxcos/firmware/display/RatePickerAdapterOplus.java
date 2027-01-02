package com.ltpoxcos;

import static com.ltpoxcos.NativeFields.fieldContinuing;

import com.ltpoxcos.xp.XposedHelpers;
import java.util.Map;

/** Existing native OPlus rate-ID discovery and window-picker evidence reads.
 * Shared policy remains responsible for target selection and eligibility.
 */
final class RatePickerAdapterOplus {
  private RatePickerAdapterOplus() {}
  private static volatile int highRateId = -1;
  private static volatile Map<Integer, Integer> rateIds = java.util.Collections.emptyMap();
  private static volatile String rateMapStatus = "not-checked";

  static int rateId(int rate) {
    Map<Integer, Integer> ids = rateIds;
    Integer standard = ids.get(60);
    return RateProfile.rateId(rate, ids, standard == null ? highRateId : standard);
  }

  static boolean mappedRate(int rate) { return rateIds.containsKey(rate); }

  static Map<Integer, Integer> rateIds() { return rateIds; }

  static String status() { return rateMapStatus; }

  static boolean discover(ClassLoader cl) {
    rateMapStatus = "checking";
    try {
      Class<?> utils = XposedHelpers.findClass("com.android.server.wm.OplusRefreshRateUtils", cl);
      java.util.Map<Integer, Integer> map = new java.util.HashMap<>();
      for (int id = 1; id <= 16; id++)
        try {
          Object n = XposedHelpers.callStaticMethod(utils, "getRefreshRateById", id);
          if (n instanceof Number) {
            float hz = ((Number) n).floatValue();
            for (int rate : new int[] {60, 90, 120, 144, 165, 185})
              if (Math.abs(hz - rate) < 0.1f && !map.containsKey(rate)) map.put(rate, id);
          }
        } catch (Throwable ignored) {
        }
      rateIds = java.util.Collections.unmodifiableMap(map);
      int[] ids = {1, 2, 3};
      float[] rates = {90f, 60f, 120f};
      for (int i = 0; i < ids.length; i++) {
        Object value = XposedHelpers.callStaticMethod(utils, "getRefreshRateById", ids[i]);
        if (!(value instanceof Number)
            || Math.abs(((Number) value).floatValue() - rates[i]) >= 0.1f) {
          rateMapStatus = "unexpected-rate-id-" + ids[i] + ":" + value;
          return false;
        }
      }
      highRateId =
          RateProfile.highRateId(
              id -> {
                Object value = XposedHelpers.callStaticMethod(utils, "getRefreshRateById", id);
                return value instanceof Number ? ((Number) value).floatValue() : Float.NaN;
              });
      if (highRateId < 0) {
        rateMapStatus = "high-rate-id-not-found";
        return false;
      }
      rateMapStatus = "ready:highRateId=" + highRateId + ",ids=" + rateIds;
      return true;
    } catch (Throwable ignored) {
      rateMapStatus = "adapter-error:" + ignored.getClass().getSimpleName();
      return false;
    }
  }

  static String candidatePackage(Object picker) {
    if (picker == null) {
      return "";
    }
    try {
      Object value = XposedHelpers.callMethod(picker, "candidateWinPkgName");
      return value == null ? "" : String.valueOf(value);
    } catch (Throwable t) {
      return "";
    }
  }

  static int candidateWindowRequestRate(Object picker) {
    if (picker == null) {
      return -1;
    }
    try {
      Object value = XposedHelpers.callMethod(picker, "candidateWinReqRateId");
      return value instanceof Number ? ((Number) value).intValue() : -1;
    } catch (Throwable t) {
      return -1;
    }
  }

  static int explicitUserOverrideRate(Object policy, String pkg, int mode) {
    if (policy == null || pkg == null || pkg.isEmpty()) {
      return -1;
    }
    try {
      Object configs = fieldContinuing(policy, "mConfigs");
      if (configs == null) {
        return -1;
      }
      Object data = XposedHelpers.callMethod(configs, "getPreferredRefreshRateData", pkg, null);
      if (data == null) {
        return 0;
      }
      Object value =
          XposedHelpers.callMethod(
              data, "getOverridePreferredRefreshRateId", Integer.valueOf(mode == 0 ? 0 : 3));
      return value instanceof Number ? ((Number) value).intValue() : -1;
    } catch (Throwable t) {
      // Fail safe: preserve the stock candidate when its source is unknown.
      return 3;
    }
  }

}
