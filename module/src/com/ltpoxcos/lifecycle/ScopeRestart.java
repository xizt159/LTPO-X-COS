package com.ltpoxcos;

import java.io.*;
import java.util.concurrent.TimeUnit;

/** Only invoked by the visible UI button. No boot tasks or automatic root prompts. */
final class ScopeRestart {
  static final String COMMAND =
      "command -v pidof >/dev/null 2>&1 || exit 1;"
          + " for name in com.oplus.aod com.android.systemui com.android.settings; do"
          + " for p in $(pidof \"$name\"); do case \"$p\" in"
          + " *[!0-9]*|'') exit 1 ;; *) kill -TERM \"$p\" || exit 1 ;; esac; done; done";

  static boolean root() throws IOException, InterruptedException {
    Process p = new ProcessBuilder("su", "-c", "id -u").redirectErrorStream(true).start();
    if (!p.waitFor(25, TimeUnit.SECONDS)) {
      p.destroy();
      return false;
    }
    try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
      return p.exitValue() == 0 && "0".equals(r.readLine());
    }
  }

  static boolean restart() throws IOException, InterruptedException {
    Process p = new ProcessBuilder("su", "-c", COMMAND).redirectErrorStream(true).start();
    if (!p.waitFor(10, TimeUnit.SECONDS)) {
      p.destroy();
      return false;
    }
    return p.exitValue() == 0;
  }
}
