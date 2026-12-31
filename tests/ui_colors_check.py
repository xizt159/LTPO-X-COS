"""Exercise dynamic and legacy UI palettes with host Android stand-ins."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src = output / "src"
classes = output / "classes"
names = [
    "system_neutral1_900", "system_neutral1_10", "system_neutral1_800",
    "system_neutral1_0", "system_neutral1_50", "system_neutral2_200",
    "system_neutral2_700", "system_neutral2_100", "system_accent1_200",
    "system_accent1_600", "system_accent1_900", "system_accent1_0",
    "system_accent1_800", "system_accent1_100",
]
constants = "".join(f"public static final int {name}={index + 1};" for index, name in enumerate(names))
files = {
    "android/R.java": f"package android; public final class R {{ public static class color {{{constants}}} }}",
    "android/os/Build.java": "package android.os; public class Build { public static class VERSION { public static int SDK_INT; }}",
    "android/graphics/Color.java": """package android.graphics; public class Color {
        public static final int WHITE=0xffffffff;
        public static int alpha(int c){return c>>>24;}
        public static int red(int c){return (c>>>16)&255;}
        public static int green(int c){return (c>>>8)&255;}
        public static int blue(int c){return c&255;}
        public static int rgb(int r,int g,int b){return 0xff000000|(r<<16)|(g<<8)|b;}
    }""",
    "android/content/res/Configuration.java": (
        "package android.content.res; public class Configuration { "
        "public static final int UI_MODE_NIGHT_MASK=0x30, UI_MODE_NIGHT_YES=0x20; public int uiMode; }"
    ),
    "android/content/res/Resources.java": (
        "package android.content.res; public class Resources { public final Configuration config=new Configuration(); "
        "public Configuration getConfiguration(){return config;} }"
    ),
    "android/content/Context.java": (
        "package android.content; public class Context { public final android.content.res.Resources resources="
        "new android.content.res.Resources(); public int calls, offset; "
        "public android.content.res.Resources getResources(){return resources;} "
        "public int getColor(int id){calls++;return id+offset;} }"
    ),
    "com/ltpoxcos/UiColorsTest.java": """
package com.ltpoxcos;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
public class UiColorsTest {
  static void check(boolean value) { if (!value) throw new AssertionError(); }
  public static void main(String[] args) {
    Context context = new Context();
    Build.VERSION.SDK_INT = 30;
    UiColors legacy = UiColors.from(context);
    check(context.calls == 0 && legacy.background == 0xfff3f5f7 && legacy.accent == 0xff56c8d7);
    context.resources.config.uiMode = Configuration.UI_MODE_NIGHT_YES;
    check(UiColors.from(context).background == 0xff101214 && context.calls == 0);
    Build.VERSION.SDK_INT = 31;
    UiColors dark = UiColors.from(context);
    check(dark.accent == android.R.color.system_accent1_200);
    check(dark.onAccent == android.R.color.system_accent1_900);
    check(dark.background == android.R.color.system_neutral1_900);
    check(dark.samePalette(UiColors.from(context)));
    context.resources.config.uiMode = 0;
    UiColors light = UiColors.from(context);
    check(light.accent == android.R.color.system_accent1_600);
    check(light.onAccent == android.R.color.system_accent1_0);
    check(!dark.samePalette(light));
    context.offset = 100;
    check(!light.samePalette(UiColors.from(context)));
    check(UiColors.alpha(0xff123456, 0x66) == 0x66123456);
    check(UiColors.dockBackground(0xfff3f5f7) == 0xffe0e2e4);
    check(UiColors.dockBackground(0xff101214) == 0xff0f1112);
    check(UiColors.dockBackground(0x00000000) == 0xff000000);
    System.out.println("PASS dynamic palette, legacy fallback and palette changes");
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
    ["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
     *(str(path) for path in src.rglob("*.java")),
     str(root / "module" / "src" / "com" / "ltpoxcos" / "ui/UiColors.java")],
    check=True,
)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.UiColorsTest"], check=True)
