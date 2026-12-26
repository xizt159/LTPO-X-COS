package com.ltpoxcos;

import android.content.ContentResolver;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityWindowInfo;

public final class NotificationShadeServiceTest {
  public static void main(String[] args) {
    NotificationShadeService service = new NotificationShadeService();
    ContentResolver resolver = service.getContentResolver();
    service.onServiceConnected();
    if (resolver.reads != 1 || resolver.reports != 1 || resolver.open)
      throw new AssertionError("initial shade configuration");

    service.windows.add(new AccessibilityWindowInfo());
    service.onAccessibilityEvent(new AccessibilityEvent());
    service.onAccessibilityEvent(new AccessibilityEvent());
    if (resolver.reads != 3 || resolver.reports != 2 || !resolver.open)
      throw new AssertionError("shade events should refresh configuration without duplicate reports");

    resolver.rate = 0;
    service.onAccessibilityEvent(new AccessibilityEvent());
    if (resolver.reads != 4 || resolver.reports != 3 || resolver.open)
      throw new AssertionError("shade event should recover a missed configuration update");

    resolver.rate = 90;
    resolver.observer.onChange(false);
    if (resolver.reads != 5 || resolver.reports != 4 || !resolver.open)
      throw new AssertionError("configuration observer should update shade state immediately");

    resolver.failRead = true;
    resolver.observer.onChange(false);
    if (resolver.reports != 4) throw new AssertionError("failed read changed shade state");
    resolver.failRead = false;
    resolver.rate = 0;
    service.onAccessibilityEvent(new AccessibilityEvent());
    if (resolver.reads != 7 || resolver.reports != 5 || resolver.open)
      throw new AssertionError("shade configuration did not recover");

    service.onUnbind(new Intent());
    service.onDestroy();
    if (resolver.registrations != 1 || resolver.unregistrations != 1 || resolver.open)
      throw new AssertionError("shade service did not release its observer and state");

    NotificationShadeService retry = new NotificationShadeService();
    ContentResolver retryResolver = retry.getContentResolver();
    retry.onServiceConnected();
    retry.windows.add(new AccessibilityWindowInfo());
    retryResolver.failWrite = true;
    retry.onAccessibilityEvent(new AccessibilityEvent());
    retryResolver.failWrite = false;
    retry.onAccessibilityEvent(new AccessibilityEvent());
    if (!retryResolver.open || retryResolver.reports != 2)
      throw new AssertionError("failed shade state write was not retried");
    System.out.println("PASS shade event and observer configuration recovery and lifecycle");
  }
}
