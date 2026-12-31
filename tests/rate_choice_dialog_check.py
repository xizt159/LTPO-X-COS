"""Host regression test of the actual rate-choice dialog, using small Android/UI stand-ins."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src = output / "src"
classes = output / "classes"
files = {
    "android/os/Bundle.java": """
        package android.os;
        import java.util.HashMap;
        public final class Bundle {
            private final HashMap<String, Object> values = new HashMap<>();
            public void putInt(String k, int v) { values.put(k, v); }
            public int getInt(String k) { return (int) values.get(k); }
            public void putString(String k, String v) { values.put(k, v); }
            public String getString(String k) { return (String) values.get(k); }
        }
    """,
    "android/content/DialogInterface.java": """
        package android.content;
        public interface DialogInterface {
            interface OnClickListener { void onClick(DialogInterface dialog, int which); }
            void dismiss();
        }
    """,
    "android/app/AlertDialog.java": """
        package android.app;
        import android.content.DialogInterface;
        public final class AlertDialog implements DialogInterface {
            public static AlertDialog last;
            public String title, negative;
            public String[] choices;
            public int selected;
            public boolean dismissed;
            private OnClickListener listener;
            public void dismiss() { dismissed = true; }
            public void choose(int index) { listener.onClick(this, index); }
            public static class Builder {
                private final AlertDialog dialog = new AlertDialog();
                public Builder(Object context) {}
                public Builder setTitle(String title) { dialog.title = title; return this; }
                public Builder setSingleChoiceItems(String[] choices, int selected, OnClickListener l) {
                    dialog.choices = choices;
                    dialog.selected = selected;
                    dialog.listener = l;
                    return this;
                }
                public Builder setNegativeButton(String label, OnClickListener l) {
                    dialog.negative = label;
                    if (l != null) throw new AssertionError("Cancel should not write");
                    return this;
                }
                public AlertDialog show() { last = dialog; return dialog; }
            }
        }
    """,
    "com/ltpoxcos/MainActivity.java": """
        package com.ltpoxcos;
        import android.os.Bundle;
        final class MainActivity {
            Bundle written;
            int writes, renders;
            void write(Bundle b) { written = b; writes++; }
            void renderPreservingScroll() {
                if (!android.app.AlertDialog.last.dismissed) throw new AssertionError("Not dismissed");
                renders++;
            }
        }
    """,
    "com/ltpoxcos/RateChoiceDialogTest.java": """
        package com.ltpoxcos;
        import android.app.AlertDialog;
        import java.util.Arrays;
        public final class RateChoiceDialogTest {
            private static int checks;
            private static void check(boolean ok) {
                checks++;
                if (!ok) throw new AssertionError("Rate dialog check " + checks);
            }
            private static void expect(String title, int selected, String... options) {
                AlertDialog dialog = AlertDialog.last;
                check(title.equals(dialog.title));
                check(dialog.selected == selected);
                check(Arrays.equals(options, dialog.choices));
                check("Cancel".equals(dialog.negative));
            }
            private static void choose(MainActivity ui, int index, String key, int rate) {
                int writes = ui.writes, renders = ui.renders;
                AlertDialog.last.choose(index);
                check(ui.writes == writes + 1 && ui.renders == renders + 1);
                check(ui.written.getInt(key) == rate);
                check("custom".equals(ui.written.getString("preset")));
                check(AlertDialog.last.dismissed);
            }
            public static void main(String[] args) {
                MainActivity ui = new MainActivity();
                int[] standard = RateChoiceDialog.standardRates();
                check(Arrays.equals(standard, new int[] {60, 90, 120, 144, 165}));
                standard[0] = 15;
                check(RateChoiceDialog.standardRates()[0] == 60);
                int[] extended = {60, 90, 120, 144, 165, 185};

                RateChoiceDialog.showDefault(ui, 185, extended);
                expect("Default maximum refresh rate", 5, "60 Hz", "90 Hz", "120 Hz", "144 Hz", "165 Hz", "185 Hz");
                check(ui.writes == 0 && ui.renders == 0);
                choose(ui, 5, "rate", 185);
                RateChoiceDialog.showDefault(ui, 100, extended);
                check(AlertDialog.last.selected == 0);
                RateChoiceDialog.showDefault(ui, 165, RateChoiceDialog.standardRates());
                expect("Default maximum refresh rate", 4, "60 Hz", "90 Hz", "120 Hz", "144 Hz", "165 Hz");

                for (String key : new String[] {"lock_rate", "launcher_rate", "camera_rate", "shade_rate"}) {
                    RateChoiceDialog.showAutomatic(ui, key, key, 185, extended);
                    expect(key, 6, "Automatic", "60 Hz", "90 Hz", "120 Hz", "144 Hz", "165 Hz", "185 Hz");
                    choose(ui, 6, key, 185);
                    RateChoiceDialog.showAutomatic(ui, key, key, 0, extended);
                    check(AlertDialog.last.selected == 0);
                    choose(ui, 0, key, 0);
                    RateChoiceDialog.showAutomatic(ui, key, key, 100, extended);
                    check(AlertDialog.last.selected == 0);
                }

                for (String key : new String[] {"animation_rate", "unlock_rate"}) {
                    RateChoiceDialog.showBoost(ui, key, key, 0);
                    expect(key, 0, "Off", "60 Hz", "90 Hz", "120 Hz", "144 Hz", "165 Hz");
                    choose(ui, 0, key, 0);
                    RateChoiceDialog.showBoost(ui, key, key, 144);
                    check(AlertDialog.last.selected == 4);
                    choose(ui, 4, key, 144);
                    RateChoiceDialog.showBoost(ui, key, key, 185);
                    check(AlertDialog.last.selected == 1); // existing nonzero fallback
                    choose(ui, 1, key, 60);
                }
                System.out.println("PASS " + checks + " rate dialog choices, fallbacks and write/refresh assertions");
            }
        }
    """,
}
for name, contents in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(contents, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
actual = repo / "module/src/com/ltpoxcos/components/RateChoiceDialog.java"
subprocess.run(
    ["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
     *(str(path) for path in src.rglob("*.java")), str(actual), str(actual.with_name("ChoiceDialog.java")), str(actual.parent.parent / "texts/DisplayTexts.java"), str(actual.parent.parent / "texts/CommonTexts.java")],
    check=True,
)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.RateChoiceDialogTest"], check=True)
