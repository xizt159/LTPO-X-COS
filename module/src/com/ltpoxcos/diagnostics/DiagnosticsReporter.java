package com.ltpoxcos;

import android.content.Context;
import android.os.Bundle;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class DiagnosticsReporter {
  private static final long COALESCE_MS = 500;
  private static final long MIN_WRITE_INTERVAL_MS = 10000;
  private static final int MAX_ATTEMPTS = 5;
  private static final Map<String, Pending> PENDING = new HashMap<>();
  private static final Map<String, Long> LAST_WRITE = new HashMap<>();
  private static final ScheduledExecutorService WRITER =
      Executors.newSingleThreadScheduledExecutor(
          task -> {
            Thread thread = new Thread(task, "LTPO-X-COSDiagnostics");
            thread.setDaemon(true);
            return thread;
          });

  private DiagnosticsReporter() {}

  private static final class Report {
    final Context context;
    final String status;
    final Consumer<Boolean> completion;

    Report(Context context, String status, Consumer<Boolean> completion) {
      this.context = context;
      this.status = status;
      this.completion = completion;
    }
  }

  private static final class Pending {
    Report report;
    int attempts;

    Pending(Report report) {
      this.report = report;
    }
  }

  static void publish(Context context, String source, String status) {
    publish(context, source, status, null);
  }

  static void publish(
      Context context, String source, String status, Consumer<Boolean> completion) {
    if (context == null) {
      android.util.Log.i(
          "LTPO-X-COS",
          "diagnostics report skipped source=" + source + " context unavailable");
      if (completion != null) completion.accept(false);
      return;
    }
    synchronized (PENDING) {
      Report report = new Report(context, status, completion);
      Pending pending = PENDING.get(source);
      if (pending == null) {
        PENDING.put(source, new Pending(report));
        schedule(source, nextWriteDelay(source));
      } else {
        pending.report = report;
      }
    }
  }

  private static long nextWriteDelay(String source) {
    Long last = LAST_WRITE.get(source);
    if (last == null) return COALESCE_MS;
    long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - last);
    return Math.max(COALESCE_MS, MIN_WRITE_INTERVAL_MS - elapsed);
  }

  private static void schedule(String source, long delay) {
    try {
      WRITER.schedule(() -> writePending(source), delay, TimeUnit.MILLISECONDS);
    } catch (java.util.concurrent.RejectedExecutionException error) {
      Pending pending = PENDING.remove(source);
      android.util.Log.i("LTPO-X-COS", "diagnostics scheduling failed source=" + source);
      if (pending.report.completion != null) pending.report.completion.accept(false);
    }
  }

  private static void writePending(String source) {
    Report report;
    Pending pending;
    synchronized (PENDING) {
      pending = PENDING.get(source);
      report = pending.report;
      pending.attempts++;
    }
    Bundle data = new Bundle();
    data.putString("status", report.status);
    boolean success = false;
    try {
      Bundle result =
          report.context
              .getContentResolver()
              .call(Config.URI, "diagnostics_write", source, data);
      if (result == null)
        android.util.Log.i(
            "LTPO-X-COS", "diagnostics report failed source=" + source + " empty response");
      else success = true;
    } catch (RuntimeException error) {
      android.util.Log.i(
          "LTPO-X-COS",
          "diagnostics report failed source=" + source + " " + error.getClass().getSimpleName());
    }
    Consumer<Boolean> completion = null;
    synchronized (PENDING) {
      if (success) {
        LAST_WRITE.put(source, System.nanoTime());
        completion = report.completion;
        if (pending.report == report) PENDING.remove(source);
        else {
          pending.attempts = 0;
          schedule(source, nextWriteDelay(source));
        }
      } else if (pending.attempts < MAX_ATTEMPTS) {
        schedule(source, 1000L << (pending.attempts - 1));
      } else {
        PENDING.remove(source);
        completion = pending.report.completion;
        android.util.Log.i(
            "LTPO-X-COS", "diagnostics report gave up source=" + source);
      }
    }
    if (completion != null) completion.accept(success);
  }
}
