package com.ltpoxcos;

public class BatteryDisplayPolicyTest {
    public static void main(String[] args) throws Exception {
        java.lang.reflect.Field core = AnimationPolicy.class.getDeclaredField("promotedCore");
        core.setAccessible(true);
        core.set(null, new Object());
        Config.flags.put("battery_saver_cap", true);
        yes(BatteryDisplayPolicy.limit(165) == 165);
        AdaptivePolicy.updateBatterySaverMode(true);
        yes(BatteryDisplayPolicy.capEnabled());
        yes(BatteryDisplayPolicy.limit(165) == 60);
        yes(BatteryDisplayPolicy.limit(120) == 60);
        yes(BatteryDisplayPolicy.limit(60) == 60);
        yes(restoreRequested());
        setRestoreRequested(false);
        AdaptivePolicy.updateBatterySaverMode(true);
        yes(!restoreRequested());
        AdaptivePolicy.updateBatterySaverMode(false);
        Config.flags.put("battery_saver_cap", false);
        yes(BatteryDisplayPolicy.limit(165) == 165);
        yes(!BatteryDisplayPolicy.capEnabled());
        yes(restoreRequested());
        System.out.println("PASS 10 Battery Saver ceiling and transition assertions");
    }

    private static boolean restoreRequested() throws Exception {
        java.lang.reflect.Field field = AnimationPolicy.class.getDeclaredField("restoreRequested");
        field.setAccessible(true);
        return field.getBoolean(null);
    }

    private static void setRestoreRequested(boolean value) throws Exception {
        java.lang.reflect.Field field = AnimationPolicy.class.getDeclaredField("restoreRequested");
        field.setAccessible(true);
        field.setBoolean(null, value);
    }

    private static void yes(boolean condition) {
        if (!condition) throw new AssertionError("refresh-cap assertion failed");
    }
}
