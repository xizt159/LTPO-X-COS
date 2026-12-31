"""Verify that the dock consumes touches without blocking its fade."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src = output / "src"
classes = output / "classes"

files = {
    "android/content/Context.java": "package android.content; public class Context {}",
    "android/os/Build.java": (
        "package android.os; public class Build { public static class VERSION {"
        "public static int SDK_INT; } }"
    ),
    "android/view/MotionEvent.java": """
        package android.view;
        public class MotionEvent {
            public static final int ACTION_DOWN=0, ACTION_UP=1, ACTION_MOVE=2;
            private final int action;
            private final float y;
            public MotionEvent(int action, float y) { this.action=action; this.y=y; }
            public int getActionMasked() { return action; }
            public float getY() { return y; }
        }
    """,
    "android/graphics/Shader.java": """
        package android.graphics;
        public class Shader { public enum TileMode { CLAMP } }
    """,
    "android/graphics/LinearGradient.java": """
        package android.graphics;
        public class LinearGradient extends Shader {
            public LinearGradient(float x0, float y0, float x1, float y1, int[] colors,
                    float[] positions, TileMode mode) {}
        }
    """,
    "android/graphics/Paint.java": """
        package android.graphics;
        public class Paint { public void setShader(Shader shader) {} }
    """,
    "android/graphics/Canvas.java": """
        package android.graphics;
        public class Canvas { public void drawPaint(Paint paint) {} }
    """,
    "android/widget/FrameLayout.java": """
        package android.widget;
        import android.content.Context;
        import android.graphics.Canvas;
        import android.view.MotionEvent;
        public class FrameLayout {
            private int paddingTop, paddingBottom;
            private final Context context;
            public FrameLayout(Context context) { this.context=context; }
            public Context getContext() { return context; }
            public void setPadding(int left, int top, int right, int bottom) {
                paddingTop=top; paddingBottom=bottom;
            }
            public int getPaddingTop() { return paddingTop; }
            public int getPaddingBottom() { return paddingBottom; }
            public void setWillNotDraw(boolean value) {}
            protected void onDraw(Canvas canvas) {}
            public boolean onTouchEvent(MotionEvent event) { return false; }
        }
    """,
    "com/ltpoxcos/ScreenLayout.java": """
        package com.ltpoxcos;
        import android.content.Context;
        final class ScreenLayout {
            static final int LAST_CARD_SPACING_DP = 12;
            static int horizontalInset(Context context) { return 20; }
            static int dp(Context context, float value) { return (int)value; }
        }
    """,
    "com/ltpoxcos/UiColors.java": """
        package com.ltpoxcos;
        final class UiColors {
            static int dockBackground(int color) { return color; }
            static int alpha(int color, int alpha) { return color & 0xffffff | alpha << 24; }
        }
    """,
    "com/ltpoxcos/DockTouchTest.java": """
        package com.ltpoxcos;
        import android.content.Context;
        import android.os.Build;
        import android.view.MotionEvent;
        public class DockTouchTest {
            static void check(boolean value, String message) {
                if (!value) throw new AssertionError(message);
            }
            static MotionEvent event(int action, float y) { return new MotionEvent(action, y); }
            public static void main(String[] args) {
                Context context = new Context();
                Build.VERSION.SDK_INT=31;
                DockBackdrop dock = new DockBackdrop(context, 0xff101214);
                int dockTop = dock.getPaddingTop();
                check(dockTop >= 28 && dockTop < 32,
                        "the fade should be only slightly shorter");
                int tabsHeight = 64;
                check(dock.scrollBottomPadding(tabsHeight) + ScreenLayout.LAST_CARD_SPACING_DP
                                >= tabsHeight + dock.getPaddingTop() + dock.getPaddingBottom(),
                        "the final card must end above the fade at maximum scroll");
                check(!dock.onTouchEvent(event(MotionEvent.ACTION_DOWN, dockTop - 1)),
                        "fade above the dock must allow touches through");
                check(dock.onTouchEvent(event(MotionEvent.ACTION_DOWN, dockTop)),
                        "the dock's top edge must block touches");
                check(dock.onTouchEvent(event(MotionEvent.ACTION_DOWN, 100)),
                        "the dock and its bottom padding must block touches");
                check(dock.onTouchEvent(event(MotionEvent.ACTION_MOVE, 0))
                        && dock.onTouchEvent(event(MotionEvent.ACTION_UP, 0)),
                        "a blocked gesture must remain consumed outside the dock");
                Build.VERSION.SDK_INT=30;
                DockBackdrop legacy = new DockBackdrop(context, 0xff101214);
                check(legacy.scrollBottomPadding(tabsHeight) == tabsHeight + 16,
                        "legacy scroll clearance must remain unchanged");
                check(legacy.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0)),
                        "the legacy dock must also block touches");
                System.out.println("PASS dock touch blocking and fade pass-through checks");
            }
        }
    """,
}

for name, text in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
subprocess.run(
    ["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
     *(str(path) for path in src.rglob("*.java")),
     str(root / "module/src/com/ltpoxcos/ui/DockBackdrop.java")],
    check=True,
)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.DockTouchTest"], check=True)
