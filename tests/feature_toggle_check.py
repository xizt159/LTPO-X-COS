"""Compile the shared switch against minimal Android stand-ins; exercise input and reveal state."""
from pathlib import Path
import subprocess
import sys

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
src, classes = output / "src", output / "classes"
files = {
    "android/content/Context.java": "package android.content; public class Context {}",
    "android/os/SystemClock.java": """package android.os; public class SystemClock {
        public static long now; public static long uptimeMillis(){return now;} }""",
    "android/view/View.java": """package android.view; import android.os.SystemClock;
        public class View {
          public static final int VISIBLE=0, INVISIBLE=4;
          private boolean enabled=true,attached; private int visibility=VISIBLE; private float alpha=1;
          private Runnable callback; private long due; private final ViewPropertyAnimator animator=new ViewPropertyAnimator(this);
          public boolean isEnabled(){return enabled;} public void setEnabled(boolean v){enabled=v;}
          public int getVisibility(){return visibility;} public void setVisibility(int v){visibility=v;}
          public float getAlpha(){return alpha;} public void setAlpha(float v){alpha=v;}
          public boolean isAttachedToWindow(){return attached;} public ViewPropertyAnimator animate(){return animator;}
          protected void onAttachedToWindow(){} protected void onDetachedFromWindow(){}
          public void attach(){attached=true;onAttachedToWindow();}
          public void detach(){onDetachedFromWindow();attached=false;}
          public boolean postDelayed(Runnable r,long ms){callback=r;due=SystemClock.now+ms;return true;}
          public boolean removeCallbacks(Runnable r){if(callback==r){callback=null;return true;}return false;}
          public boolean scheduled(){return callback!=null;}
          public void tick(){if(callback!=null&&SystemClock.now>=due){Runnable r=callback;callback=null;r.run();}}
        }""",
    "android/view/ViewPropertyAnimator.java": """package android.view;
        public class ViewPropertyAnimator {
          final View view; public boolean running; public long duration; private float target; private Runnable end;
          ViewPropertyAnimator(View v){view=v;}
          public ViewPropertyAnimator alpha(float a){target=a;return this;}
          public ViewPropertyAnimator setDuration(long d){duration=d;return this;}
          public ViewPropertyAnimator withEndAction(Runnable a){end=a;return this;}
          public void start(){running=true;}
          public void cancel(){running=false;end=null;}
          public void complete(){if(!running)return;running=false;view.setAlpha(target);Runnable r=end;end=null;if(r!=null)r.run();}
        }""",
    "android/widget/Switch.java": """package android.widget; import android.content.Context; import android.view.View;
        public class Switch extends View {
          boolean checked,broadcasting; OnCheckedChangeListener listener;
          public Switch(Context c){} public boolean isChecked(){return checked;}
          public void setChecked(boolean value){if(checked==value)return;checked=value;
            if(broadcasting||listener==null)return;broadcasting=true;try{listener.onCheckedChanged(this,value);}finally{broadcasting=false;}}
          public interface OnCheckedChangeListener{void onCheckedChanged(Switch b,boolean checked);}
          public void setOnCheckedChangeListener(OnCheckedChangeListener l){listener=l;}
          public void tap(){if(isEnabled())setChecked(!checked);}
        }""",
    "com/ltpoxcos/Harness.java": """package com.ltpoxcos;
        import android.content.Context;import android.os.SystemClock;import android.view.View;
        public class Harness {
          static int checks, writes;
          static void yes(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
          static FeatureToggle build(FeatureToggle.Cooldowns c,String key){FeatureToggle v=new FeatureToggle(new Context(),c,key);
            v.onUserChange(b->writes++);v.attach();return v;}
          public static void main(String[] args){
            FeatureToggle.Cooldowns c=new FeatureToggle.Cooldowns();
            FeatureToggle a=build(c,"a"), b=build(c,"b");
            a.showChecked(true);yes(a.isChecked()&&a.isEnabled()&&writes==0);
            a.tap();yes(!a.isChecked()&&!a.isEnabled()&&writes==1&&a.scheduled());
            a.tap();a.setChecked(true);yes(!a.isChecked()&&writes==1);
            b.tap();yes(b.isChecked()&&writes==2&&!b.isEnabled()); // independent keys
            SystemClock.now=250;a.detach();yes(!a.scheduled());
            FeatureToggle rebuilt=build(c,"a");yes(!rebuilt.isEnabled()&&rebuilt.scheduled());
            SystemClock.now=349;rebuilt.tick();yes(!rebuilt.isEnabled());
            SystemClock.now=350;rebuilt.tick();b.tick();yes(rebuilt.isEnabled()&&b.isEnabled());
            rebuilt.tap();yes(writes==3&&rebuilt.isChecked()&&!rebuilt.isEnabled());
            rebuilt.setAvailable(false);yes(!rebuilt.scheduled()&&!rebuilt.isEnabled());
            SystemClock.now=1000;rebuilt.tick();yes(!rebuilt.isEnabled()); // root write/master/permission still blocks
            rebuilt.showChecked(false);yes(!rebuilt.isChecked()&&writes==3);
            rebuilt.setAvailable(true);yes(rebuilt.isEnabled()); // operation complete
            rebuilt.tap();rebuilt.setAvailable(false);rebuilt.setAvailable(true);
            yes(!rebuilt.isEnabled()&&writes==4); // early operation completion must not shorten cooldown
            SystemClock.now=1350;rebuilt.tick();yes(rebuilt.isEnabled());
            rebuilt.setAvailable(false);rebuilt.setChecked(false);yes(rebuilt.isChecked()&&writes==4);
            rebuilt.setAvailable(true);
            View pending=new View();
            rebuilt.showResolved(false,pending,true);yes(rebuilt.getVisibility()==View.INVISIBLE&&pending.getVisibility()==View.VISIBLE);
            rebuilt.showResolved(true,pending,true);yes(rebuilt.getVisibility()==View.VISIBLE&&rebuilt.getAlpha()==0&&pending.animate().running);
            yes(rebuilt.animate().duration==150&&pending.animate().duration==150);
            rebuilt.showResolved(true,pending,true);yes(rebuilt.animate().running&&pending.animate().running);
            rebuilt.animate().complete();pending.animate().complete();yes(rebuilt.getAlpha()==1&&pending.getVisibility()==View.INVISIBLE);
            rebuilt.showResolved(false,pending,true);rebuilt.showResolved(true,pending,true);rebuilt.finishReveal(pending);
            yes(!rebuilt.animate().running&&!pending.animate().running&&pending.getVisibility()==View.INVISIBLE&&rebuilt.getAlpha()==1);
            rebuilt.showResolved(false,pending,true);rebuilt.showResolved(true,pending,false);
            yes(!rebuilt.animate().running&&!pending.animate().running&&pending.getVisibility()==View.INVISIBLE);
            rebuilt.detach();yes(!rebuilt.scheduled());
            System.out.println("PASS "+checks+" shared toggle cooldown, sync, lifecycle and reveal assertions");
          }
        }""",
}
for name, content in files.items():
    p = src / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
classes.mkdir(parents=True, exist_ok=True)
actual = repo / "module/src/com/ltpoxcos/ui/FeatureToggle.java"
subprocess.run(["javac", "--release", "11", "-encoding", "UTF-8", "-d", str(classes),
                *map(str, src.rglob("*.java")), str(actual)], check=True)
subprocess.run(["java", "-cp", str(classes), "com.ltpoxcos.Harness"], check=True)
