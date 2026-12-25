"""Exercise scroll capture and fallback behavior with lightweight Android stubs."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src = output / "src"
classes = output / "classes"

files = {
    "android/content/Context.java": """
        package android.content;
        public class Context {}
    """,
    "android/os/Build.java": """
        package android.os;
        public class Build { public static class VERSION { public static int SDK_INT = 31; } }
    """,
    "android/graphics/Path.java": """
        package android.graphics;
        public class Path {
            public enum Direction { CW }
            public void reset() {}
            public void addRoundRect(float l, float t, float r, float b, float rx, float ry,
                    Direction direction) {}
        }
    """,
    "android/graphics/Canvas.java": """
        package android.graphics;
        import java.util.ArrayList;
        public class Canvas {
            public final boolean hardware;
            public float x, y, nodeX, nodeY;
            public RenderNode node;
            private final ArrayList<float[]> stack = new ArrayList<>();
            public Canvas(boolean hardware) { this.hardware = hardware; }
            public boolean isHardwareAccelerated() { return hardware; }
            public int save() { stack.add(new float[]{x, y}); return stack.size(); }
            public void restoreToCount(int count) {
                float[] pos = stack.get(count - 1);
                x = pos[0]; y = pos[1];
                while (stack.size() >= count) stack.remove(stack.size() - 1);
            }
            public void translate(float dx, float dy) { x += dx; y += dy; }
            public void clipPath(Path path) {}
            public void drawRenderNode(RenderNode value) { node = value; nodeX = x; nodeY = y; }
        }
    """,
    "android/graphics/RenderNode.java": """
        package android.graphics;
        public class RenderNode {
            public Canvas recording;
            private boolean valid;
            public RenderNode(String name) {}
            public void setPosition(int l, int t, int r, int b) {}
            public Canvas beginRecording() { return recording = new Canvas(true); }
            public void endRecording() { valid = true; }
            public boolean hasDisplayList() { return valid; }
            public void discardDisplayList() { valid = false; }
        }
    """,
    "android/widget/ScrollView.java": """
        package android.widget;
        import android.content.Context;
        import android.graphics.Canvas;
        public class ScrollView {
            public int draws;
            public float childX, childY;
            private int x, y;
            public ScrollView(Context context) {}
            public void setScroll(int x, int y) { this.x = x; this.y = y; }
            public int getScrollX() { return x; }
            public int getScrollY() { return y; }
            public int getWidth() { return 200; }
            public int getHeight() { return 400; }
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {}
            protected void onDetachedFromWindow() {}
            protected void dispatchDraw(Canvas canvas) {
                draws++; childX = canvas.x; childY = canvas.y;
            }
        }
    """,
    "com/ltpoxcos/ScreenLayout.java": """
        package com.ltpoxcos;
        import android.content.Context;
        final class ScreenLayout {
            static final int CARD_RADIUS_DP = 12;
            static int horizontalInset(Context context) { return 20; }
            static int dp(Context context, float value) { return (int) value; }
        }
    """,
    "com/ltpoxcos/DockCaptureTest.java": """
        package com.ltpoxcos;
        import android.content.Context;
        import android.graphics.Canvas;
        import android.graphics.RenderNode;
        import android.os.Build;
        public class DockCaptureTest {
            static void check(boolean value, String message) {
                if (!value) throw new AssertionError(message);
            }
            public static void main(String[] args) {
                Context context = new Context();
                RoundedScrollView view = new RoundedScrollView(context, true);
                view.setScroll(5, 23);
                Canvas canvas = new Canvas(true);
                canvas.translate(-5, -23);
                view.dispatchDraw(canvas);
                RenderNode content = view.recordedContent();
                check(view.draws == 1, "content must be drawn once");
                check(content != null && content.hasDisplayList(), "recorded content missing");
                check(canvas.node == content && canvas.nodeX == 0 && canvas.nodeY == 0,
                        "viewport must display the recorded content at its origin");
                check(view.childX == -5 && view.childY == -23, "scroll offset not captured");
                view.setScroll(0, 60);
                Canvas next = new Canvas(true);
                next.translate(0, -60);
                view.dispatchDraw(next);
                check(view.draws == 2 && next.node == content && view.childY == -60,
                        "scroll must update the shared recording");
                Canvas software = new Canvas(false);
                view.dispatchDraw(software);
                check(view.draws == 3 && software.node == null, "software fallback must draw directly");
                view.onDetachedFromWindow();
                check(!content.hasDisplayList(), "detach must release the recording");
                check(new RoundedScrollView(context).recordedContent() == null,
                        "ordinary scroll views must not record");
                Build.VERSION.SDK_INT = 30;
                check(new RoundedScrollView(context, true).recordedContent() == null,
                        "older Android versions must not record");
                System.out.println("PASS shared scroll capture and fallback checks");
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
     str(root / "module/src/com/ltpoxcos/RoundedScrollView.java")],
    check=True,
)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.DockCaptureTest"], check=True)
