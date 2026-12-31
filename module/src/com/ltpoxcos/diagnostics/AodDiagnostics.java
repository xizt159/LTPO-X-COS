package com.ltpoxcos;

import android.content.Context;
import java.util.concurrent.atomic.AtomicBoolean;

/** Publish adapter bindings once the package has a usable configuration context. */
final class AodDiagnostics {
  private AodDiagnostics() {}

  static void publishWhenReady(String source) {
    AtomicBoolean submitted = new AtomicBoolean();
    Runnable ready =
        () -> {
          if (submitted.get()) return;
          Context context = Config.context();
          if (context == null || !Config.snapshotReady() || !submitted.compareAndSet(false, true))
            return;
          DiagnosticsReporter.publish(context, source, "aodDiagnostics=4," + AodPolicy.hookStatus());
        };
    // Package hooks can be installed before Application.attach and the first configuration load.
    Config.listen(ready);
    ready.run();
  }
}
