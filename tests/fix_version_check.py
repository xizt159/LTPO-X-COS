"""Verify the fixes adapted from __fix-version."""
from pathlib import Path


repo = Path(__file__).resolve().parents[1]


def read(relative):
    return (repo / relative).read_text(encoding="utf-8")


boost = read("module/src/com/ltpoxcos/UnlockBoost.java")
power = read("module/src/com/ltpoxcos/UnlockPower.java")
adaptive = read("module/src/com/ltpoxcos/AdaptivePolicy.java")
idle = read("module/src/com/ltpoxcos/NativeIdlePolicy.java")
reapply = read("module/src/com/ltpoxcos/idlepatch/IdleReapplyEntry.java")
manifest = read("module/AndroidManifest.xml")
entries = read("module/assets/META-INF/xposed/java_init.list")

assert "ANIMATION_MS = 1750" in boost
assert "postDelayed(timeout, ANIMATION_MS)" in boost
assert "elapsedRealtime() + ANIMATION_MS" in boost

assert "Math.min(1750L," in power

assert "UNLOCK.install(cl, worker, AdaptivePolicy::recompute)" in adaptive
assert "UNLOCK.update(" in adaptive
assert "if (unlockRate > 0) requestedRate = unlockRate;" in adaptive

assert 'write(b, "mTimeOut", 400L)' in idle
assert 'write(b, "mContentGapMs", 200)' in idle
assert 'Long.valueOf(2500)' in idle
assert 'Integer.valueOf(800)' in idle

assert '"notifyDisableOtiMode"' in reapply
assert "params[0] != boolean.class" in reapply
assert 'Boolean.FALSE.equals(args.get(0))' in reapply
assert '"mStateLock"' in reapply
assert '"handleTouchIdleConfig"' in reapply
assert "compareAndSet(false, true)" in reapply

assert "com.ltpoxcos.LibEntry" in entries
assert "com.ltpoxcos.idlepatch.IdleReapplyEntry" in entries

assert 'android:name="com.ltpoxcos.MainActivity"' in manifest
assert 'android:name="com.ltpoxcos.NotificationShadeService"' in manifest
assert 'android:name="com.ltpoxcos.ConfigProvider"' in manifest

print("PASS fix-version 1750 ms unlock, 400 ms native idle, OTI reapply and metadata assertions")
