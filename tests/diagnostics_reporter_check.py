"""Exercise diagnostic write coalescing with a fake content provider."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
root = Path(sys.argv[1]).resolve()
src = root / "src"
classes = root / "classes"

files = {
    "android/os/Bundle.java": """
        package android.os;
        public class Bundle {
            public String status;
            public void putString(String key, String value) { status = value; }
        }
    """,
    "android/util/Log.java": """
        package android.util;
        public class Log {
            public static int i(String tag, String message) { return 0; }
        }
    """,
    "android/content/Context.java": """
        package android.content;
        public class Context {
            public final ContentResolver resolver = new ContentResolver();
            public ContentResolver getContentResolver() { return resolver; }
        }
    """,
    "android/content/ContentResolver.java": """
        package android.content;
        import android.os.Bundle;
        import java.util.*;
        import java.util.concurrent.CountDownLatch;
        public class ContentResolver {
            public final Map<String, String> reports = Collections.synchronizedMap(new HashMap<>());
            public final Map<String, Long> writeTimes = Collections.synchronizedMap(new HashMap<>());
            public final CountDownLatch written = new CountDownLatch(2);
            public volatile CountDownLatch nextWrite;
            public volatile CountDownLatch failedAttempt;
            public int calls;
            public int failuresRemaining;
            public boolean throwFailure;
            public synchronized Bundle call(Object uri, String method, String source, Bundle data) {
                calls++;
                if (failuresRemaining > 0) {
                    failuresRemaining--;
                    if (failedAttempt != null) failedAttempt.countDown();
                    if (throwFailure) throw new IllegalStateException("unavailable");
                    return null;
                }
                reports.put(source, data.status);
                writeTimes.put(source, System.nanoTime());
                written.countDown();
                if (nextWrite != null) nextWrite.countDown();
                return new Bundle();
            }
        }
    """,
    "com/ltpoxcos/Config.java": """
        package com.ltpoxcos;
        final class Config { static final Object URI = new Object(); }
    """,
    "com/ltpoxcos/DiagnosticsReporterTest.java": """
        package com.ltpoxcos;
        import android.content.Context;
        import java.util.concurrent.CountDownLatch;
        import java.util.concurrent.TimeUnit;
        public final class DiagnosticsReporterTest {
            public static void main(String[] args) throws Exception {
                Context context = new Context();
                for (int i = 0; i < 100; i++)
                    DiagnosticsReporter.publish(context, "system_server", "status-" + i);
                DiagnosticsReporter.publish(context, "systemui", "systemui-status");
                if (!context.resolver.written.await(5, TimeUnit.SECONDS))
                    throw new AssertionError("diagnostics were not written");
                if (context.resolver.calls != 2
                        || !"status-99".equals(context.resolver.reports.get("system_server"))
                        || !"systemui-status".equals(context.resolver.reports.get("systemui")))
                    throw new AssertionError("diagnostic writes were not coalesced");
                long firstWrite = context.resolver.writeTimes.get("system_server");
                context.resolver.nextWrite = new CountDownLatch(1);
                DiagnosticsReporter.publish(context, "system_server", "later-status");
                if (context.resolver.nextWrite.await(1200, TimeUnit.MILLISECONDS))
                    throw new AssertionError("diagnostic interval was not enforced");
                for (int i = 0; i < 100; i++)
                    DiagnosticsReporter.publish(context, "system_server", "latest-" + i);
                if (!context.resolver.nextWrite.await(12, TimeUnit.SECONDS)
                        || context.resolver.calls != 3
                        || !"latest-99".equals(context.resolver.reports.get("system_server"))
                        || context.resolver.writeTimes.get("system_server") - firstWrite
                            < TimeUnit.SECONDS.toNanos(10))
                    throw new AssertionError("throttled report did not publish latest status");

                context.resolver.failuresRemaining = 1;
                context.resolver.throwFailure = true;
                context.resolver.failedAttempt = new CountDownLatch(1);
                CountDownLatch recovered = new CountDownLatch(1);
                DiagnosticsReporter.publish(context, "recovery", "failed-status");
                if (!context.resolver.failedAttempt.await(5, TimeUnit.SECONDS))
                    throw new AssertionError("first write did not fail");
                DiagnosticsReporter.publish(context, "recovery", "recovered-status",
                    success -> { if (success) recovered.countDown(); });
                if (!recovered.await(5, TimeUnit.SECONDS)
                        || context.resolver.calls != 5
                        || !"recovered-status".equals(context.resolver.reports.get("recovery")))
                    throw new AssertionError("retry did not publish the newest status");

                context.resolver.failuresRemaining = 20;
                context.resolver.throwFailure = false;
                CountDownLatch exhausted = new CountDownLatch(1);
                DiagnosticsReporter.publish(context, "exhaustion", "unavailable",
                    success -> { if (!success) exhausted.countDown(); });
                if (!exhausted.await(20, TimeUnit.SECONDS) || context.resolver.calls != 10)
                    throw new AssertionError("failed writes did not stop after five attempts");
                Thread.sleep(1200);
                if (context.resolver.calls != 10)
                    throw new AssertionError("diagnostic retries continued after exhaustion");
                System.out.println("PASS diagnostic throttling, coalescing, recovery and bounded retries");
            }
        }
    """,
}

for name, content in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")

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
        str(repo / "module/src/com/ltpoxcos/diagnostics/DiagnosticsReporter.java"),
    ],
    check=True,
)
subprocess.run(
    ["java", "-cp", str(classes), "com.ltpoxcos.DiagnosticsReporterTest"],
    check=True,
)
