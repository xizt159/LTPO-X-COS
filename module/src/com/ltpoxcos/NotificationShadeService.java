package com.ltpoxcos;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityWindowInfo;

/** Optional shade detector. Reads window metadata only, never notification contents. */
public final class NotificationShadeService extends AccessibilityService {
  private boolean lastOpen;
  private boolean hasReported;

  @Override
  public void onServiceConnected() {
    hasReported = false;
    update();
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    update();
  }

  private void update() {
    boolean open = false;
    try {
      Bundle config = getContentResolver().call(Config.URI, "read", null, null);
      if (config == null || config.getInt("shade_rate", 0) == 0) {
        report(false);
        return;
      }
      int height = getResources().getDisplayMetrics().heightPixels;
      Rect bounds = new Rect();
      for (AccessibilityWindowInfo window : getWindows()) {
        if (window.getType() != AccessibilityWindowInfo.TYPE_SYSTEM
            || (!window.isFocused() && !window.isActive())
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
      getContentResolver().call(Config.URI, "shade_state", null, state);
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
    report(false);
    return super.onUnbind(intent);
  }

  @Override
  public void onDestroy() {
    report(false);
    super.onDestroy();
  }
}
