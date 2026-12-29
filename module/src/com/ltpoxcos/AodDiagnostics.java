package com.ltpoxcos;

import android.content.Context;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicBoolean;

/** Temporary, bounded tap evidence using the existing asynchronous Monitoring reports. */
final class AodDiagnostics {
  private static final int MAX_TAPS = 8, MAX_LINE = 280, MAX_REPORT = 4096;
  private static final ArrayDeque<String> TAPS = new ArrayDeque<>();
  private static long tapCount;

  private AodDiagnostics() {}

  static void publishWhenReady(String source) {
    AtomicBoolean submitted = new AtomicBoolean();
    Runnable ready =
        () -> {
          Context context = Config.context();
          if (context == null || !Config.snapshotReady() || !submitted.compareAndSet(false, true))
            return;
          publish(context, source);
        };
    // Package hooks can be installed before Application.attach and the first configuration load.
    Config.listen(ready);
    ready.run();
  }

  static synchronized void record(Context context, String line) {
    if (TAPS.size() == MAX_TAPS) TAPS.removeFirst();
    TAPS.addLast(line.substring(0, Math.min(MAX_LINE, line.length())));
    tapCount++;
    publish(context, "systemui");
  }

  private static synchronized void publish(Context context, String source) {
    String status = "aodDiagnostics=2," + AodPolicy.hookStatus();
    if ("systemui".equals(source)) status = appendTapTrace(status);
    DiagnosticsReporter.publish(context, source, status);
  }

  static synchronized String appendTapTrace(String status) {
    StringBuilder trace = new StringBuilder("\ntapTraceCount=").append(tapCount);
    for (String line : TAPS) trace.append('\n').append(line);
    // Keep reports below the provider's limit, reserving space for the latest evidence.
    int available = MAX_REPORT - trace.length();
    return status.substring(0, Math.min(status.length(), available)) + trace;
  }
}
