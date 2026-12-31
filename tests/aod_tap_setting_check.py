"""Actual native tap override adapter with a fake secure setting and durable journal."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src, classes = output / "src", output / "classes"
files = {
    "android/os/Bundle.java": """package android.os; import java.util.*;
        public class Bundle {private Map<String,Object> values=new HashMap<>();
        public String getString(String k,String d){return (String)values.getOrDefault(k,d);}
        public void putString(String k,String v){values.put(k,v);}
        public void putBoolean(String k,boolean v){values.put(k,v);}
        public boolean getBoolean(String k,boolean d){return (Boolean)values.getOrDefault(k,d);} }""",
    "android/os/Process.java": """package android.os;
        public class Process {public static int uid=1000; public static int myUid(){return uid;}}""",
    "android/app/ActivityManager.java": """package android.app;
        public class ActivityManager {public static int user; public static int getCurrentUser(){return user;}}""",
    "android/content/pm/PackageManager.java": """package android.content.pm;
        public class PackageManager {public static final int PERMISSION_GRANTED=0;}""",
    "android/content/Context.java": """package android.content;
        public class Context {public boolean permitted=true; public final ContentResolver resolver=new ContentResolver();
        public ContentResolver getContentResolver(){return resolver;} public int checkSelfPermission(String p){return permitted?0:-1;}}""",
    "android/content/ContentResolver.java": """package android.content; import android.os.Bundle;
        public class ContentResolver {
        public String value="1",original; public boolean failClaim,failWrite,failClear,failRead,changeOnClaim;
        public int writes,claims,clears,reads;
        public Bundle call(Object uri,String method,String op,Bundle extras){
            if(!"aod_tap_override".equals(method))throw new AssertionError(method);
            Bundle b=new Bundle();
            switch(op){
                case "read": if(failRead)throw new IllegalStateException();reads++;b.putString("original",original);break;
                case "claim": if(failClaim)throw new IllegalStateException();claims++;
                    b.putBoolean("claimed",original==null);if(original==null)original=extras.getString("original",null);
                    if(changeOnClaim)value="0";break;
                case "clear":if(failClear)throw new IllegalStateException();clears++;original=null;break;
                case "disown":original="0";break;
                default:throw new AssertionError(op);
            }return b;
        }}""",
    "android/provider/Settings.java": """package android.provider;import android.content.ContentResolver;
        public class Settings {public static class Secure{
            private static void key(String k){if(!"oplus_customize_gesture_double_touch_on".equals(k))throw new AssertionError(k);}
            public static String getString(ContentResolver r,String k){key(k);return r.value;}
            public static boolean putString(ContentResolver r,String k,String v){key(k);
                if(r.original==null)throw new AssertionError("write before journal");
                if(r.failWrite)return false; r.writes++;r.value=v;return true;}
        }}""",
    "com/ltpoxcos/xp/XposedHelpers.java": """package com.ltpoxcos.xp;
        public class XposedHelpers {public static Object callStaticMethod(Class<?> c,String m,Object... a)throws Exception{return c.getMethod(m).invoke(null);}}""",
    "com/ltpoxcos/Harness.java": """package com.ltpoxcos;
        import android.content.*; import java.util.*;
        final class Config {
            static final Object URI=new Object();static Context context=new Context();static boolean ready,master,tap;
            static List<Runnable> listeners=new ArrayList<>();static Context context(){return context;}
            static boolean snapshotReady(){return ready;}static boolean aod(String k){return master&&tap;}
            static void listenLoaded(Runnable r){listeners.add(r);if(ready)r.run();}
            static void load(){ready=true;for(Runnable r:listeners)r.run();}
        }
        final class AodAccess {static boolean supported=true;static boolean verifiedWorkshopFirmware(){return supported;}}
        final class AodPolicy {static String status;static void recordFeatureBinding(String k,String r){status=r;}static String hookStatus(){return status;}}
        final class DiagnosticsReporter {static void publish(Context c,String s,String r){}}
        public class Harness {
            static int checks;
            static void yes(boolean value,String msg){checks++;if(!value)throw new AssertionError(msg);}
            static ContentResolver fresh(boolean hooks,boolean enabled,String value){
                Config.listeners.clear();Config.context=new Context();Config.ready=false;Config.master=true;Config.tap=enabled;
                AodAccess.supported=true;android.app.ActivityManager.user=0;android.os.Process.uid=1000;
                Config.context.resolver.value=value;AodTapSettingPolicy.install(hooks);return Config.context.resolver;
            }
            public static void main(String[] args){
                ContentResolver r=fresh(true,true,"1");
                yes(r.reads==0&&r.writes==0,"no IPC before ready");Config.load();
                yes(r.value.equals("0")&&r.original.equals("1")&&r.writes==1,"native on disabled after durable claim");
                Config.load();yes(r.writes==1&&r.claims==1,"unchanged config never rewrites");
                Config.listeners.clear();Config.ready=false;AodTapSettingPolicy.install(true);Config.load();
                yes(r.writes==1&&r.original.equals("1"),"process restart preserves journal");
                Config.master=false;Config.load();yes(r.value.equals("1")&&r.original==null&&r.writes==2,"master disable restores");
                Config.master=true;Config.load();Config.tap=false;Config.load();
                yes(r.value.equals("1")&&r.original==null&&r.writes==4,"feature disable restores");
                r=fresh(true,true,"0");Config.load();yes(r.original.equals("0")&&r.writes==0,"native off stays off");
                r.value="1";Config.load();yes(r.writes==0,"manual change not overwritten");Config.tap=false;Config.load();
                yes(r.value.equals("1")&&r.original==null,"manual on preserved");
                r=fresh(true,true,"1");Config.load();r.value="1";Config.load();
                yes(r.writes==1&&r.original.equals("0"),"observed external change releases ownership");
                r.value="0";Config.tap=false;Config.load();yes(r.value.equals("0")&&r.writes==1,"later manual off stays off");
                r=fresh(true,true,null);Config.load();yes(r.writes==0&&r.claims==0,"unknown/absent value fail closed");
                r=fresh(true,true,"2");Config.load();yes(r.writes==0&&r.claims==0,"unsupported value fail closed");
                r=fresh(true,true,"1");r.failClaim=true;Config.load();yes(r.writes==0&&r.original==null,"failed backup blocks write");
                r=fresh(true,true,"1");r.failWrite=true;Config.load();yes(r.writes==0&&r.original.equals("1"),"write failure retains backup");
                r.failWrite=false;Config.tap=false;Config.load();yes(r.value.equals("1")&&r.original==null,"failed activation releases on disable");
                r=fresh(true,true,"1");Config.load();r.failWrite=true;Config.tap=false;Config.load();
                yes(r.original.equals("1")&&r.value.equals("0"),"restore failure retains backup");
                r.failWrite=false;Config.load();yes(r.value.equals("1")&&r.original==null,"restore retries on next config load");
                r=fresh(true,true,"1");Config.load();r.failClear=true;Config.tap=false;Config.load();yes(r.value.equals("1")&&r.original.equals("1"),"clear failure after restore keeps journal");
                r.failClear=false;Config.load();yes(r.original==null&&r.writes==2,"no redundant restore");
                r=fresh(true,true,"1");r.changeOnClaim=true;Config.load();yes(r.writes==0&&r.original.equals("0"),"concurrent external change releases ownership");
                r=fresh(true,true,"1");r.failRead=true;Config.load();yes(r.writes==0,"provider unavailable");
                r=fresh(false,true,"1");Config.load();yes(r.writes==0&&r.claims==0,"failed bindings no activation");
                r=fresh(false,true,"0");r.original="1";Config.load();yes(r.value.equals("1")&&r.original==null,"failed bindings release previous override");
                r=fresh(true,true,"1");Config.context.permitted=false;Config.load();yes(r.reads==0&&r.writes==0,"permission denied no calls");
                r=fresh(true,true,"1");android.app.ActivityManager.user=10;Config.load();yes(r.reads==0&&r.writes==0,"secondary active user fail closed");
                r=fresh(true,true,"1");android.os.Process.uid=1010000;Config.load();yes(r.reads==0&&r.writes==0,"secondary process user fail closed");
                r=fresh(true,true,"1");Config.listeners.clear();AodAccess.supported=false;AodTapSettingPolicy.install(true);Config.load();
                yes(r.reads==0&&r.writes==0,"unsupported firmware fail closed");
                System.out.println("PASS "+checks+" native tap override, journal and firmware/UID guard assertions");
            }
        }""",
}
for name, content in files.items():
    path = src / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
actual = repo / "module/src/com/ltpoxcos/policies/aod"
subprocess.run(["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
                *map(str, src.rglob("*.java")), str(actual / "NativeTapOverride.java"),
                str(actual / "AodTapSettingPolicy.java")], check=True)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.Harness"], check=True)
