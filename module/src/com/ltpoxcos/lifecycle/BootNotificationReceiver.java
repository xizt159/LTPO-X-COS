package com.ltpoxcos;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Completes an early ready report after Android has finished booting. */
public final class BootNotificationReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context context, Intent intent) {
    if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))
      BootNotification.onBootCompleted(context);
  }
}
