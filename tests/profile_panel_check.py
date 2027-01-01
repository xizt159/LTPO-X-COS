"""Compile the actual Profiles panel and exercise mode-aware change rows."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src, classes = output / "src", output / "classes"
files = {
    "android/os/Bundle.java": """package android.os; import java.util.*;
        public class Bundle {
          final Map<String,Object> m=new HashMap<>();
          public boolean containsKey(String k){return m.containsKey(k);}
          public void putInt(String k,int v){m.put(k,v);}
          public int getInt(String k){return getInt(k,0);}
          public int getInt(String k,int d){return (Integer)m.getOrDefault(k,d);}
          public void putString(String k,String v){m.put(k,v);}
          public String getString(String k,String d){return (String)m.getOrDefault(k,d);}
          public void putBoolean(String k,boolean v){m.put(k,v);}
          public boolean getBoolean(String k){return getBoolean(k,false);}
          public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);}
        }""",
    "android/graphics/Color.java": "package android.graphics; public class Color {public static final int TRANSPARENT=0;}",
    "android/view/Gravity.java": "package android.view; public class Gravity {public static final int CENTER_VERTICAL=1;}",
    "android/view/View.java": """package android.view; public class View {
        public boolean enabled=true; public String description; OnClickListener listener;
        public void setBackground(Object o){} public void setEnabled(boolean v){enabled=v;}
        public void setAlpha(float v){} public void setPadding(int l,int t,int r,int b){}
        public void setContentDescription(CharSequence d){description=d.toString();}
        public void setOnClickListener(OnClickListener l){listener=l;}
        public void click(){if(enabled&&listener!=null)listener.onClick(this);}
        public interface OnClickListener{void onClick(View v);}
        }""",
    "android/widget/TextView.java": """package android.widget; import android.view.View;
        public class TextView extends View { public String text; public TextView(Object c){}
        public void setText(String s){text=s;} }""",
    "android/widget/ImageView.java": """package android.widget; import android.view.View;
        public class ImageView extends View {public ImageView(Object c){} public void setImageDrawable(Object o){} }""",
    "android/widget/LinearLayout.java": """package android.widget; import android.view.View; import java.util.*;
        public class LinearLayout extends View {public static final int VERTICAL=1; public List<View> children=new ArrayList<>();
        public LinearLayout(Object c){} public void setOrientation(int n){} public void setGravity(int n){}
        public void addView(View v){children.add(v);} public void addView(View v,LayoutParams p){addView(v);}
        public void removeAllViews(){children.clear();}
        public static class LayoutParams{public LayoutParams(int w,int h){} public LayoutParams(int w,int h,float weight){}
        public void setMargins(int l,int t,int r,int b){} } }""",
    "com/ltpoxcos/Harness.java": """package com.ltpoxcos; import android.os.Bundle;import android.widget.*;import android.view.View;import java.util.*;
        final class Config {static Object URI=new Object();}
        final class UiColors {int divider=4;}
        final class ToolbarIcon {ToolbarIcon(int c){}}
        final class ProfilePresets {static Bundle values(String name){return new Bundle();}}
        final class MainActivity {
            final UiColors colors=new UiColors();final Map<String,LinearLayout> groups=new LinkedHashMap<>();
            final Resolver resolver=new Resolver();Bundle state=new Bundle(); int ink=1,muted=2,accent=3,card=4;
            View reapplyButton; boolean unsaved;
            LinearLayout group(String name){LinearLayout g=new LinearLayout(this);groups.put(name,g);return g;}
            LinearLayout addSettingCard(LinearLayout g){LinearLayout l=new LinearLayout(this);g.addView(l);return l;}
            int dp(int n){return n;} boolean on(String key){return state.getBoolean(key);}
            boolean hasUnsavedProfileChanges(){return unsaved;}
            TextView text(String s,int size,int c){TextView t=new TextView(this);t.setText(s);return t;}
            Object outlinedRipple(int color,int r,int stroke){return new Object();}
            LinearLayout actionWithMark(LinearLayout g,String title,String desc,String badge,View v,Runnable r){return g;}
            void requestReapply(){} void revertActiveProfile(){} void selectProfile(String s){} void saveCurrentProfile(){}
            Resolver getContentResolver(){return resolver;}
            static class Resolver {Bundle baseline=new Bundle(),target=new Bundle();
              Bundle call(Object uri,String method,String arg,Bundle extras){
                return method.equals("profile_baseline_preview")?baseline:method.equals("profile_preview")?target:new Bundle();
              }}
        }
        final class ScreenLayout {
            static final int CARD_RADIUS_DP=10;
            static TextView cardHeading(MainActivity ui,String title,int c){return ui.text(title,14,c);}
            static Object ripple(MainActivity ui,int c,int r){return new Object();}
            static TextView info(MainActivity ui,String s,int m,int a){return cardHeading(ui,s,m);}
            static void addDivider(LinearLayout l,int color){l.addView(new View());}
        }
        final class CollapsibleHeading { static void updateWarning(MainActivity ui,TextView t,String title,boolean expanded,int muted){t.setText(title);} }
        final class CardActionButton {
            static TextView add(MainActivity ui,LinearLayout l,String title,boolean enabled,boolean primary,View.OnClickListener click){
                TextView t=ui.text(title,14,ui.ink);t.enabled=enabled;t.setOnClickListener(click);l.addView(t);return t;}
        }
        public class Harness {
            static int checks;
            static void check(boolean b,String msg){checks++;if(!b)throw new AssertionError(msg);}
            static List<TextView> texts(View root){List<TextView> result=new ArrayList<>();
              if(root instanceof TextView)result.add((TextView)root);
              if(root instanceof LinearLayout)for(View v:((LinearLayout)root).children)result.addAll(texts(v));
              return result;}
            static TextView find(LinearLayout card,String title){for(TextView t:texts(card))if(title.equals(t.text))return t;return null;}
            static void absent(LinearLayout card,String prefix){for(TextView t:texts(card)) check(!t.text.startsWith(prefix), "unexpected "+t.text);}
            public static void main(String[] args){
              MainActivity ui=new MainActivity();Bundle baseline=ui.resolver.baseline;
              baseline.putInt(AodBrightnessSettings.MODE,1);
              ui.state.putString("profile_baseline","custom");ui.state.putBoolean("custom_profile_saved",true);
              ui.state.putInt(AodBrightnessSettings.MODE,1);ui.state.putBoolean("running_brightness",true);ui.state.putInt("multiplier",25);
              ui.state.putBoolean("initial_dark",true);ui.state.putInt("dark",96);ui.state.putInt("fixed",120);
              ui.unsaved=true;ProfilesPanel panel=new ProfilesPanel(ui);panel.buildView();
              LinearLayout card=ui.groups.get("Profile");
              TextView header=find(card,"Unsaved changes (2)");check(header!=null,"two visible changes");
              check(find(card,"Running brightness:  100%  →  25%")==null,"collapsed initially");
              header.click();check(find(card,"Running brightness:  100%  →  25%")!=null,"combined running label");
              check(find(card,"Initial brightness (dark):  Auto  →  120% (96)")!=null,"combined Auto label");
              absent(card,"Adjust running brightness");absent(card,"Brightness multiplier");absent(card,"Fixed brightness:");
              ui.state.putInt(AodBrightnessSettings.MODE,2);panel.refresh();
              check(find(card,"Unsaved changes (2)")!=null,"fixed mode and slider");
              check(find(card,"Brightness mode:  Adaptive  →  Fixed")!=null,"mode row");
              check(find(card,"Fixed brightness:  100% (80)  →  150% (120)")!=null,"fixed row");
              absent(card,"Running brightness:");absent(card,"Initial brightness (dark):");
              ui.state.putInt(AodBrightnessSettings.MODE,0);panel.refresh();
              check(find(card,"Unsaved changes (1)")!=null,"native only mode row");
              absent(card,"Fixed brightness:");absent(card,"Running brightness:");absent(card,"Initial brightness (dark):");
              baseline.putInt(AodBrightnessSettings.MODE,0);ui.unsaved=false;panel.refresh();
              absent(card,"Unsaved changes");check(!find(card,"Apply").enabled&&!find(card,"Revert").enabled,"inactive edits do not enable actions");
              ui.state.putBoolean("panoramic",true);ui.state.putBoolean("all_day",true);ui.unsaved=true;panel.refresh();
              check(find(card,"Unsaved changes (2)")!=null,"two compatibility overrides");
              check(find(card,AodTexts.FULL_SCREEN_SUPPORT+":  Off  →  On")!=null,"shared full-screen support label");
              check(find(card,AodTexts.ALL_DAY_SUPPORT+":  Off  →  On")!=null,"shared all-day support label");
              ui.state.putBoolean("shorten_initial_aod",true);panel.refresh();
              check(find(card,"Unsaved changes (3)")!=null,"initial AOD change counted");
              check(find(card,AodTexts.SHORTEN_INITIAL+":  Off  →  On")!=null,"shared initial AOD label");
              ui.state.putBoolean("partial_aod_light",true);panel.refresh();
              check(find(card,"Unsaved changes (4)")!=null,"partial light change counted");
              check(find(card,AodTexts.PARTIAL_LIGHT+":  Off  →  On")!=null,"shared partial light label");
              ui.state.putBoolean("low_light",true);ui.state.putBoolean("ime",true);
              ui.state.putInt(VideoMode.KEY,VideoMode.CINEMA);ui.state.putBoolean("aod",true);panel.refresh();
              check(find(card,"Unsaved changes (8)")!=null,"all shared feature changes counted");
              check(find(card,DisplayTexts.LOW_LIGHT+":  Off  →  On")!=null,"shared low light label");
              check(find(card,DisplayTexts.KEYBOARD+":  Off  →  On")!=null,"shared keyboard label");
              check(find(card,DisplayTexts.VIDEO+":  Battery  →  Cinema")!=null,"shared video label");
              check(find(card,AodTexts.ENABLE+":  Off  →  On")!=null,"shared AOD master label");
              System.out.println("PASS mode-aware Profiles panel labels, counts, collapsed state and actions");
            }
        }""",
}
for name, content in files.items():
    p = src / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
actual = [repo / "module/src/com/ltpoxcos" / name for name in
          ("panels/ProfilesPanel.java", "config/VideoMode.java", "config/AodBrightnessSettings.java", "ui/SliderSteps.java", "texts/AodTexts.java", "texts/DisplayTexts.java", "texts/CommonTexts.java", "texts/ProfileTexts.java")]
subprocess.run(["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
                *map(str, src.rglob("*.java")), *map(str, actual)], check=True)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.Harness"], check=True)
