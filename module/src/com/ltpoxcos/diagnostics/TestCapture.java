package com.ltpoxcos;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Temporary, explicitly invoked, read-only tester capture. No service or background scheduling. */
final class TestCapture {
  enum Stage { EMPTY, ROOT, WAITING, COLLECTING, READY, PARTIAL, FAILED }
  static final class State {
    final Stage stage;
    final String report;
    final String evidence;
    State(Stage stage, String report) { this(stage, report, null); }
    State(Stage stage, String report, String evidence) {
      this.stage = stage; this.report = report; this.evidence = evidence;
    }
    boolean busy() { return stage == Stage.ROOT || stage == Stage.WAITING || stage == Stage.COLLECTING; }
    boolean available() { return report != null && !busy(); }
  }

  interface Runner { Result run(String command, int limit, int seconds); }
  interface Delay { void pause() throws InterruptedException; }
  static final class Result {
    final String output;
    final boolean complete;
    Result(String output, boolean complete) { this.output = output; this.complete = complete; }
  }

  // Bounded commands only, no user-controlled shell input.
  static final String DISPLAY = "dumpsys -t 10 display";
  static final String VRR = "dumpsys -t 10 oplus_vrr_service";
  static final String SF_VSYNC = "dumpsys -t 5 SurfaceFlinger --vsync";
  static final String LOGS = "logcat -d -t 6000 -v threadtime LTPO-X-COS:V LSPosed-Bridge:I "
      + "OplusRefreshRateCore:V OplusRefreshRatePolicyImpl:V DynamicFrameRateManagerImpl:V "
      + "OPlusExternalRefreshRateManager:V OPlusSurfaceFlingerController:V DisplayModeDirector:V AnimFrameRateHelper:V '*:S'";
  static final String CONTEXT = "echo SDK; getprop ro.build.version.sdk; "
      + "echo Incremental; getprop ro.build.version.incremental; "
      + "echo ROM; getprop ro.build.version.oplusrom; "
      + "echo Peak; settings get system peak_refresh_rate; echo Min; settings get system min_refresh_rate; "
      + "echo ScreenRate; settings get system screen_refresh_rate; echo BatterySaver; settings get global low_power; "
      + "echo Thermal; dumpsys -t 5 thermalservice";
  static final String INVENTORY = "echo Home; cmd package resolve-activity --brief -a android.intent.action.MAIN "
      + "-c android.intent.category.HOME; echo Launcher; pm path com.android.launcher; "
      + "echo SystemUI; pm path com.android.systemui; echo Classpaths; printenv BOOTCLASSPATH SYSTEMSERVERCLASSPATH; "
      + "for d in /system/framework /system_ext/framework /product/framework /vendor/framework /my_product/framework "
      + "/my_company/framework; do if [ -d $d ]; then echo ===$d===; ls $d/*.jar 2>/dev/null; fi; done";

  // Boot metadata hint only: never return command-line/bootconfig contents. Missing,
  // conflicting or unrecognized tokens cannot authorize a panel policy.
  static final String PANEL_HINT =
      "for kind in cmdline bootconfig; do p=/proc/$kind; "
      + "if [ ! -e \"$p\" ]; then echo \"$kind=absent\"; continue; fi; "
      + "v=$(LC_ALL=C timeout 2 awk '"
      + "{bytes+=length($0)+1; if(bytes>65536){bad=1;exit 1} "
      + "n=split($0,t,/[^A-Za-z0-9]+/); for(i=1;i<=n;i++){"
      + "if(t[i]==\"AA601\") a=1; if(t[i]==\"AD296\") d=1; if(t[i]==\"AC180\") c=1}} "
      + "END{if(bad) exit 1; if(a+d+c>1) print \"ambiguous\"; "
      + "else if(a) print \"AA601\"; else if(d) print \"AD296\"; "
      + "else if(c) print \"AC180\"; else print \"none\"}' \"$p\" 2>/dev/null) "
      + "|| v=unavailable; printf '%s=%s\\n' \"$kind\" \"$v\"; done";

  // Exact paths only; no partition/device-tree or register access. Hash static regular files
  // after scene capture, not during rate sampling. Presence/hash is identity, not qualification.
  static final String PANEL_FILES =
      "total=0; for p in /my_product/vendor/etc/multimedia_display_adfr2minfps_config.xml "
      + "/data/system/multimedia_display_adfr2minfps_config.xml "
      + "/my_product/etc/oplus_vrr_config.json /data/system/oplus_vrr_config.json "
      + "/odm/lib64/libdisplayadfr2minfps_qcom.so /system/bin/surfaceflinger "
      + "/vendor/lib/modules/msm_drm.ko; do "
      + "if [ ! -f \"$p\" ] || [ ! -r \"$p\" ] || [ -L \"$p\" ]; then printf '%s unavailable\\n' \"$p\"; continue; fi; "
      + "n=$(stat -Lc '%s' \"$p\" 2>/dev/null) || n=; "
      + "case \"$n\" in ''|*[!0-9]*) printf '%s size-unavailable\\n' \"$p\"; continue;; esac; "
      + "if [ \"$n\" -le 0 ] || [ \"$n\" -gt 33554432 ]; then printf '%s size-out-of-range\\n' \"$p\"; continue; fi; "
      + "if [ $((total+n)) -gt 67108864 ]; then printf '%s total-budget-exceeded\\n' \"$p\"; continue; fi; total=$((total+n)); "
      + "h=$(timeout 3 sha256sum \"$p\" 2>/dev/null) || h=; h=${h%% *}; "
      + "case \"$h\" in ''|*[!0-9a-f]*) h=unavailable;; esac; "
      + "if [ \"${#h}\" != 64 ]; then h=unavailable; fi; "
      + "printf '%s bytes=%s sha256=%s\\n' \"$p\" \"$n\" \"$h\"; done";

  static String panelHint(String output, boolean complete) {
    if (!complete || output == null) return "Unknown";
    String cmd = null, boot = null;
    for (String line : output.trim().split("\\r?\\n")) {
      if (line.startsWith("cmdline=") && cmd == null) cmd = line.substring(8);
      else if (line.startsWith("bootconfig=") && boot == null) boot = line.substring(11);
      else return "Unknown";
    }
    if (!("none".equals(cmd) || family(cmd))
        || !("absent".equals(boot) || "none".equals(boot) || family(boot))) return "Unknown";
    if (family(cmd) && family(boot) && !cmd.equals(boot)) return "Unknown";
    return family(cmd) ? cmd : family(boot) ? boot : "Unknown";
  }

  private static boolean family(String value) {
    return "AA601".equals(value) || "AD296".equals(value) || "AC180".equals(value);
  }

  static final TestCapture INSTANCE = new TestCapture(TestCapture::rootCommand, () -> Thread.sleep(20000));
  private final Runner runner;
  private final Delay delay;
  private volatile State state = new State(Stage.EMPTY, null);
  private volatile Runnable observer;

  TestCapture(Runner runner, Delay delay) { this.runner = runner; this.delay = delay; }
  State state() { return state; }
  void observe(Runnable changed) { observer = changed; }

  synchronized boolean start(String configuration, Runnable changed) {
    if (state.busy()) return false;
    state = new State(Stage.ROOT, null);
    observe(changed);
    try {
      new Thread(() -> collect(configuration), "LTPO-TestCapture").start();
      return true;
    } catch (RuntimeException error) {
      publish(Stage.FAILED, null);
      return false;
    }
  }

  private void publish(Stage stage, String report) {
    publish(stage, report, null);
  }

  private void publish(Stage stage, String report, String evidence) {
    state = new State(stage, report, evidence);
    Runnable changed = observer;
    if (changed != null) {
      try { changed.run(); } catch (RuntimeException ignored) {}
    }
  }

  private void collect(String configuration) {
    try {
      Result root = runner.run("id -u", 4096, 25);
      if (!root.complete || !"0".equals(root.output.trim())) {
        publish(Stage.FAILED, null);
        return;
      }
      long start = System.currentTimeMillis();
      publish(Stage.WAITING, null);
      delay.pause();
      publish(Stage.COLLECTING, null);
      StringBuilder report = new StringBuilder("Test diagnostics (read-only)\nCountdown started: ")
          .append(DiagnosticExportFormat.timestamp(start))
          .append("\nCapture started: ").append(DiagnosticExportFormat.timestamp(System.currentTimeMillis()))
          .append("\nDelay: 20 seconds. Display and VRR dumps are consecutive momentary snapshots; logs may include earlier events.\n\n")
          .append("Configuration/report snapshots at capture request (before leaving LTPO-X):\n")
          .append(configuration == null ? "Unavailable" : configuration).append('\n');
      Result display = appendResult(report, "Native display dump", DISPLAY, 1024 * 1024, 15);
      Result vrr = appendResult(report, "Native VRR service dump", VRR, 1024 * 1024, 15);
      boolean complete = display.complete && vrr.complete;
      complete &= append(report, "SurfaceFlinger scheduler snapshot (not physical panel residency)", SF_VSYNC, 128 * 1024, 8);
      complete &= append(report, "Recent filtered animation logs", LOGS, 256 * 1024, 12);
      complete &= append(report, "Firmware, refresh settings and thermal", CONTEXT, 64 * 1024, 12);
      complete &= append(report, "Launcher/SystemUI and framework paths", INVENTORY, 64 * 1024, 12);
      Result panel = appendResult(report, "Panel family hints (filtered boot metadata)", PANEL_HINT, 4096, 8);
      complete &= panel.complete;
      complete &= append(report, "OEM ADFR2 component fingerprints (identity only)", PANEL_FILES, 8192, 25);
      String evidence = NativeDisplayEvidence.summarize(display.output, display.complete, vrr.output, vrr.complete)
          + "\nPanel family hint (boot metadata, not hardware qualification): " + panelHint(panel.output, panel.complete);
      report.append("\n\n[").append(MonitoringTexts.NATIVE_SNAPSHOT_TITLE).append("]\n").append(evidence);
      report.append("\nCapture completed: ").append(DiagnosticExportFormat.timestamp(System.currentTimeMillis()));
      publish(complete ? Stage.READY : Stage.PARTIAL, report.toString(), evidence);
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      publish(Stage.FAILED, null);
    } catch (RuntimeException error) {
      publish(Stage.FAILED, null);
    }
  }

  private boolean append(StringBuilder report, String heading, String command, int limit, int seconds) {
    return appendResult(report, heading, command, limit, seconds).complete;
  }

  private Result appendResult(StringBuilder report, String heading, String command, int limit, int seconds) {
    report.append("\n\n[").append(heading).append("]\n")
        .append("Started: ").append(DiagnosticExportFormat.timestamp(System.currentTimeMillis())).append('\n');
    Result result = runner.run(command, limit, seconds);
    report.append(result.output);
    boolean complete = result.complete;
    // dumpsys may report a missing service yet exit successfully. Require the native header.
    if (VRR.equals(command) && !result.output.contains("OPlusRefreshRateService:")) {
      report.append("\n[Native VRR service unavailable or expected header missing.]");
      complete = false;
    }
    if (SF_VSYNC.equals(command) && (result.output.trim().isEmpty()
        || result.output.contains("Can't find service: SurfaceFlinger"))) {
      report.append("\n[SurfaceFlinger scheduler snapshot unavailable.]");
      complete = false;
    }
    if (!complete) report.append("\n[Capture incomplete: command failed, timed out or output limit reached.]");
    return new Result(result.output, complete);
  }

  /** Drain concurrently with waitFor; cap retained output, even for an oversized vendor dump. */
  static Result rootCommand(String command, int limit, int seconds) {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    Process proc = null;
    final boolean[] truncated = {false};
    final boolean[] readFailed = {false};
    try {
      proc = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
      final Process child = proc;
      Thread reader = new Thread(() -> {
        try (InputStream input = child.getInputStream()) {
          byte[] chunk = new byte[4096];
          int n;
          while ((n = input.read(chunk)) != -1) {
            int keep = Math.min(n, Math.max(0, limit - buffer.size()));
            if (keep > 0) buffer.write(chunk, 0, keep);
            if (keep != n) { truncated[0] = true; break; }
          }
        } catch (Exception error) { readFailed[0] = true; }
      }, "LTPO-CaptureReader");
      reader.setDaemon(true);
      reader.start();
      boolean exited = proc.waitFor(seconds, TimeUnit.SECONDS);
      if (!exited) proc.destroyForcibly();
      reader.join(1000);
      // A still-running reader has no happens-before guarantee for its status flags.
      boolean complete = exited && proc.exitValue() == 0 && !reader.isAlive()
          && !truncated[0] && !readFailed[0];
      return new Result(new String(buffer.toByteArray(), StandardCharsets.UTF_8), complete);
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      return new Result("Interrupted", false);
    } catch (Exception error) {
      return new Result(error.getClass().getSimpleName(), false);
    } finally {
      if (proc != null && proc.isAlive()) proc.destroyForcibly();
    }
  }
}
