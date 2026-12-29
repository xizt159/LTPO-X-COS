"""Host smoke test of actual Display/AOD panel ordering and control routing."""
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
            public int getInt(String k, int def) { return (int) values.getOrDefault(k, def); }
            public void putString(String k, String v) { values.put(k, v); }
            public String getString(String k) { return (String) values.get(k); }
            public void putBoolean(String k, boolean v) { values.put(k, v); }
            public boolean getBoolean(String k) { return (boolean) values.getOrDefault(k, false); }
        }
    """,
    "android/widget/LinearLayout.java": """
        package android.widget;
        import java.util.ArrayList;
        import java.util.List;
        public final class LinearLayout {
            public final String name;
            public final List<Object> children = new ArrayList<>();
            public LinearLayout(String name) { this.name = name; }
            public void addView(Object view) { children.add(view); }
            public void addView(Object view, LayoutParams params) { addView(view); }
            public static class LayoutParams { public LayoutParams(int w, int h) {} }
        }
    """,
    "android/widget/TextView.java": """
        package android.widget;
        public final class TextView {
            public String text;
            public TextView(String text) { this.text = text; }
            public void setText(String value) { text = value; }
            public void setPadding(int l, int t, int r, int b) {}
        }
    """,
    "android/widget/SeekBar.java": """
        package android.widget;
        public final class SeekBar {
            public String title;
            public int max, progress;
            public boolean enabled;
            private OnSeekBarChangeListener listener;
            public SeekBar(Object context) {}
            public void setPadding(int l, int t, int r, int b) {}
            public int getPaddingTop() { return 0; }
            public int getPaddingBottom() { return 0; }
            public void setMax(int v) { max = v; }
            public void setProgress(int v) { progress = v; }
            public int getProgress() { return progress; }
            public void setContentDescription(String title) { this.title = title; }
            public void setEnabled(boolean v) { enabled = v; }
            public void setOnSeekBarChangeListener(OnSeekBarChangeListener l) { listener = l; }
            public void slide(int index) {
                listener.onStartTrackingTouch(this);
                progress = index;
                listener.onProgressChanged(this, index, true);
                listener.onStopTrackingTouch(this);
            }
            public interface OnSeekBarChangeListener {
                void onStartTrackingTouch(SeekBar b);
                void onProgressChanged(SeekBar b, int n, boolean user);
                void onStopTrackingTouch(SeekBar b);
            }
        }
    """,
    "com/ltpoxcos/RateChoiceDialog.java": """
        package com.ltpoxcos;
        final class RateChoiceDialog {
            static void showDefault(MainActivity ui, int current, int[] rates) { ui.last = "default"; }
        }
    """,
    "com/ltpoxcos/MainActivity.java": """
        package com.ltpoxcos;
        import android.os.Bundle;
        import android.widget.*;
        import java.util.*;
        final class MainActivity {
            final Bundle state = new Bundle();
            final int[] hz = {60, 90, 120, 144, 165};
            final int ink = 1, muted = 2;
            final Map<String, LinearLayout> groups = new LinkedHashMap<>();
            final Map<String, List<String>> controls = new LinkedHashMap<>();
            final Map<String, String> masters = new LinkedHashMap<>();
            final Map<String, String> badges = new LinkedHashMap<>();
            final Map<String, Runnable> actions = new LinkedHashMap<>();
            String last, infoOwner;
            Bundle written;
            int writes;
            boolean on(String key) { return state.getBoolean(key); }
            LinearLayout group(String name) {
                if (groups.containsKey(name)) throw new AssertionError("Duplicate group " + name);
                LinearLayout group = new LinearLayout(name);
                groups.put(name, group);
                controls.put(name, new ArrayList<>());
                return group;
            }
            void record(LinearLayout group, String key) {
                controls.get(group.name).add(key);
                infoOwner = key;
            }
            void toggle(LinearLayout g, String key, String title, String summary, String master) {
                toggle(g, key, title, summary, master, null);
            }
            void toggle(LinearLayout g, String key, String title, String summary, String master, String badge) {
                if (masters.containsKey(key)) throw new AssertionError("Duplicate toggle " + key);
                masters.put(key, master);
                if (badge != null) badges.put(key, badge);
                record(g, key);
            }
            void action(LinearLayout g, String title, String summary, boolean selection, Runnable click) {
                action(g, title, summary, selection, null, click);
            }
            void action(LinearLayout g, String title, String summary, boolean selection, String badge, Runnable click) {
                if (badge != null) badges.put(title, badge);
                actions.put(title, click);
                record(g, title);
            }
            void info(LinearLayout g, String message) {
                if (message.startsWith("Switch only after static content") && !"gate144".equals(infoOwner))
                    throw new AssertionError("Experimental note detached");
            }
            void displayRate(LinearLayout g, String key, String title, String summary) { record(g, key); }
            void animationRate(LinearLayout g) { record(g, "animation_rate"); }
            void unlockRate(LinearLayout g) { record(g, "unlock_rate"); }
            void openRefreshRateSettings() { last = "settings"; }
            void openSupportedApps() { last = "apps"; }
            void openNotificationShadeAccessibility() { last = "accessibility"; }
            LinearLayout addSettingCard(LinearLayout g) {
                LinearLayout card = new LinearLayout(g.name);
                g.addView(card);
                return card;
            }
            int dp(float v) { return (int) v; }
            TextView text(String value, int size, int color) { return new TextView(value); }
            void write(Bundle b) { written = b; writes++; }
        }
    """,
    "com/ltpoxcos/PanelSectionsTest.java": """
        package com.ltpoxcos;
        import android.widget.*;
        import java.util.*;
        public final class PanelSectionsTest {
            private static int checks;
            static void check(boolean ok) {
                checks++;
                if (!ok) throw new AssertionError("Panel section check " + checks);
            }
            static void groups(MainActivity ui, String... names) {
                check(new ArrayList<>(ui.groups.keySet()).equals(Arrays.asList(names)));
            }
            static void controls(MainActivity ui, String group, String... keys) {
                check(ui.controls.get(group).equals(Arrays.asList(keys)));
            }
            static void master(MainActivity ui, String master, String... keys) {
                check(ui.masters.size() == keys.length + 1);
                check(ui.masters.containsKey(master) && ui.masters.get(master) == null);
                for (String key : keys) check(master.equals(ui.masters.get(key)));
            }
            public static void main(String[] args) {
                MainActivity off = new MainActivity();
                new DisplayPanel(off).buildView();
                groups(off, "Display Adjustments", "Refresh Rate");
                controls(off, "Display Adjustments", "refresh");
                controls(off, "Refresh Rate", "Open display settings");
                master(off, "refresh");
                off.actions.get("Open display settings").run();
                check("settings".equals(off.last));

                MainActivity display = new MainActivity();
                display.state.putBoolean("refresh", true);
                new DisplayPanel(display).buildView();
                groups(display, "Display Adjustments", "Refresh Rate", "Surface & Animation Rates",
                        "LTPO & Interactions", "Battery Saver");
                controls(display, "Refresh Rate", "Open display settings", "Default maximum: 165 Hz",
                         "app_policies", "Supported apps");
                controls(display, "Surface & Animation Rates", "lock_rate", "unlock_rate",
                        "launcher_rate", "animation_rate", "camera_rate", "shade_rate", "Notification shade fallback");
                controls(display, "LTPO & Interactions", "low_light", "tables", "gate144", "fast_idle",
                        "disable_ltpo", "ime", "video");
                controls(display, "Battery Saver", "battery_saver_cap");
                master(display, "refresh", "app_policies", "low_light", "tables", "gate144", "fast_idle",
                        "disable_ltpo", "ime", "video", "battery_saver_cap");
                check("EXPERIMENTAL".equals(display.badges.get("gate144")));
                check("ACCESSIBILITY".equals(display.badges.get("Notification shade fallback")));
                display.actions.get("Default maximum: 165 Hz").run();
                check("default".equals(display.last));
                display.actions.get("Supported apps").run();
                check("apps".equals(display.last));
                display.actions.get("Notification shade fallback").run();
                check("accessibility".equals(display.last));
                check(display.writes == 0);

                MainActivity disabledAod = new MainActivity();
                disabledAod.state.putBoolean("refresh", true);
                new AodPanel(disabledAod).buildView();
                groups(disabledAod, "Always-On Display");
                master(disabledAod, "aod");

                MainActivity aod = new MainActivity();
                aod.state.putBoolean("aod", true);
                new AodPanel(aod).buildView();
                groups(aod, "Always-On Display", "Appearance", "Behavior", "Brightness");
                controls(aod, "Appearance", "panoramic", "battery_only", "hide_wallpaper");
                controls(aod, "Behavior", "all_day", "dark_visible", "block_tap", "block_lift");
                controls(aod, "Brightness", "fixed_brightness", "initial_dark", "initial_bright", "running_brightness");
                master(aod, "aod", "panoramic", "battery_only", "hide_wallpaper", "all_day", "dark_visible",
                        "block_tap", "block_lift", "fixed_brightness", "initial_dark", "initial_bright", "running_brightness");
                List<SeekBar> sliders = new ArrayList<>();
                for (Object card : aod.groups.get("Brightness").children)
                    for (Object child : ((LinearLayout) card).children)
                        if (child instanceof SeekBar) sliders.add((SeekBar) child);
                check(sliders.size() == 4 && aod.writes == 0);
                String[] names = {"Fixed brightness level", "Dark brightness level",
                        "Light brightness level", "Brightness multiplier"};
                String[] keys = {"fixed", "dark", "bright", "multiplier"};
                for (int i = 0; i < sliders.size(); i++) {
                    SeekBar slider = sliders.get(i);
                    check(slider.enabled && names[i].equals(slider.title) && slider.progress > 0);
                    slider.slide(0);
                    check(aod.written.getInt(keys[i], -1) == (i == 3 ? 25 : 8));
                    check("custom".equals(aod.written.getString("preset")));
                    check(aod.writes == i + 1);
                }
                System.out.println("PASS " + checks + " Display/AOD grouping, master switches, badges, routes and slider checks");
            }
        }
    """,
}
for name, contents in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(contents, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
base = repo / "module/src/com/ltpoxcos"
actual = [base / name for name in ("panels/DisplayPanel.java", "panels/AodPanel.java", "SliderSteps.java")]
subprocess.run(
    ["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
     *(str(path) for path in src.rglob("*.java")), *(str(path) for path in actual)],
    check=True,
)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.PanelSectionsTest"], check=True)
