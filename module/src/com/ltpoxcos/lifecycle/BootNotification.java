package com.ltpoxcos;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** App-owned, opt-in notification after a fresh ready system-server report. */
final class BootNotification {
  static final String OPEN_MONITORING = "com.ltpoxcos.OPEN_MONITORING";
  private static final String CHANNEL = "boot_status";
  private static final int ID = 1101;
  private static final String ENABLED = "enabled";
  private static final String HANDLED_BOOT = "handled_boot";
  private static volatile boolean readySeen;
  private static final AtomicBoolean scheduled = new AtomicBoolean();
  private static final Pattern LOADED = Pattern.compile(
      ";configStatus=loads:[1-9][0-9]*,failures:[0-9]+,fault:none,");

  private BootNotification() {}

  private static SharedPreferences prefs(Context context) {
    return context.createDeviceProtectedStorageContext().getSharedPreferences("boot_notification", 0);
  }

  static boolean enabled(Context context) {
    return prefs(context).getBoolean(ENABLED, false);
  }

  /** App-wide permission and any existing startup channel must both allow delivery. */
  static boolean notificationsAllowed(Context context) {
    try {
      NotificationManager manager = context.getSystemService(NotificationManager.class);
      if (manager == null || !manager.areNotificationsEnabled()) return false;
      NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
      return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    } catch (RuntimeException unavailable) {
      return false;
    }
  }

  /** Reconcile only in the foreground. Do not observe settings or poll in the background. */
  static boolean reconcileEnabled(Context context) {
    if (!enabled(context)) return false;
    if (notificationsAllowed(context)) return true;
    setEnabled(context, false); // Also disables the optional boot receiver.
    return false;
  }

  private static int bootCount(Context context) {
    return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
  }

  /** A newly enabled preference takes effect on the next boot, not during the current session. */
  static boolean setEnabled(Context context, boolean enabled) {
    try {
      SharedPreferences p = prefs(context);
      if (p.getBoolean(ENABLED, false) == enabled) return true;
      SharedPreferences.Editor edit = p.edit().putBoolean(ENABLED, enabled);
      if (enabled) {
        if (!notificationsAllowed(context)) return false;
        int count = bootCount(context);
        if (count < 0) return false;
        edit.putInt(HANDLED_BOOT, count);
      }
      // Disabled by default: do not start our app for boot broadcasts unless opted in.
      PackageManager packages = context.getPackageManager();
      ComponentName receiver = new ComponentName(context, BootNotificationReceiver.class);
      packages.setComponentEnabledSetting(receiver,
          enabled ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
          PackageManager.DONT_KILL_APP);
      if (!edit.commit()) {
        packages.setComponentEnabledSetting(receiver,
            enabled ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED : PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP);
        return false;
      }
      if (!enabled) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(ID);
      }
      return true;
    } catch (RuntimeException unavailable) {
      return false;
    }
  }

  static boolean readyReport(String status) {
    return status != null && status.contains(",ready=true,") && LOADED.matcher(status).find();
  }

  /** Called only after an authenticated, freshly persisted system_server report.
   * Never sends a notification or calls system services on the provider Binder thread.
   */
  static void onSystemReport(Context context, String status) {
    try {
      if (scheduled.get() || !enabled(context) || !readyReport(status)) return;
      readySeen = true;
      if (!scheduled.compareAndSet(false, true)) return;
      Context app = context.getApplicationContext();
      if (!new Handler(Looper.getMainLooper()).post(() -> notifyIfEligible(app)))
        scheduled.set(false);
    } catch (RuntimeException unavailable) {
      // Optional feature; never affect the diagnostic write or module startup.
    }
  }

  static void onBootCompleted(Context context) {
    // A boot broadcast is not evidence that the module is active. Only fresh in-process
    // readiness may complete an early report; otherwise wait for the next real report.
    if (readySeen) notifyIfEligible(context);
  }

  private static void notifyIfEligible(Context context) {
    try {
      SharedPreferences p = prefs(context);
      if (!p.getBoolean(ENABLED, false)) return;
      int count = bootCount(context);
      if (count < 0 || p.getInt(HANDLED_BOOT, count) == count) return;
      NotificationManager manager = context.getSystemService(NotificationManager.class);
      if (manager == null || !manager.areNotificationsEnabled()) return;
      NotificationChannel channel = new NotificationChannel(CHANNEL,
          MonitoringTexts.BOOT_CHANNEL, NotificationManager.IMPORTANCE_LOW);
      channel.setSound(null, null);
      channel.enableVibration(false);
      channel.setShowBadge(false);
      manager.createNotificationChannel(channel);
      if (manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE)
        return;
      Intent open = new Intent(context, MainActivity.class).setAction(OPEN_MONITORING)
          .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
      PendingIntent action = PendingIntent.getActivity(context, ID, open,
          PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
      int icon = context.getResources().getIdentifier("ic_boot_notification", "drawable", context.getPackageName());
      Notification note = new Notification.Builder(context, CHANNEL)
          .setSmallIcon(icon != 0 ? icon : android.R.drawable.ic_dialog_info)
          .setContentTitle(MonitoringTexts.BOOT_NOTIFICATION_TITLE)
          .setContentText(MonitoringTexts.BOOT_NOTIFICATION_MESSAGE)
          .setContentIntent(action)
          .setAutoCancel(true)
          .setOnlyAlertOnce(true)
          .setShowWhen(false)
          .build();
      // Persist before delivery: a process restart or dismissal must not duplicate it.
      if (p.edit().putInt(HANDLED_BOOT, count).commit()) manager.notify(ID, note);
    } catch (RuntimeException unavailable) {
      // No polling, retry timer, wake lock or changes to native startup.
    }
  }
}
