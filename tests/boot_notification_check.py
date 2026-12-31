"""Host tests for the real app-side startup notification (no Android APK)."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src, classes = output / "src", output / "classes"
files = {
    "android/R.java": """package android; public final class R {public static class drawable {public static int ic_dialog_info=1;}}""",
    "android/content/SharedPreferences.java": """package android.content; import java.util.*;
        public class SharedPreferences {Map<String,Object> m=new HashMap<>();
        public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);}
        public int getInt(String k,int d){return (Integer)m.getOrDefault(k,d);}
        public Editor edit(){return new Editor();}
        public class Editor {Map<String,Object> next=new HashMap<>();public Editor putBoolean(String k,boolean v){next.put(k,v);return this;}
        public Editor putInt(String k,int v){next.put(k,v);return this;}public boolean commit(){m.putAll(next);return true;}}}""",
    "android/content/ContentResolver.java": """package android.content; public class ContentResolver {public int boot=1;}""",
    "android/content/Context.java": """package android.content;import android.app.NotificationManager;import android.content.pm.PackageManager;
        public class Context {public final SharedPreferences prefs=new SharedPreferences();public final ContentResolver resolver=new ContentResolver();
        public final NotificationManager manager=new NotificationManager();public final PackageManager packages=new PackageManager();
        public Context createDeviceProtectedStorageContext(){return this;}public Context getApplicationContext(){return this;}
        public SharedPreferences getSharedPreferences(String k,int m){return prefs;}public ContentResolver getContentResolver(){return resolver;}
        public <T>T getSystemService(Class<T> t){return t.cast(manager);} public PackageManager getPackageManager(){return packages;}
        public Resources getResources(){return new Resources();} public String getPackageName(){return "com.ltpoxcos";}
        public static class Resources {public int getIdentifier(String n,String t,String p){return 9;}}}""",
    "android/content/ComponentName.java": """package android.content;public class ComponentName {public ComponentName(Context c,Class<?> t){}}""",
    "android/content/pm/PackageManager.java": """package android.content.pm;import android.content.ComponentName;
        public class PackageManager {public static final int COMPONENT_ENABLED_STATE_ENABLED=1,COMPONENT_ENABLED_STATE_DISABLED=2,DONT_KILL_APP=1;
        public int state=2;public void setComponentEnabledSetting(ComponentName n,int s,int flags){state=s;}}""",
    "android/content/Intent.java": """package android.content;public class Intent {
        public static final String ACTION_BOOT_COMPLETED="android.intent.action.BOOT_COMPLETED";
        public static final int FLAG_ACTIVITY_CLEAR_TOP=1,FLAG_ACTIVITY_SINGLE_TOP=2;public String action;public Class<?> target;public int flags;
        public Intent(String a){action=a;}public Intent(Context c,Class<?> t){target=t;}public Intent setAction(String a){action=a;return this;}
        public Intent addFlags(int f){flags|=f;return this;}public String getAction(){return action;}}""",
    "android/content/BroadcastReceiver.java": """package android.content;public abstract class BroadcastReceiver {public abstract void onReceive(Context c,Intent i);}""",
    "android/provider/Settings.java": """package android.provider;public class Settings {public static class Global {
        public static final String BOOT_COUNT="boot_count";public static int getInt(android.content.ContentResolver r,String k,int d){return r.boot;}}}""",
    "android/os/Looper.java": """package android.os;public class Looper {public static Looper getMainLooper(){return new Looper();}}""",
    "android/os/Handler.java": """package android.os;import java.util.*;public class Handler {public static final Queue<Runnable> jobs=new ArrayDeque<>();
        public Handler(Looper l){}public boolean post(Runnable r){jobs.add(r);return true;}public static void drain(){while(!jobs.isEmpty())jobs.remove().run();}}""",
    "android/app/NotificationChannel.java": """package android.app;public class NotificationChannel {
        public int importance;public boolean vibration=true,badge=true;public Object sound=new Object();public NotificationChannel(String id,String n,int i){importance=i;}
        public void setSound(Object s,Object a){sound=s;} public void enableVibration(boolean b){vibration=b;}public void setShowBadge(boolean b){badge=b;}
        public int getImportance(){return importance;}}""",
    "android/app/NotificationManager.java": """package android.app;public class NotificationManager {
        public static final int IMPORTANCE_LOW=2,IMPORTANCE_NONE=0;public boolean allowed=true;public int notifications,cancels;public Notification note;public NotificationChannel channel;
        public boolean areNotificationsEnabled(){return allowed;}public void createNotificationChannel(NotificationChannel c){if(channel==null)channel=c;}
        public NotificationChannel getNotificationChannel(String id){return channel;}public void notify(int id,Notification n){notifications++;note=n;}public void cancel(int id){cancels++;}}""",
    "android/app/PendingIntent.java": """package android.app;import android.content.*;public class PendingIntent {
        public static final int FLAG_IMMUTABLE=1,FLAG_UPDATE_CURRENT=2;public Intent intent;public int flags;
        public static PendingIntent getActivity(Context c,int id,Intent i,int f){PendingIntent p=new PendingIntent();p.intent=i;p.flags=f;return p;}}""",
    "android/app/Notification.java": """package android.app;import android.content.Context;public class Notification {
        public PendingIntent action;public boolean dismiss,quiet;public String title,text;public int icon;
        public static class Builder {Notification n=new Notification();public Builder(Context c,String channel){}public Builder setSmallIcon(int i){n.icon=i;return this;}
        public Builder setContentTitle(String t){n.title=t;return this;}public Builder setContentText(String t){n.text=t;return this;}
        public Builder setContentIntent(PendingIntent p){n.action=p;return this;}public Builder setAutoCancel(boolean b){n.dismiss=b;return this;}
        public Builder setOnlyAlertOnce(boolean b){n.quiet=b;return this;}public Builder setShowWhen(boolean b){return this;}public Notification build(){return n;}}}""",
    "com/ltpoxcos/MainActivity.java": """package com.ltpoxcos;public class MainActivity {}""",
    "com/ltpoxcos/BootNotificationTest.java": """package com.ltpoxcos;import android.content.*;import android.os.Handler;import android.app.*;import java.lang.reflect.*;import java.util.concurrent.atomic.AtomicBoolean;
        public class BootNotificationTest {
        static int checks;static void yes(boolean b){checks++;if(!b)throw new AssertionError("boot "+checks);}
        static final String READY="version=1.1.0,ready=true,voteHook=true,rateStatus{config;x=1;configStatus=loads:1,failures:13,fault:none,retryPosts:1}";
        static void restart()throws Exception {Field f=BootNotification.class.getDeclaredField("scheduled");f.setAccessible(true);((AtomicBoolean)f.get(null)).set(false);
        f=BootNotification.class.getDeclaredField("readySeen");f.setAccessible(true);f.setBoolean(null,false);}
        static void report(Context c){BootNotification.onSystemReport(c,READY);}
        static void boot(Context c){new BootNotificationReceiver().onReceive(c,new Intent(Intent.ACTION_BOOT_COMPLETED));}
        public static void main(String[] args)throws Exception{
          Context c=new Context();yes(!BootNotification.enabled(c));report(c);boot(c);yes(Handler.jobs.isEmpty()&&c.manager.notifications==0);
          yes(BootNotification.setEnabled(c,true)&&c.packages.state==1);yes(BootNotification.enabled(c));
          report(c);report(c);yes(Handler.jobs.size()==1&&c.manager.notifications==0);Handler.drain();yes(c.manager.notifications==0);
          restart();boot(c);yes(c.manager.notifications==0); // boot alone proves nothing
          yes(!BootNotification.readyReport(READY.replace("ready=true","ready=false")));
          yes(!BootNotification.readyReport(READY.replace("loads:1","loads:0")));
          yes(!BootNotification.readyReport(READY.replace("fault:none","fault:error")));
          report(c);Handler.drain();yes(c.manager.notifications==0); // early report before boot-count increment
          c.resolver.boot=2;boot(c);yes(c.manager.notifications==1);
          Notification n=c.manager.note;yes(n.dismiss&&n.quiet&&n.icon==9&&n.action.intent.target==MainActivity.class);
          yes(n.action.intent.action.equals(BootNotification.OPEN_MONITORING)&&(n.action.flags&PendingIntent.FLAG_IMMUTABLE)!=0);
          yes(c.manager.channel.importance==2&&c.manager.channel.sound==null&&!c.manager.channel.vibration&&!c.manager.channel.badge);
          restart();report(c);Handler.drain();boot(c);yes(c.manager.notifications==1);
          restart();c.resolver.boot=3;c.manager.allowed=false;report(c);Handler.drain();yes(c.manager.notifications==1);
          restart();c.manager.allowed=true;c.manager.channel.importance=0;report(c);Handler.drain();yes(c.manager.notifications==1);
          restart();c.manager.channel.importance=2;report(c);yes(BootNotification.setEnabled(c,false));Handler.drain();boot(c);
          yes(!BootNotification.enabled(c)&&c.packages.state==2&&c.manager.notifications==1&&c.manager.cancels==1);
          yes(BootNotification.setEnabled(c,true));restart();report(c);Handler.drain();yes(c.manager.notifications==1);
          c.resolver.boot=4;restart();report(c);Handler.drain();yes(c.manager.notifications==2);
          Context missing=new Context();missing.resolver.boot=-1;yes(!BootNotification.setEnabled(missing,true)&&missing.packages.state==2);
          Context permission=new Context();
          permission.manager.allowed=false;
          yes(!BootNotification.notificationsAllowed(permission));
          yes(!BootNotification.setEnabled(permission,true)&&!BootNotification.enabled(permission)&&permission.packages.state==2);
          permission.manager.allowed=true;
          yes(BootNotification.notificationsAllowed(permission)&&BootNotification.setEnabled(permission,true));
          yes(BootNotification.reconcileEnabled(permission)&&permission.packages.state==1);
          permission.manager.allowed=false; // native settings revoked while preference enabled
          yes(!BootNotification.reconcileEnabled(permission)&&!BootNotification.enabled(permission));
          yes(permission.packages.state==2&&permission.manager.cancels==1);
          permission.manager.allowed=true;
          yes(!BootNotification.reconcileEnabled(permission)); // permission alone does not re-enable
          yes(BootNotification.setEnabled(permission,true));
          permission.manager.channel=new NotificationChannel("boot_status","Startup status",0);
          yes(!BootNotification.notificationsAllowed(permission)&&!BootNotification.reconcileEnabled(permission));
          yes(!BootNotification.enabled(permission)&&permission.packages.state==2);
          permission.manager.channel.importance=2;
          yes(BootNotification.notificationsAllowed(permission)&&!BootNotification.reconcileEnabled(permission));
          System.out.println("PASS "+checks+" boot readiness, opt-in, permission, deduplication and Monitoring intent assertions");
        }}""",
}
for name, content in files.items():
    p = src / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
base = repo / "module/src/com/ltpoxcos"
actual = [base / n for n in ("lifecycle/BootNotification.java", "lifecycle/BootNotificationReceiver.java", "texts/MonitoringTexts.java")]
subprocess.run(["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
                *map(str, src.rglob("*.java")), *map(str, actual)], check=True)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.BootNotificationTest"], check=True)
