"""Host JVM regression tests: python scripts/run_tests.py [output-directory]."""
import subprocess
import sys
from pathlib import Path


def main():
    root = Path(__file__).resolve().parent.parent
    output = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else root / "test-out"
    output.mkdir(parents=True, exist_ok=True)

    sources = [
        root / "module/src/com/ltpoxcos/RateProfile.java",
        root / "module/src/com/ltpoxcos/LockCameraPolicy.java",
        root / "module/src/com/ltpoxcos/DisplayRatePolicy.java",
        root / "module/src/com/ltpoxcos/WakeGate.java",
        root / "module/src/com/ltpoxcos/AdaptiveState.java",
        root / "module/src/com/ltpoxcos/ImeLatch.java",
        root / "module/src/com/ltpoxcos/ReapplyCooldown.java",
        root / "module/src/com/ltpoxcos/RefreshRateOverlay.java",
        root / "module/src/com/ltpoxcos/SliderSteps.java",
        root / "tests/PolicyTest.java",
        root / "tests/RefreshRateOverlayTest.java",
        root / "tests/SliderStepsTest.java",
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
        [sys.executable, str(root / "tests" / "ui_colors_check.py"), str(output / "ui-colors")],
        check=True,
    )
    subprocess.run(
        [sys.executable, str(root / "tests" / "dock_capture_check.py"), str(output / "dock-capture")],
        check=True,
    )


if __name__ == "__main__":
    main()
