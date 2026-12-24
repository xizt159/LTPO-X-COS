package com.ltpoxcos;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.database.ContentObserver;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityWindowInfo;

/** Optional shade detector. Reads window metadata only, never notification contents. */
public final class NotificationShadeService extends AccessibilityService {
  private boolean lastOpen;
  private boolean hasReported;
  private boolean shadeRateLoaded;
  private boolean shadeEnabled;
  private boolean observerRegistered;
  private final ContentObserver configObserver =
      new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
          if (loadShadeRate()) update();
        }
      };

  @Override
  public void onServiceConnected() {
    hasReported = false;
    if (!observerRegistered) {
      getContentResolver().registerContentObserver(Config.URI, false, configObserver);
      observerRegistered = true;
    }
    if (loadShadeRate()) update();
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    update();
  }

  private boolean loadShadeRate() {
    try {
      Bundle config = getContentResolver().call(Config.URI, "read", null, null);
      if (config == null) throw new IllegalStateException("Configuration unavailable");
      shadeEnabled = config.getInt("shade_rate", 0) != 0;
      shadeRateLoaded = true;
      return true;
    } catch (RuntimeException error) {
      shadeRateLoaded = false;
      Log.w("LTPO-X-COS", "Cannot read notification-shade configuration", error);
      return false;
    }
  }

  private void update() {
    if (!shadeRateLoaded && !loadShadeRate()) return;
    if (!shadeEnabled) {
      report(false);
      return;
    }
    boolean open = false;
    try {
      int height = getResources().getDisplayMetrics().heightPixels;
      Rect bounds = new Rect();
      for (AccessibilityWindowInfo window : getWindows()) {
        if (window.getType() != AccessibilityWindowInfo.TYPE_SYSTEM
            || !DisplayRatePolicy.isShadeTitle(
                window.getTitle() == null ? "" : window.getTitle().toString())) continue;
        window.getBoundsInScreen(bounds);
        if (bounds.height() > height / 2) {
          open = true;
          break;
        }
      }
      report(open);
    } catch (RuntimeException error) {
      Log.w("LTPO-X-COS", "Cannot inspect notification-shade window metadata", error);
      report(false);
    }
  }

  private void report(boolean open) {
    if (hasReported && lastOpen == open) return;
    Bundle state = new Bundle();
    state.putBoolean("open", open);
    try {
      if (getContentResolver().call(Config.URI, "shade_state", null, state) == null)
        throw new IllegalStateException("Shade state update unavailable");
      lastOpen = open;
      hasReported = true;
    } catch (RuntimeException error) {
      Log.w("LTPO-X-COS", "Cannot update notification-shade state", error);
    }
  }

  @Override
  public void onInterrupt() {
    report(false);
  }

  @Override
  public boolean onUnbind(Intent intent) {
    unregisterObserver();
    report(false);
    return super.onUnbind(intent);
  }

  @Override
  public void onDestroy() {
    unregisterObserver();
    report(false);
    super.onDestroy();
  }

  private void unregisterObserver() {
    if (observerRegistered) {
      getContentResolver().unregisterContentObserver(configObserver);
      observerRegistered = false;
    }
  }
}
