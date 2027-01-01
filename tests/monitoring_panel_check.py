"""Compile the actual Monitoring panel and verify collapsed state, actions and full export."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src, classes = output / "src", output / "classes"
files = {
    "android/os/Bundle.java": """package android.os; import java.util.*;
        public class Bundle { Map<String,Object> m=new HashMap<>();
        public void putString(String k,String v){m.put(k,v);}
        public void putStringArray(String k,String[] v){m.put(k,v);}
        public String[] getStringArray(String k){return (String[])m.get(k);}
        public String getString(String k,String d){return (String)m.getOrDefault(k,d);}
        public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);}
        public void putBoolean(String k,boolean v){m.put(k,v);}
        public void putBooleanArray(String k,boolean[] v){m.put(k,v);}
        public boolean[] getBooleanArray(String k){return (boolean[])m.get(k);} }""",
    "android/graphics/Color.java": "package android.graphics; public class Color {public static final int TRANSPARENT=0;}",
    "android/view/View.java": """package android.view; public class View {
        public static final int VISIBLE=0,GONE=8; public int visibility=VISIBLE;
        public boolean clickable=true; public String description; OnClickListener listener;
        public void setVisibility(int v){visibility=v;} public void setBackground(Object o){}
        public void setClickable(boolean v){clickable=v;} public void setFocusable(boolean b){}
        public void setContentDescription(CharSequence d){description=d.toString();}
        public void setOnClickListener(OnClickListener l){listener=l;} public void click(){if(clickable&&listener!=null)listener.onClick(this);}
        public boolean postDelayed(Runnable r,long ms){r.run();return true;}
        public interface OnClickListener{void onClick(View v);} }""",
    "android/widget/TextView.java": """package android.widget; import android.view.View; public class TextView extends View {
        public String text; public boolean primary,enabled; public TextView(Object c){}
        public void setText(String s){text=s;} public CharSequence getText(){return text;}
        public void setTextSize(int s){} public void setTextColor(int c){}
        public void setTextIsSelectable(boolean v){} public void setPadding(int l,int t,int r,int b){} }""",
    "android/widget/LinearLayout.java": """package android.widget; import android.view.View; import java.util.*;
        public class LinearLayout extends View { public static final int VERTICAL=1; public List<View> children=new ArrayList<>();
        public LinearLayout(Object c){} public void setOrientation(int n){}
        public void addView(View v){children.add(v);} public void addView(View v,LayoutParams p){addView(v);}
        public static class LayoutParams{public LayoutParams(int w,int h){}} }""",
    "android/widget/Toast.java": """package android.widget; public class Toast {
        public static final int LENGTH_SHORT=0;public static Toast makeText(Object c,String s,int d){return new Toast();}
        public void show(){} }""",
    "com/ltpoxcos/Harness.java": """package com.ltpoxcos; import android.os.Bundle;import android.widget.*;import android.view.View;import java.util.*;
        final class Config {static Object URI=new Object();}
        final class UiColors {int text=1,muted=2,accent=3,divider=4;}
        final class MainActivity {
            final UiColors colors=new UiColors();final Map<String,LinearLayout> groups=new LinkedHashMap<>();
            final Resolver resolver=new Resolver();String exported;int startupRows;
            LinearLayout group(String name){LinearLayout g=new LinearLayout(this);groups.put(name,g);return g;}
            LinearLayout addSettingCard(LinearLayout g){LinearLayout l=new LinearLayout(this);g.addView(l);return l;}
            int dp(int n){return n;}void refreshRateOverlayToggle(LinearLayout g){}void syncRefreshRateOverlayState(){}void bootNotificationToggle(LinearLayout g){startupRows++;}
            Resolver getContentResolver(){return resolver;}void exportDiagnostics(String s){exported=s;}
            void runOnUiThread(Runnable r){r.run();} boolean isFinishing(){return false;} boolean isDestroyed(){return false;}
            String diagnosticBuildInfo(){return "version=1.1.0,buildCommit=installed";}
            static class Resolver {Bundle data=new Bundle();int reads;Bundle call(Object uri,String method,String arg,Bundle extras){reads++;return data;}}
        }
        final class ScreenLayout {
            static final int CARD_RADIUS_DP=10;
            static TextView cardHeading(MainActivity ui,String title,int c){TextView t=new TextView(ui);t.setText(title);return t;}
            static Object ripple(MainActivity ui,int c,int r){return new Object();}
            static TextView info(MainActivity ui,String s,int m,int a){return cardHeading(ui,s,m);}
            static void addDivider(LinearLayout l,int color){l.addView(new View());}
        }
        final class CollapsibleHeading { static void update(MainActivity ui,TextView t,String title,boolean expanded,int muted){t.setText(title);} }
        final class CardActionButton {
            static TextView add(MainActivity ui,LinearLayout l,String title,boolean enabled,boolean primary,View.OnClickListener click){
                TextView t=new TextView(ui);t.setText(title);t.enabled=enabled;t.primary=primary;t.setOnClickListener(click);l.addView(t);return t;}
            static void setState(MainActivity ui,TextView t,boolean enabled,boolean primary){t.enabled=enabled;t.primary=primary;}
        }
        public class Harness {
            static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
            static LinearLayout card(MainActivity ui){return (LinearLayout)ui.groups.get("Diagnostics").children.get(0);}
            public static void main(String[] args){
                MainActivity ui=new MainActivity();Bundle snapshots=ui.resolver.data;
                String raw="version=1.1.0,buildCommit=123456789abc,ready=true,voteHook=true,sceneHook=true,focusHook=true,rateStatus{requestedDefaultMax=120;adaptivePicker=raw-only}";
                snapshots.putString("system_server_status",raw);
                snapshots.putString("system_server_at","0");
                snapshots.putStringArray("configuration_keys",new String[]{"refresh","rate"});
                snapshots.putStringArray("configuration_values",new String[]{"true","120"});
                snapshots.putString("systemui_status","exactHooks=8/8,failures=0,lastFailure=none,features=brightness-terminal=bound:int+named-float");
                DiagnosticsPanel panel=new DiagnosticsPanel(ui,null);panel.buildView();
                check(ui.groups.containsKey("Startup")&&ui.startupRows==1,"Startup toggle appears once");
                LinearLayout testCard=(LinearLayout)ui.groups.get("Test diagnostics").children.get(0);
                LinearLayout testActions=(LinearLayout)testCard.children.get(testCard.children.size()-1);
                TextView capture=(TextView)testActions.children.get(0), captureExport=(TextView)testActions.children.get(1);
                check(capture.text.equals("Capture")&&capture.enabled&&capture.primary,"test capture explicitly enabled");
                check(captureExport.text.equals("Export capture")&&!captureExport.enabled,"export disabled until capture");

                LinearLayout card=card(ui);View heading=card.children.get(0),details=card.children.get(1);
                check(details.visibility==View.GONE,"Rate Status initially collapsed");
                check(card.children.get(4).visibility==View.GONE && card.children.get(7).visibility==View.GONE && card.children.get(10).visibility==View.GONE,"reports initially collapsed");
                check(((TextView)card.children.get(9)).text.contains("No report"),"missing AOD report identified");
                LinearLayout actions=(LinearLayout)card.children.get(card.children.size()-1);
                TextView refresh=(TextView)actions.children.get(0),export=(TextView)actions.children.get(1);
                check(refresh.text.equals("Refresh")&&!refresh.primary&&export.text.equals("Export")&&export.primary,"secondary Refresh and primary Export");
                int reads=ui.resolver.reads;refresh.click();check(ui.resolver.reads==reads+1&&!refresh.primary,"Refresh works and stays secondary");
                // Change provider data after Refresh. Export must read exactly once and use the newer data.
                reads=ui.resolver.reads;
                snapshots.putStringArray("configuration_values",new String[]{"true","90"});
                snapshots.putString("system_server_at","1000");
                export.click();check(ui.resolver.reads==reads+1,"Export reads exactly once");
                check(ui.exported.contains("Last reported: 1970-01-01T00:00:01Z")&&ui.exported.contains("  rate=90")&&!ui.exported.contains("  rate=120"),"Export reloads current settings and report timestamps");
                snapshots.putStringArray("configuration_values",new String[]{"true","120"});
                snapshots.putString("system_server_at","0");
                export.click();check(ui.exported.contains("Last reported: 1970-01-01T00:00:00Z\\n\\n")&&ui.exported.contains("adaptivePicker=raw-only")&&ui.exported.contains("123456789abc")&&ui.exported.contains("brightness-terminal=bound:int+named-float")&&ui.exported.contains("\\n\\nSaved configuration:\\n  refresh=true\\n  rate=120")&&!ui.exported.contains("Captured on Refresh:"),"full export includes indented saved config without redundant timestamp");
                heading.click();check(details.visibility==View.VISIBLE,"expand rate details");
                Bundle saved=new Bundle();panel.saveState(saved);
                MainActivity restored=new MainActivity();restored.resolver.data=snapshots;
                new DiagnosticsPanel(restored,saved).buildView();
                check(card(restored).children.get(1).visibility==View.VISIBLE,"expanded state restored");
                heading.click();check(details.visibility==View.GONE,"collapse rate details");
                snapshots.putStringArray("configuration_values",null);
                export.click();check(ui.exported.contains("Configuration unavailable.")&&ui.exported.contains("adaptivePicker=raw-only"),"configuration failure preserves reports");
                ui.resolver.data=null;reads=ui.resolver.reads;export.click();
                check(ui.resolver.reads==reads+1&&ui.exported.contains("Unable to load diagnostics")&&ui.exported.contains("Configuration unavailable.")&&!ui.exported.contains("adaptivePicker=raw-only")&&!ui.exported.contains("  rate=120"),"failed Export reload never presents stale data");
                System.out.println("PASS Monitoring collapsed state, action order, refresh and complete export assertions");
            }
        }""",
}
for name, content in files.items():
    p = src / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
actual = [repo / "module/src/com/ltpoxcos" / name for name in
          ("panels/DiagnosticsPanel.java", "diagnostics/MonitoringSummary.java", "diagnostics/DiagnosticRate.java", "diagnostics/DiagnosticExportFormat.java", "diagnostics/TestCapture.java", "diagnostics/NativeDisplayEvidence.java", "texts/MonitoringTexts.java")]
subprocess.run(["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
                *map(str, src.rglob("*.java")), *map(str, actual)], check=True)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.Harness"], check=True)
