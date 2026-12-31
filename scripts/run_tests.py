"""Host JVM regression tests: python scripts/run_tests.py [output-directory]."""
import shutil
import subprocess
import sys
from pathlib import Path


def main():
    root = Path(__file__).resolve().parent.parent
    output = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else root / "test-out"
    output.mkdir(parents=True, exist_ok=True)

    sources = [
        root / "module/src/com/ltpoxcos/config/RateProfile.java",
        root / "module/src/com/ltpoxcos/policies/interaction/LockCameraPolicy.java",
        root / "module/src/com/ltpoxcos/policies/display/DisplayRatePolicy.java",
        root / "module/src/com/ltpoxcos/policies/interaction/WakeGate.java",
        root / "module/src/com/ltpoxcos/policies/display/AdaptiveState.java",
        root / "module/src/com/ltpoxcos/policies/interaction/ImeLatch.java",
        root / "module/src/com/ltpoxcos/lifecycle/ReapplyCooldown.java",
        root / "module/src/com/ltpoxcos/ui/RefreshRateOverlay.java",
        root / "module/src/com/ltpoxcos/ui/OverlaySwitchState.java",
        root / "module/src/com/ltpoxcos/ui/SliderSteps.java",
        root / "module/src/com/ltpoxcos/lifecycle/ScopeRestart.java",
        root / "module/src/com/ltpoxcos/diagnostics/DiagnosticRate.java",
        root / "tests/PolicyTest.java",
        root / "module/src/com/ltpoxcos/diagnostics/DiagnosticExportFormat.java",
        root / "tests/DiagnosticExportFormatTest.java",
        root / "tests/RefreshRateOverlayTest.java",
        root / "tests/SliderStepsTest.java",
        root / "tests/ScopeRestartTest.java",
        root / "tests/DiagnosticsRateTest.java",
        root / "module/src/com/ltpoxcos/diagnostics/MonitoringSummary.java",
        root / "module/src/com/ltpoxcos/texts/MonitoringTexts.java",
        root / "module/src/com/ltpoxcos/texts/CommonTexts.java",
        root / "tests/MonitoringSummaryTest.java",
    ]
    subprocess.run(
        [
            "javac",
            "--release",
            "11",
            "-encoding",
            "UTF-8",
            "-d",
            str(output),
            *(str(source) for source in sources),
        ],
        check=True,
    )
    subprocess.run(
        ["java", "-cp", str(output), "com.ltpoxcos.PolicyTest"],
        check=True,
    )
    subprocess.run(
        ["java", "-cp", str(output), "com.ltpoxcos.RefreshRateOverlayTest"],
        check=True,
    )
    subprocess.run(
        ["java", "-cp", str(output), "com.ltpoxcos.SliderStepsTest"],
        check=True,
    )
    subprocess.run(
        ["java", "-cp", str(output), "com.ltpoxcos.DiagnosticsRateTest"],
        check=True,
    )
    subprocess.run(["java", "-cp", str(output), "com.ltpoxcos.DiagnosticExportFormatTest"], check=True)
    subprocess.run(["java", "-cp", str(output), "com.ltpoxcos.MonitoringSummaryTest"], check=True)
    shell = shutil.which("sh")
    if not shell and sys.platform == "win32" and shutil.which("git"):
        git_exec_path = Path(subprocess.check_output(
            ["git", "--exec-path"], text=True).strip())
        git_bash = git_exec_path.parent.parent.parent / "bin" / "bash.exe"
        if git_bash.is_file():
            shell = str(git_bash)
    if shell:
        subprocess.run(
            ["java", "-cp", str(output), "com.ltpoxcos.ScopeRestartTest", shell],
            check=True,
        )
    else:
        print("SKIP scope restart command test: POSIX shell unavailable", flush=True)
    subprocess.run(
        [sys.executable, str(root / "tests" / "ui_colors_check.py"), str(output / "ui-colors")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "dock_touch_check.py"), str(output / "dock-touch")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "rate_choice_dialog_check.py"), str(output / "rate-dialog")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "panel_sections_check.py"), str(output / "panel-sections")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "feature_toggle_check.py"), str(output / "feature-toggle")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "aod_tap_setting_check.py"), str(output / "aod-tap-setting")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "test_capture_check.py"), str(output / "test-capture")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "monitoring_panel_check.py"), str(output / "monitoring-panel")],
        check=True,
    )

    subprocess.run(
        [sys.executable, str(root / "tests" / "profile_panel_check.py"), str(output / "profile-panel")],
        check=True,
    )

    subprocess.run(
        [sys.executable, str(root / "tests" / "boot_notification_check.py"), str(output / "boot-notification")],
        check=True,
    )


if __name__ == "__main__":
    main()
