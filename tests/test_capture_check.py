"""Host tests for the temporary, read-only on-device tester capture."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
out = Path(sys.argv[1]).resolve()
out.mkdir(parents=True, exist_ok=True)
harness = out / "CaptureHarness.java"
harness.write_text(r'''
package com.ltpoxcos;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
public final class CaptureHarness {
  static int checks;
  static void check(boolean value, String what) {
    if (!value) throw new AssertionError(what);
    checks++;
  }
  static void waitFor(CountDownLatch latch) throws Exception {
    if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("timed out");
  }
  public static void main(String[] args) throws Exception {
    CountDownLatch waiting = new CountDownLatch(1), go = new CountDownLatch(1), done = new CountDownLatch(1);
    List<String> commands = new ArrayList<>();
    TestCapture capture = new TestCapture((cmd,limit,seconds) -> {
      commands.add(cmd);
      check(limit > 0 && limit <= 1024*1024 && seconds > 0 && seconds <= 25, "bounded command");
      return new TestCapture.Result(cmd.equals("id -u") ? "0\n" : cmd.equals(TestCapture.VRR) ? "  OPlusRefreshRateService:\nfixture output" : "fixture output", true);
    }, () -> {waiting.countDown(); if (!go.await(5,TimeUnit.SECONDS)) throw new InterruptedException();});
    check(capture.state().stage == TestCapture.Stage.EMPTY && !capture.state().available(), "initial state");
    check(capture.start("saved settings fixture", () -> {if (!capture.state().busy()) done.countDown();}), "start");
    waitFor(waiting);
    check(capture.state().stage == TestCapture.Stage.WAITING, "permission checked then countdown");
    check(commands.size() == 1, "display not dumped before delay");
    check(!capture.start("overwrite", null), "duplicate rejected");
    check(!capture.state().available(), "no export during capture");
    // A rebuilt Activity may register a new observer during the delay.
    CountDownLatch replacement = new CountDownLatch(1);
    capture.observe(() -> {if (!capture.state().busy()) replacement.countDown();});
    go.countDown();
    waitFor(replacement);
    check(done.getCount() == 1, "new observer receives completion instead of old panel");
    check(capture.state().stage == TestCapture.Stage.READY && capture.state().available(), "ready");
    check(commands.size() == 6 && commands.get(1).equals(TestCapture.DISPLAY)
        && commands.get(2).equals(TestCapture.VRR) && commands.get(3).equals(TestCapture.LOGS), "display and VRR first after delay; bounded logs next");
    String report = capture.state().report;
    check(report.contains("saved settings fixture") && report.contains("Capture started:")
        && report.contains("Capture completed:") && report.contains("[Native display dump]"), "export evidence");
    check(report.contains("[Native VRR service dump]") && report.contains("OPlusRefreshRateService:") && report.contains("[Recent filtered animation logs]") && report.contains("[Launcher/SystemUI and framework paths]")
        && !report.contains("overwrite"), "inventory and no overlap");
    CountDownLatch failed = new CountDownLatch(1);
    TestCapture denied = new TestCapture((cmd,limit,seconds) -> new TestCapture.Result("2000",true),
        () -> {throw new AssertionError("denied root must not sleep");});
    denied.start("settings", () -> {if (!denied.state().busy()) failed.countDown();});
    waitFor(failed);
    check(denied.state().stage == TestCapture.Stage.FAILED && !denied.state().available(), "root failure");
    CountDownLatch partial = new CountDownLatch(1);
    TestCapture incomplete = new TestCapture((cmd,limit,seconds) ->
        new TestCapture.Result(cmd.equals("id -u")?"0":"partial output",!cmd.equals(TestCapture.LOGS)), () -> {});
    incomplete.start("settings", () -> {if (!incomplete.state().busy()) partial.countDown();});
    waitFor(partial);
    check(incomplete.state().stage == TestCapture.Stage.PARTIAL && incomplete.state().available()
        && incomplete.state().report.contains("Capture incomplete"), "partial export");
    check(incomplete.state().report.contains("[Launcher/SystemUI and framework paths]"), "subsequent commands retained");
    CountDownLatch missingDone = new CountDownLatch(1);
    TestCapture missing = new TestCapture((cmd,limit,seconds) ->
        new TestCapture.Result(cmd.equals("id -u") ? "0" : cmd.equals(TestCapture.VRR)
            ? "Can't find service: oplus_vrr_service" : "fixture output", true), () -> {});
    missing.start("settings", () -> {if (!missing.state().busy()) missingDone.countDown();});
    waitFor(missingDone);
    check(missing.state().stage == TestCapture.Stage.PARTIAL && missing.state().available()
        && missing.state().report.contains("Native VRR service unavailable"), "missing service with exit zero");
    check(missing.state().report.contains("[Recent filtered animation logs]"), "missing vendor service does not stop capture");
    check(TestCapture.VRR.equals("dumpsys -t 10 oplus_vrr_service"), "no vendor debug arguments");
    System.out.println("PASS "+checks+" read-only delayed capture state, command bounds, duplicate and partial-result assertions");
  }
}
''', encoding="utf-8")
sources = [repo/"module/src/com/ltpoxcos/diagnostics/TestCapture.java",
           repo/"module/src/com/ltpoxcos/diagnostics/DiagnosticExportFormat.java",
           repo/"module/src/com/ltpoxcos/texts/MonitoringTexts.java", harness]
subprocess.run(["javac","--release","11","-encoding","UTF-8","-d",str(out),*map(str,sources)],check=True)
subprocess.run(["java","-cp",str(out),"com.ltpoxcos.CaptureHarness"],check=True)
