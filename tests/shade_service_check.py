"""Exercise notification-shade configuration and service lifecycle with Android stand-ins."""
import ast
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
root = Path(sys.argv[1]).resolve()
src = root / "src"
classes = root / "classes"
tree = ast.parse((repo / "tests" / "provider_check.py").read_text(encoding="utf-8"))
provider_files = ast.literal_eval(
    next(
        node.value
        for node in tree.body
        if isinstance(node, ast.Assign)
        and any(getattr(target, "id", "") == "files" for target in node.targets)
    )
)
files = {
    name: provider_files[name]
    for name in (
        "android/net/Uri.java",
        "android/os/Bundle.java",
        "android/database/ContentObserver.java",
        "android/util/Log.java",
    )
}
files.update(
    {
        "android/os/Looper.java": """
            package android.os;
            public class Looper { public static Looper getMainLooper() { return new Looper(); } }
        """,
        "android/os/Handler.java": """
            package android.os;
            public class Handler { public Handler(Looper looper) {} }
        """,
        "android/content/Intent.java": "package android.content; public class Intent {}",
        "android/content/ContentResolver.java": """
            package android.content;
            import android.database.ContentObserver;
            import android.net.Uri;
            import android.os.Bundle;
            public class ContentResolver {
                public int rate = 90, reads, reports, registrations, unregistrations;
                public boolean open, failRead, failWrite;
                public ContentObserver observer;
                public Bundle call(Uri uri, String method, String arg, Bundle data) {
                    if ("read".equals(method)) {
                        reads++;
                        if (failRead) return null;
                        Bundle result = new Bundle();
                        result.putInt("shade_rate", rate);
                        return result;
                    }
                    if ("shade_state".equals(method)) {
                        if (failWrite) return null;
                        reports++;
                        open = data.getBoolean("open");
                        return new Bundle();
                    }
                    throw new IllegalArgumentException(method);
                }
                public void registerContentObserver(Uri uri, boolean descendants, ContentObserver o) {
                    if (descendants) throw new AssertionError("shade events must not reload config");
                    observer = o;
                    registrations++;
                }
                public void unregisterContentObserver(ContentObserver o) {
                    if (o != observer) throw new AssertionError("wrong observer");
                    unregistrations++;
                }
            }
        """,
        "android/content/Context.java": """
            package android.content;
            public class Context {
                public final ContentResolver resolver = new ContentResolver();
                public ContentResolver getContentResolver() { return resolver; }
                public Resources getResources() { return new Resources(); }
                public static class Resources {
                    public Metrics getDisplayMetrics() { return new Metrics(); }
                }
                public static class Metrics { public int heightPixels = 1000; }
            }
        """,
        "android/graphics/Rect.java": """
            package android.graphics;
            public class Rect { public int height; public int height() { return height; } }
        """,
        "android/view/accessibility/AccessibilityEvent.java": """
            package android.view.accessibility;
            public class AccessibilityEvent {}
        """,
        "android/view/accessibility/AccessibilityWindowInfo.java": """
            package android.view.accessibility;
            import android.graphics.Rect;
            public class AccessibilityWindowInfo {
                public static final int TYPE_SYSTEM = 3;
                public int getType() { return TYPE_SYSTEM; }
                public CharSequence getTitle() { return "Notification shade"; }
                public void getBoundsInScreen(Rect bounds) { bounds.height = 800; }
            }
        """,
        "android/accessibilityservice/AccessibilityService.java": """
            package android.accessibilityservice;
            import android.content.Context;
            import android.content.Intent;
            import android.view.accessibility.*;
            import java.util.*;
            public abstract class AccessibilityService extends Context {
                public final List<AccessibilityWindowInfo> windows = new ArrayList<>();
                public void onServiceConnected() {}
                public abstract void onAccessibilityEvent(AccessibilityEvent event);
                public abstract void onInterrupt();
                public List<AccessibilityWindowInfo> getWindows() { return windows; }
                public boolean onUnbind(Intent intent) { return false; }
                public void onDestroy() {}
            }
        """,
        "com/ltpoxcos/Config.java": """
            package com.ltpoxcos;
            final class Config {
                static final android.net.Uri URI = android.net.Uri.parse("content://config");
            }
        """,
    }
)

for name, text in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
subprocess.run(
    [
        "javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
        *(str(path) for path in src.rglob("*.java")),
        str(repo / "module" / "src" / "com" / "ltpoxcos" / "policies/display/DisplayRatePolicy.java"),
        str(repo / "module" / "src" / "com" / "ltpoxcos" / "NotificationShadeService.java"),
        str(repo / "tests" / "NotificationShadeServiceTest.java"),
    ],
    check=True,
)
subprocess.run(
    ["java", "-cp", str(classes), "com.ltpoxcos.NotificationShadeServiceTest"], check=True
)
