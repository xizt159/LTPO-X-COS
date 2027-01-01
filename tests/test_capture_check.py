"""Host tests for the temporary, read-only on-device tester capture."""
from pathlib import Path
import subprocess
import sys
import base64
import hashlib
import shutil
import tempfile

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
    if (args.length == 1 && args[0].equals("commands")) {
      for (String command : new String[]{TestCapture.PANEL_HINT, TestCapture.PANEL_FILES})
        System.out.println(java.util.Base64.getEncoder().encodeToString(command.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      return;
    }
    CountDownLatch waiting = new CountDownLatch(1), go = new CountDownLatch(1), done = new CountDownLatch(1);
    List<String> commands = new ArrayList<>();
    TestCapture capture = new TestCapture((cmd,limit,seconds) -> {
      commands.add(cmd);
      check(limit > 0 && limit <= 1024*1024 && seconds > 0 && seconds <= 25, "bounded command");
      return new TestCapture.Result(cmd.equals("id -u") ? "0\n" : cmd.equals(TestCapture.VRR) ? "  OPlusRefreshRateService:\nfixture output" : cmd.equals(TestCapture.PANEL_HINT) ? "cmdline=AA601\nbootconfig=none\n" : "fixture output", true);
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
    check(commands.size() == 9 && commands.get(1).equals(TestCapture.DISPLAY)
        && commands.get(2).equals(TestCapture.VRR) && commands.get(3).equals(TestCapture.SF_VSYNC) && commands.get(4).equals(TestCapture.LOGS)
        && commands.get(7).equals(TestCapture.PANEL_HINT) && commands.get(8).equals(TestCapture.PANEL_FILES), "scene snapshots and logs before static panel evidence");
    String report = capture.state().report;
    check(report.contains("saved settings fixture") && report.contains("Capture started:")
        && report.contains("Capture completed:") && report.contains("[Native display dump]"), "export evidence");
    check(report.contains("[Native VRR service dump]") && report.contains("OPlusRefreshRateService:") && report.contains("[Recent filtered animation logs]") && report.contains("[Launcher/SystemUI and framework paths]")
        && !report.contains("overwrite"), "inventory and no overlap");
    check(report.contains("[SurfaceFlinger scheduler snapshot (not physical panel residency)]") && report.contains("[Panel family hints (filtered boot metadata)]")
        && report.contains("[OEM ADFR2 component fingerprints (identity only)]")
        && capture.state().evidence.contains("Panel family hint (boot metadata, not hardware qualification): AA601"), "new export sections and summary");
    check(TestCapture.panelHint("cmdline=none\nbootconfig=AD296",true).equals("AD296"), "bootconfig only");
    check(TestCapture.panelHint("cmdline=AC180\nbootconfig=absent",true).equals("AC180"), "optional bootconfig missing");
    check(TestCapture.panelHint("cmdline=AA601\nbootconfig=AA601",true).equals("AA601"), "matching hints");
    check(TestCapture.panelHint("cmdline=AA601\nbootconfig=AD296",true).equals("Unknown"), "conflicting hints");
    check(TestCapture.panelHint("cmdline=ambiguous\nbootconfig=AA601",true).equals("Unknown"), "ambiguous source");
    check(TestCapture.panelHint("cmdline=none\nbootconfig=none",true).equals("Unknown"), "no known family");
    check(TestCapture.panelHint("cmdline=AA601\nbootconfig=unavailable",true).equals("Unknown"), "unreadable source");
    check(TestCapture.panelHint("cmdline=AA601\nbootconfig=none",false).equals("Unknown"), "incomplete source");
    check(TestCapture.panelHint("cmdline=AA601\ncmdline=AA601\nbootconfig=none",true).equals("Unknown"), "duplicate source");
    check(TestCapture.panelHint("cmdline=AA601\nbootconfig=none\nextra",true).equals("Unknown"), "unexpected output");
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
    check(capture.state().evidence != null && report.contains("[Native display evidence]")
        && capture.state().evidence.contains("Physical panel idle / residency: Unverified"), "capture exposes evidence without claiming panel rate");
    check(missing.state().evidence.contains("VRR dump incomplete.")
        && missing.state().evidence.contains("Touch-idle global / HW / SW / ADFR: Unknown"), "missing service stays unknown");
    CountDownLatch missingSfDone = new CountDownLatch(1);
    TestCapture missingSf = new TestCapture((cmd,limit,seconds) ->
        new TestCapture.Result(cmd.equals("id -u") ? "0" : cmd.equals(TestCapture.VRR)
            ? "  OPlusRefreshRateService:" : cmd.equals(TestCapture.SF_VSYNC)
            ? "Can't find service: SurfaceFlinger" : "fixture output", true), () -> {});
    missingSf.start("settings", () -> {if (!missingSf.state().busy()) missingSfDone.countDown();});
    waitFor(missingSfDone);
    check(missingSf.state().stage == TestCapture.Stage.PARTIAL
        && missingSf.state().report.contains("SurfaceFlinger scheduler snapshot unavailable")
        && missingSf.state().report.contains("[OEM ADFR2 component fingerprints (identity only)]"),
        "missing scheduler is partial and later evidence preserved");
    String display = "  DisplayDeviceInfo{\"Built-in Screen\": uniqueId=\"local:123456\", modeId 5, renderFrameRate 60.000004, hasArrSupport false, supportedModes [{id=1, parentModeId=-1, fps=120.0, vsync=120.0}, {id=5, parentModeId=-1, fps=165.0, vsync=165.0}], colorMode 0, type INTERNAL, state ON, FLAG_ALLOWED_TO_BE_DEFAULT_DISPLAY, FLAG_SECURE}";
    String vrr = "  OPlusRefreshRateService:\n  OPlusExternalRefreshRateManager:\n    TouchIdle switch: true hw: false sw: true adfr: false\n      IsDarkMode:true\n      TouchIdleHwBacklightEnough: false\n      TouchIdleSpecialTimeOut: 4000\n      TouchIdleBean: TouchIdleBean{mEnable=true, mHwEnable=false, mSwEnable=true, mAdfrEnable=false, mTimeOut=4000, mContentGapMs=500, mNitLimit=30, mPwmNitLimit=30, mLowestRate=60, mSpecialFps=-1, mBlackList=[private.app], mTimeOut=9999}\n  OtherService:\n      TouchIdleHwBacklightEnough: true";
    String summary = NativeDisplayEvidence.summarize(display,true,vrr,true);
    check(summary.contains("Display mode ID: 5") && summary.contains("nominal rate: 165 Hz") && summary.contains("render rate: 60 Hz"), "separate mode and render");
    check(NativeDisplayEvidence.summarize(display.replace("Built-in Screen","Integrierter Bildschirm"),true,vrr,true).contains("nominal rate: 165 Hz"), "localized internal screen");
    check(NativeDisplayEvidence.summarize(display.replace("local:123456","virtual:123456"),true,vrr,true).contains("mode ID: Unknown"), "non-local display ignored");
    check(NativeDisplayEvidence.summarize(display.replace("FLAG_ALLOWED_TO_BE_DEFAULT_DISPLAY","FLAG_OTHER"),true,vrr,true).contains("mode ID: Unknown"), "non-default internal display ignored");
    check(summary.contains("global / HW / SW / ADFR: true / false / true / false")
        && summary.contains("Dark mode: true") && summary.contains("Backlight sufficient: false") && summary.contains("timeout (ms): 4000"), "confirmed native fields");
    check(summary.contains("Native bean timeout / content gap (ms): 4000 / 500")
        && summary.contains("Native bean enable / HW / SW / ADFR: true / false / true / false")
        && !summary.contains("private.app") && !summary.contains("9999"), "bean scalar prefix only");
    check(summary.contains("Histogram enabled: Unknown") && !summary.contains("local:123456"), "unknown and no identifiers");
    check(NativeDisplayEvidence.summarize(display,false,vrr,false).contains("nominal rate: Unknown"), "incomplete display not interpreted");
    check(NativeDisplayEvidence.summarize(display+"\n"+display.replace("renderFrameRate 60.000004","renderFrameRate 165.0"),true,vrr,true).contains("mode ID: Unknown"), "conflicting display records fail closed");
    check(NativeDisplayEvidence.summarize(display.replace("type INTERNAL","type EXTERNAL"),true,"TouchIdle switch: true hw: true sw: true adfr: true",true).contains("mode ID: Unknown"), "other display ignored");
    check(NativeDisplayEvidence.summarize(display,true,vrr.replace("IsDarkMode:true","IsDarkMode:true\n      IsDarkMode:false"),true).contains("Dark mode: Unknown"), "conflicting flags fail closed");
    check(TestCapture.VRR.equals("dumpsys -t 10 oplus_vrr_service"), "no vendor debug arguments");
    check(TestCapture.SF_VSYNC.equals("dumpsys -t 5 SurfaceFlinger --vsync"), "scoped scheduler dump only");
    System.out.println("PASS "+checks+" read-only delayed capture state, command bounds, duplicate and partial-result assertions");
  }
}
''', encoding="utf-8")
sources = [repo/"module/src/com/ltpoxcos/diagnostics/TestCapture.java",
           repo/"module/src/com/ltpoxcos/diagnostics/NativeDisplayEvidence.java",
           repo/"module/src/com/ltpoxcos/diagnostics/DiagnosticRate.java",
           repo/"module/src/com/ltpoxcos/diagnostics/DiagnosticExportFormat.java",
           repo/"module/src/com/ltpoxcos/texts/MonitoringTexts.java", harness]
subprocess.run(["javac","--release","11","-encoding","UTF-8","-d",str(out),*map(str,sources)],check=True)
subprocess.run(["java","-cp",str(out),"com.ltpoxcos.CaptureHarness"],check=True)

# Exercise exact production shell strings with disposable file fixtures (no device reads).
if all(shutil.which(x) for x in ("sh", "awk", "timeout", "stat", "sha256sum")) and sys.platform != "win32":
    encoded = subprocess.check_output(["java", "-cp", str(out), "com.ltpoxcos.CaptureHarness", "commands"], text=True).splitlines()
    panel_cmd, files_cmd = [base64.b64decode(x).decode() for x in encoded]
    with tempfile.TemporaryDirectory(prefix="ltpo-panel-") as directory:
        root = Path(directory)
        proc = root / "proc"
        proc.mkdir()
        cmdline = proc / "cmdline"
        bootconfig = proc / "bootconfig"
        def hint():
            return subprocess.check_output(["sh", "-c", panel_cmd.replace("/proc/$kind", str(proc) + "/$kind")], text=True, timeout=8)
        cmdline.write_text("panel=qcom,mdss_dsi_panel_AA601_P boot.secret=private-value")
        assert hint() == "cmdline=AA601\nbootconfig=absent\n"
        bootconfig.write_text('androidboot.panel = "AD296"\nserial=private-secret\n')
        assert hint() == "cmdline=AA601\nbootconfig=AD296\n"
        cmdline.write_text("AA601X XAD296 qcom_AC180_test AA601")
        assert hint() == "cmdline=ambiguous\nbootconfig=AD296\n"
        cmdline.write_text("AA601X XAD296 secret=private")
        assert hint() == "cmdline=none\nbootconfig=AD296\n"
        cmdline.write_text("x" * 65537 + " AA601")
        assert hint() == "cmdline=unavailable\nbootconfig=AD296\n"
        paths = (
            "/my_product/vendor/etc/multimedia_display_adfr2minfps_config.xml",
            "/data/system/multimedia_display_adfr2minfps_config.xml",
            "/my_product/etc/oplus_vrr_config.json",
            "/data/system/oplus_vrr_config.json",
            "/odm/lib64/libdisplayadfr2minfps_qcom.so",
            "/system/bin/surfaceflinger",
            "/vendor/lib/modules/msm_drm.ko",
        )
        for path in paths:
            files_cmd = files_cmd.replace(path, str(root) + path)
        sample = root / paths[0][1:]
        sample.parent.mkdir(parents=True)
        sample.write_bytes(b"fixture firmware data; do not export contents")
        large = root / paths[-1][1:]
        large.parent.mkdir(parents=True)
        with large.open("wb") as stream:
            stream.truncate(67108865)
        result = subprocess.check_output(["sh", "-c", files_cmd], text=True, timeout=25)
        assert f"{sample} bytes={sample.stat().st_size} sha256={hashlib.sha256(sample.read_bytes()).hexdigest()}" in result
        assert f"{large} size-out-of-range" in result
        assert f"{root}{paths[1]} unavailable" in result
        assert "do not export contents" not in result
        assert len(result.splitlines()) == len(paths)
    print("PASS 10 panel metadata/fingerprint shell fixture assertions")
else:
    print("SKIP shell fixture tests: POSIX utilities unavailable")
