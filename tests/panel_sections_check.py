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
            public boolean containsKey(String k) { return values.containsKey(k); }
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
            public void setTextColor(int color) {}
            public void setPadding(int l, int t, int r, int b) {}
        }
    """,
    "android/widget/SeekBar.java": """
        package android.widget;
        public final class SeekBar {
            public String title;
            public int max, progress;
            public boolean enabled;
            public void setContentDescription(CharSequence title) { this.title = title.toString(); }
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
    "com/ltpoxcos/ChoiceDialog.java": """
        package com.ltpoxcos;
        final class ChoiceDialog {
            static java.util.function.IntConsumer listener;
            static int selected;
            static void show(MainActivity ui, String title, String[] choices, int current, java.util.function.IntConsumer callback) {
                if (!(title.equals("Brightness mode") || title.equals("Video refresh rate")) || choices.length != 3) throw new AssertionError("mode choices");
                selected = current; listener = callback;
            }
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
            final Map<String, String> summaries = new LinkedHashMap<>();
            final Map<String, String> titles = new LinkedHashMap<>();
            final Map<String, Runnable> actions = new LinkedHashMap<>();
            String last, infoOwner;
            final Map<String, List<String>> infos = new LinkedHashMap<>();
            int compatibilityInfoCount, tapInfoCount;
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
                summaries.put(key, summary);
                titles.put(key, title);
                if (badge != null) badges.put(key, badge);
                record(g, key);
            }
            void action(LinearLayout g, String title, String summary, boolean selection, Runnable click) {
                action(g, title, summary, selection, null, click);
            }
            void action(LinearLayout g, String title, String summary, boolean selection, String badge, Runnable click) {
                if (badge != null) badges.put(title, badge);
                actions.put(title, click);
                summaries.put(title, summary);
                record(g, title);
            }
            void info(LinearLayout g, String message) {
                infos.computeIfAbsent(infoOwner, key -> new ArrayList<>()).add(message);
                if ("Compatibility".equals(g.name)) {
                    if (!controls.get(g.name).isEmpty())
                        throw new AssertionError("Section-wide Compatibility note must precede controls");
                    compatibilityInfoCount++;
                }
                if (AodTexts.TWO_STAGE_TAP_INFO.equals(message)) {
                    if (!"Behavior".equals(g.name) || !"block_tap".equals(infoOwner))
                        throw new AssertionError("Two-stage tap info detached");
                    tapInfoCount++;
                }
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
                check("ROOT".equals(off.badges.get("Open display settings")));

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
                        "disable_ltpo", "ime", "Video refresh rate: Battery");
                controls(display, "Battery Saver", "battery_saver_cap");
                master(display, "refresh", "app_policies", "low_light", "tables", "gate144", "fast_idle",
                        "disable_ltpo", "ime", "battery_saver_cap");
                check("EXPERIMENTAL".equals(display.badges.get("gate144")));
                check("ACCESSIBILITY".equals(display.badges.get("Notification shade fallback")));
                check("ROOT".equals(display.badges.get("Open display settings")));
                check("ROOT".equals(display.badges.get("Supported apps")));
                display.actions.get("Default maximum: 165 Hz").run();
                check("default".equals(display.last));
                display.actions.get("Supported apps").run();
                check("apps".equals(display.last));
                display.actions.get("Notification shade fallback").run();
                check("accessibility".equals(display.last));
                check(display.writes == 0);
                check(DisplayTexts.LOW_LIGHT.equals(display.titles.get("low_light")));
                check(DisplayTexts.KEYBOARD.equals(display.titles.get("ime")));
                check(display.summaries.get("Video refresh rate: Battery").equals(DisplayTexts.VIDEO_DESC));
                check(display.infos.get("Video refresh rate: Battery").equals(Arrays.asList(DisplayTexts.VIDEO_INFO)));
                check(DisplayTexts.VIDEO_INFO.contains("• System default:") && DisplayTexts.VIDEO_INFO.contains("• Battery:")
                        && DisplayTexts.VIDEO_INFO.contains("• Cinema (experimental):") && DisplayTexts.VIDEO_INFO.contains("Touch restores"));
                check(DisplayTexts.VIDEO_INFO.startsWith("Available modes:\\n\\n• "));
                check(DisplayTexts.UNLOCK_INFO.startsWith("Available options:\\n\\n• "));
                check(DisplayTexts.ANIMATION_INFO.startsWith("Available options:\\n\\n• "));
                check(display.infos.get("unlock_rate").equals(Arrays.asList(DisplayTexts.UNLOCK_INFO)));
                check(display.infos.get("animation_rate").equals(Arrays.asList(DisplayTexts.ANIMATION_INFO)));
                check(!DisplayTexts.ANIMATION_DESC.contains("Off") && !DisplayTexts.UNLOCK_DESC.contains("Off"));
                display.actions.get("Video refresh rate: Battery").run();
                check(ChoiceDialog.selected == VideoMode.BATTERY);
                ChoiceDialog.listener.accept(VideoMode.CINEMA);
                check(display.written.getInt(VideoMode.KEY, -1) == VideoMode.CINEMA);


                MainActivity disabledAod = new MainActivity();
                disabledAod.state.putBoolean("refresh", true);
                new AodPanel(disabledAod).buildView();
                groups(disabledAod, "Always-On Display");
                master(disabledAod, "aod");

                MainActivity aod = new MainActivity();
                aod.state.putBoolean("aod", true);
                aod.state.putBoolean("partial_aod_light", true);
                new AodPanel(aod).buildView();
                groups(aod, "Always-On Display", "Appearance", "Behavior", "Compatibility");
                controls(aod, "Appearance", "hide_wallpaper", "Brightness mode: System default");
                check(AodTexts.ENABLE.equals(aod.titles.get("aod")));
                check(aod.summaries.get("Brightness mode: System default").equals(AodTexts.BRIGHTNESS_MODE_DESC));
                check(aod.infos.get("Brightness mode: System default").equals(Arrays.asList(AodTexts.BRIGHTNESS_MODE_INFO)));
                check(AodTexts.BRIGHTNESS_MODE_INFO.startsWith("Available modes:\\n\\n• "));
                check(AodTexts.BRIGHTNESS_MODE_INFO.contains("• System default:") && AodTexts.BRIGHTNESS_MODE_INFO.contains("• Adaptive:")
                        && AodTexts.BRIGHTNESS_MODE_INFO.contains("• Fixed:") && AodTexts.BRIGHTNESS_MODE_INFO.contains("level 80"));

                controls(aod, "Behavior", "dark_visible", "block_tap", "block_lift", "shorten_initial_aod");
                controls(aod, "Compatibility", "panoramic", "all_day");
                check(aod.compatibilityInfoCount == 1);
                check(aod.tapInfoCount == 1 && disabledAod.tapInfoCount == 0);
                check(aod.summaries.get("block_tap").equals(AodTexts.TWO_STAGE_TAP_DESC)
                        && !aod.summaries.get("block_tap").contains("native Double-tap"));
                check(AodTexts.TWO_STAGE_TAP_INFO.contains("restored")
                        && AodTexts.TWO_STAGE_TAP_INFO.contains("manually"));
                check("EXPERIMENTAL".equals(aod.badges.get("panoramic")));
                check("EXPERIMENTAL".equals(aod.badges.get("all_day")));
                master(aod, "aod", "panoramic", "hide_wallpaper", "all_day", "dark_visible", "block_tap", "block_lift", "shorten_initial_aod");
                check(!aod.badges.containsKey("partial_aod_light"));
                check(aod.state.getBoolean("partial_aod_light"));
                check(!aod.summaries.get("shorten_initial_aod").contains("OnePlus"));
                check("EXPERIMENTAL".equals(aod.badges.get("shorten_initial_aod")));
                check(aod.groups.get("Appearance").children.isEmpty() && aod.writes == 0);
                aod.actions.get("Brightness mode: System default").run();
                check(ChoiceDialog.selected == 0);
                ChoiceDialog.listener.accept(0);
                check(aod.writes == 0);
                ChoiceDialog.listener.accept(1);
                check(aod.written.getInt(AodBrightnessSettings.MODE, -1) == 1 && aod.writes == 1);
                check(!aod.written.containsKey("partial_aod_light"));

                MainActivity adaptive = new MainActivity();
                adaptive.state.putBoolean("aod", true);
                adaptive.state.putInt(AodBrightnessSettings.MODE, 1);
                adaptive.state.putInt("multiplier", 170);
                adaptive.state.putInt("dark", 80);
                new AodPanel(adaptive).buildView();
                groups(adaptive, "Always-On Display", "Appearance", "Behavior", "Compatibility");
                controls(adaptive, "Appearance", "hide_wallpaper", "Brightness mode: Adaptive", "partial_aod_light");
                check(adaptive.infos.get("Brightness mode: Adaptive").equals(Arrays.asList(AodTexts.BRIGHTNESS_MODE_INFO)));
                check("EXPERIMENTAL".equals(adaptive.badges.get("partial_aod_light")));
                check(!adaptive.summaries.get("partial_aod_light").contains("OnePlus"));
                check("aod".equals(adaptive.masters.get("partial_aod_light")));
                List<SeekBar> sliders = new ArrayList<>();
                for (Object card : adaptive.groups.get("Appearance").children)
                    for (Object child : ((LinearLayout) card).children)
                        if (child instanceof SeekBar) sliders.add((SeekBar) child);
                check(sliders.size() == 3 && adaptive.writes == 0);
                SeekBar running = sliders.get(0), dark = sliders.get(1), bright = sliders.get(2);
                check(running.enabled && running.title.equals("Running brightness: 100%"));
                check(dark.progress == 0 && bright.progress == 0);
                int neutral = running.progress;
                running.slide(0);
                check(adaptive.written.getInt("multiplier", -1) == 25 && adaptive.written.getBoolean("running_brightness"));
                running.slide(neutral);
                check(!adaptive.written.getBoolean("running_brightness") && adaptive.written.getInt("multiplier", -1) == 100);
                dark.slide(1);
                check(adaptive.written.getInt("dark", -1) == 8 && adaptive.written.getBoolean("initial_dark"));
                dark.slide(0);
                check(!adaptive.written.getBoolean("initial_dark") && adaptive.written.getInt("dark", -1) == -1);
                bright.slide(1);
                check(adaptive.written.getInt("bright", -1) == 8 && adaptive.written.getBoolean("initial_bright"));
                check(adaptive.written.getInt(AodBrightnessSettings.MODE, -1) == 1);
                check("custom".equals(adaptive.written.getString("preset")));

                MainActivity fixed = new MainActivity();
                fixed.state.putBoolean("aod", true);
                fixed.state.putBoolean("fixed_brightness", true);
                fixed.state.putInt("fixed", 255);
                new AodPanel(fixed).buildView();
                groups(fixed, "Always-On Display", "Appearance", "Behavior", "Compatibility");
                controls(fixed, "Appearance", "hide_wallpaper", "Brightness mode: Fixed", "partial_aod_light");
                check(fixed.infos.get("Brightness mode: Fixed").equals(Arrays.asList(AodTexts.BRIGHTNESS_MODE_INFO)));
                check("EXPERIMENTAL".equals(fixed.badges.get("partial_aod_light")));
                check("aod".equals(fixed.masters.get("partial_aod_light")));
                check(!fixed.summaries.get("partial_aod_light").contains("OnePlus"));
                sliders.clear();
                for (Object card : fixed.groups.get("Appearance").children)
                    for (Object child : ((LinearLayout) card).children)
                        if (child instanceof SeekBar) sliders.add((SeekBar) child);
                check(sliders.size() == 1 && fixed.writes == 0);
                check(sliders.get(0).title.equals("Fixed brightness: 318.75% (255)"));
                sliders.get(0).slide(0);
                check(fixed.written.getInt("fixed", -1) == 8 && fixed.written.getInt(AodBrightnessSettings.MODE, -1) == 2);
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
actual = [base / name for name in ("panels/DisplayPanel.java", "panels/AodPanel.java", "ui/SliderSteps.java", "config/VideoMode.java", "config/AodBrightnessSettings.java", "texts/AodTexts.java", "texts/DisplayTexts.java", "texts/CommonTexts.java")]
subprocess.run(
    ["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
     *(str(path) for path in src.rglob("*.java")), *(str(path) for path in actual)],
    check=True,
)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.PanelSectionsTest"], check=True)
