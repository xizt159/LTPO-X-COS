package com.ltpoxcos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public final class ScopeRestartTest {
  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }

  private static void run(String shell, String pidof, String kill, int expected, String output)
      throws IOException, InterruptedException {
    String script =
        "pidof() { printf 'lookup:%s\\n' \"$1\" >&2; "
            + pidof
            + "; }; kill() { "
            + kill
            + "; }; "
            + ScopeRestart.COMMAND;
    Process process = new ProcessBuilder(shell, "-c", script).start();
    check(process.waitFor(10, TimeUnit.SECONDS), "mock restart command timed out");
    String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
    check(process.exitValue() == expected, "unexpected exit status: " + stderr);
    check(stdout.equals(output), "unexpected restart targets: " + stdout);
    check(!stderr.contains("lookup:system_server") && !stderr.contains("lookup:com.android.launcher"),
        "system_server and launcher must not be targeted");
  }

  public static void main(String[] args) throws Exception {
    String pidof =
        "case \"$1\" in com.oplus.aod) echo 101 ;;"
            + " com.android.systemui) echo '102 103' ;;"
            + " com.android.settings) echo 104 ;; *) return 1 ;; esac";
    run(args[0], pidof, "printf '%s %s\\n' \"$1\" \"$2\"", 0,
        "-TERM 101\n-TERM 102\n-TERM 103\n-TERM 104\n");
    run(args[0], "return 1", "printf 'unexpected\\n'", 0, "");
    run(args[0], "echo invalid", "printf 'unexpected\\n'", 1, "");
    run(args[0], pidof, "return 1", 1, "");
    System.out.println("PASS scope restart targeting, absent processes and errors");
  }
}
