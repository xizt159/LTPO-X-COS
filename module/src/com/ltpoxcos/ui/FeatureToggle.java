package com.ltpoxcos;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.Switch;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Shared app switch: commit immediately, then briefly inhibit repeated user input. */
final class FeatureToggle extends Switch {
  static final long COOLDOWN_MS = 350L;
  private static final long REVEAL_MS = 150L;

  /** Deadlines belong to an activity, not its views, so rebuilding a card cannot bypass them. */
  static final class Cooldowns {
    private final Map<String, Long> deadlines = new HashMap<>();

    void start(String key, long now) { deadlines.put(key, now + COOLDOWN_MS); }

    long remaining(String key, long now) {
      Long deadline = deadlines.get(key);
      if (deadline == null) return 0;
      if (now >= deadline) {
        deadlines.remove(key);
        return 0;
      }
      return deadline - now;
    }
  }

  private final Cooldowns cooldowns;
  private final String key;
  private final Runnable ready = this::updateAvailability;
  private boolean available = true;
  private boolean syncing;

  FeatureToggle(Context context, Cooldowns cooldowns, String key) {
    super(context);
    this.cooldowns = cooldowns;
    this.key = key;
    updateAvailability();
  }

  void setAvailable(boolean value) {
    available = value;
    updateAvailability();
  }

  void showChecked(boolean value) {
    if (isChecked() == value) return;
    syncing = true;
    try {
      setChecked(value);
    } finally {
      syncing = false;
    }
  }

  void onUserChange(Consumer<Boolean> change) {
    setOnCheckedChangeListener((button, checked) -> {
      if (syncing) return;
      if (!isEnabled() || cooldowns.remaining(key, SystemClock.uptimeMillis()) > 0) {
        showChecked(!checked);
        return;
      }
      cooldowns.start(key, SystemClock.uptimeMillis());
      updateAvailability();
      change.accept(checked);
    });
  }

  private void updateAvailability() {
    removeCallbacks(ready);
    long remaining = cooldowns.remaining(key, SystemClock.uptimeMillis());
    boolean enabled = available && remaining == 0;
    if (isEnabled() != enabled) super.setEnabled(enabled);
    if (available && remaining > 0 && isAttachedToWindow()) postDelayed(ready, remaining);
  }

  @Override protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    updateAvailability();
  }

  @Override protected void onDetachedFromWindow() {
    removeCallbacks(ready);
    super.onDetachedFromWindow();
  }

  /** Crossfade the pending indicator into a resolved switch, without shifting the row. */
  void showResolved(boolean resolved, View pending, boolean animateReveal) {
    if (!resolved) {
      animate().cancel();
      pending.animate().cancel();
      setAlpha(1f);
      pending.setAlpha(1f);
      setVisibility(INVISIBLE);
      pending.setVisibility(VISIBLE);
    } else if (getVisibility() != VISIBLE && animateReveal && isAttachedToWindow()) {
      animate().cancel();
      pending.animate().cancel();
      setAlpha(0f);
      setVisibility(VISIBLE);
      animate().alpha(1f).setDuration(REVEAL_MS).start();
      pending.animate().alpha(0f).setDuration(REVEAL_MS)
          .withEndAction(() -> {
            pending.setVisibility(INVISIBLE);
            pending.setAlpha(1f);
          }).start();
    } else if (getVisibility() != VISIBLE || !animateReveal || !isAttachedToWindow()) {
      finishReveal(pending);
      setVisibility(VISIBLE);
      pending.setVisibility(INVISIBLE);
    }
  }

  void finishReveal(View pending) {
    animate().cancel();
    pending.animate().cancel();
    setAlpha(1f);
    pending.setAlpha(1f);
    pending.setVisibility(getVisibility() == VISIBLE ? INVISIBLE : VISIBLE);
  }
}
