"""Exercise the reflective OnePlus app-rate adapter against a small fake Binder API."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
root = Path(sys.argv[1]).resolve()
src = root / "src"
classes = root / "classes"

files = {
    "android/os/SystemClock.java": """
        package android.os;
        public final class SystemClock {
            public static long now;
            public static long elapsedRealtime() { return now; }
        }
    """,
    "android/os/IBinder.java": "package android.os; public interface IBinder {}",
    "android/os/ServiceManager.java": """
        package android.os;
        public final class ServiceManager {
            public static IBinder binder;
            public static String requestedName;
            public static IBinder getService(String name) {
                requestedName = name;
                return binder;
            }
        }
    """,
    "com/oplus/screenmode/IOplusScreenMode.java": """
        package com.oplus.screenmode;
        public interface IOplusScreenMode {
            boolean requestGameRefreshRate(String packageName, int rateId);
            final class Stub {
                public static IOplusScreenMode asInterface(android.os.IBinder binder) {
                    return (IOplusScreenMode) binder;
                }
            }
        }
    """,
    "com/ltpoxcos/VendorAppRatePolicyTest.java": """
        package com.ltpoxcos;
        import android.os.IBinder;
        import android.os.ServiceManager;
        import android.os.SystemClock;
        import com.oplus.screenmode.IOplusScreenMode;
        import java.util.ArrayList;
        import java.util.List;

        public final class VendorAppRatePolicyTest {
            private static int checks;
            private static void yes(boolean value) {
                checks++;
                if (!value) throw new AssertionError("vendor app rate " + checks);
            }
            private static final class FakeService implements IOplusScreenMode, IBinder {
                final List<String> calls = new ArrayList<>();
                boolean accept = true;
                boolean throwsError;
                public boolean requestGameRefreshRate(String packageName, int rateId) {
                    calls.add(packageName + "=" + rateId);
                    if (throwsError) throw new IllegalStateException("binder failed");
                    return accept;
                }
            }
            public static void main(String[] args) {
                FakeService fake = new FakeService();
                ServiceManager.binder = fake;
                VendorAppRatePolicy.install(VendorAppRatePolicyTest.class.getClassLoader());

                VendorAppRatePolicy.update("com.test.alpha", 7);
                yes(fake.calls.size() == 1 && fake.calls.get(0).equals("com.test.alpha=7"));
                yes(VendorAppRatePolicy.diagnosticStatus().equals("active (rate ID 7)"));
                yes(!VendorAppRatePolicy.diagnosticStatus().contains("com.test.alpha"));
                yes(ServiceManager.requestedName.equals("oplusscreenmode"));
                VendorAppRatePolicy.update("com.test.alpha", 7);
                yes(fake.calls.size() == 1);

                VendorAppRatePolicy.update("com.test.beta", 4);
                yes(fake.calls.size() == 3);
                yes(fake.calls.get(1).equals("com.test.alpha=0"));
                yes(fake.calls.get(2).equals("com.test.beta=4"));
                VendorAppRatePolicy.update("", 0);
                yes(fake.calls.get(3).equals("com.test.beta=0"));
                yes(VendorAppRatePolicy.status().equals("inactive"));
                int inactiveCalls = fake.calls.size();
                for (String invalid : new String[] {null, "", "single", "com..test", "com.12bad", "com.test-bad"}) {
                    yes(!AppProfiles.packageName(invalid));
                    VendorAppRatePolicy.update(invalid, 7);
                    VendorAppRatePolicy.update(invalid, 0);
                }
                yes(AppProfiles.packageName("com._test2") && AppProfiles.packageName("a.b.c"));
                VendorAppRatePolicy.update("com.test.valid", 0);
                yes(fake.calls.size() == inactiveCalls && VendorAppRatePolicy.status().equals("inactive"));

                fake.accept = false;
                VendorAppRatePolicy.update("com.test.refused", 7);
                yes(VendorAppRatePolicy.status().contains("request-failed-refused"));
                int requestAttempts = fake.calls.size();
                VendorAppRatePolicy.update("com.test.refused", 7);
                yes(fake.calls.size() == requestAttempts);
                SystemClock.now += 1000;
                fake.accept = true;
                VendorAppRatePolicy.update("com.test.refused", 7);
                yes(VendorAppRatePolicy.status().equals("active:com.test.refused@7"));
                VendorAppRatePolicy.update("com.test.recovered", 7);
                yes(VendorAppRatePolicy.status().equals("active:com.test.recovered@7"));

                fake.accept = false;
                VendorAppRatePolicy.update("", 0);
                yes(VendorAppRatePolicy.status().contains("release-failed-refused"));
                yes(VendorAppRatePolicy.diagnosticStatus().contains("active (rate ID 7)"));
                int releaseAttempts = fake.calls.size();
                VendorAppRatePolicy.update("", 0);
                yes(fake.calls.size() == releaseAttempts);
                yes(VendorAppRatePolicy.retryDelayMs() == 1000);
                SystemClock.now += 1000;
                fake.accept = true;
                VendorAppRatePolicy.update("", 0);
                yes(VendorAppRatePolicy.status().equals("inactive"));
                yes(fake.calls.get(fake.calls.size() - 1).equals("com.test.recovered=0"));

                VendorAppRatePolicy.update("com.test.final", 7);
                fake.accept = false;
                VendorAppRatePolicy.update("", 0);
                yes(VendorAppRatePolicy.status().contains("release-failed-refused"));
                int exhaustedStart = fake.calls.size();
                for (int delay : new int[] {1000, 2000, 4000, 8000}) {
                    yes(VendorAppRatePolicy.retryDelayMs() == delay);
                    SystemClock.now += delay;
                    VendorAppRatePolicy.update("", 0);
                }
                yes(fake.calls.size() == exhaustedStart + 4);
                yes(VendorAppRatePolicy.status().contains("release-gave-up-after-5-refused"));
                yes(VendorAppRatePolicy.retryDelayMs() == 0);
                exhaustedStart = fake.calls.size();
                fake.accept = true;
                SystemClock.now += 60000;
                VendorAppRatePolicy.update("", 0);
                yes(fake.calls.size() == exhaustedStart);
                // Direct transport checks, separate from the shared policy's active state.
                AppRateAdapterOplus adapter = new AppRateAdapterOplus();
                yes(!adapter.request("com.test.adapter",7) && adapter.failure().equals("IllegalStateException"));
                adapter.install(VendorAppRatePolicyTest.class.getClassLoader());
                ServiceManager.binder = null;
                yes(!adapter.request("com.test.adapter",7) && adapter.failure().equals("IllegalStateException"));
                FakeService failing = new FakeService();
                failing.throwsError=true;ServiceManager.binder=failing;
                yes(!adapter.request("com.test.adapter",7) && adapter.failure().equals("IllegalStateException"));
                yes(failing.calls.size()==1);
                FakeService replacement=new FakeService();ServiceManager.binder=replacement;
                yes(adapter.request("com.test.adapter",7) && replacement.calls.size()==1);
                ServiceManager.binder=null;
                yes(adapter.request("com.test.adapter",0) && replacement.calls.size()==2);
                replacement.accept=false;
                yes(!adapter.request("com.test.adapter",7) && adapter.failure().equals("refused"));
                System.out.println("PASS " + checks + " vendor rate request / release assertions");
            }
        }
    """,
}

for name, body in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(body, encoding="utf-8")

classes.mkdir(parents=True, exist_ok=True)
subprocess.run(
    [
        "javac",
        "--release",
        "11",
        "-encoding",
        "UTF-8",
        "-d",
        str(classes),
        *(str(path) for path in src.rglob("*.java")),
        str(repo / "module/src/com/ltpoxcos/config/AppProfiles.java"),
        str(repo / "module/src/com/ltpoxcos/policies/display/VendorAppRatePolicy.java"),
        str(repo / "module/src/com/ltpoxcos/firmware/display/AppRateAdapterOplus.java"),
    ],
    check=True,
)
subprocess.run(
    ["java", "-cp", str(classes), "com.ltpoxcos.VendorAppRatePolicyTest"],
    check=True,
)
