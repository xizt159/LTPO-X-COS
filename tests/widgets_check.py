from pathlib import Path
import subprocess,sys,os
r=Path(__file__).resolve().parents[1];base=Path(sys.argv[1]).resolve();src=base/'src';out=base/'classes';sdk=Path(os.environ.get('ANDROID_JAR',str(r.parent/'sdk/platform/android-34/android.jar')))
f={
'android/graphics/PixelFormat.java':'package android.graphics;public class PixelFormat {public static final int TRANSLUCENT=-3;}',
'android/content/Context.java':'''package android.content;public class Context {public static final int RECEIVER_EXPORTED=2;public static Intent sticky;public static BroadcastReceiver receiver;public android.content.res.Resources getResources(){return new android.content.res.Resources();}public Intent registerReceiver(BroadcastReceiver r,IntentFilter f,int flags){receiver=r;return sticky;}}''',
'android/content/Intent.java':'''package android.content;import java.util.*;public class Intent {public static final String ACTION_BATTERY_CHANGED="battery",ACTION_SCREEN_ON="on",ACTION_SCREEN_OFF="off";String action;Map<String,Integer> data=new HashMap<>();public Intent(String a){action=a;}public String getAction(){return action;}public Intent putExtra(String k,int v){data.put(k,v);return this;}public int getIntExtra(String k,int d){return data.getOrDefault(k,d);}}''',
'android/content/IntentFilter.java':'package android.content;public class IntentFilter {public IntentFilter(String s){}public void addAction(String s){}}',
'android/content/BroadcastReceiver.java':'package android.content;public abstract class BroadcastReceiver {public abstract void onReceive(Context c,Intent i);}',
'android/content/res/Resources.java':'''package android.content.res;public class Resources {public android.util.DisplayMetrics getDisplayMetrics(){return new android.util.DisplayMetrics();}public Configuration getConfiguration(){return new Configuration();}public int getIdentifier(String n,String t,String p){return 1;}public int getDimensionPixelSize(int id){return 90;}}''',
'android/content/res/Configuration.java':'package android.content.res;public class Configuration {public int uiMode=0x20;}',
'android/util/DisplayMetrics.java':'package android.util;public class DisplayMetrics {public float density=3;}',
'android/os/Handler.java':'package android.os;public class Handler {public Handler(Looper l){}public boolean post(Runnable r){r.run();return true;}}',
'android/os/Looper.java':'package android.os;public class Looper {public static Looper getMainLooper(){return new Looper();}}',
'android/view/View.java':'''package android.view;public class View {public static final int VISIBLE=0,GONE=8;protected android.content.Context context;int visibility;public int invalidates;public View(android.content.Context c){context=c;}public android.content.Context getContext(){return context;}public void setVisibility(int v){visibility=v;}public int getVisibility(){return visibility;}public void setTranslationZ(float z){}public void setClickable(boolean b){}public void setFocusable(boolean b){}public void invalidate(){invalidates++;}public void setContentDescription(CharSequence s){}public boolean onTouchEvent(MotionEvent e){return true;}}''',
'android/view/ViewTreeObserver.java':'package android.view;public class ViewTreeObserver {public interface OnPreDrawListener {boolean onPreDraw();}OnPreDrawListener listener;public void addOnPreDrawListener(OnPreDrawListener l){listener=l;}public void draw(){listener.onPreDraw();}}',
'android/view/MotionEvent.java':'package android.view;public class MotionEvent {}',
'android/widget/FrameLayout.java':'''package android.widget;import android.view.*;import java.util.*;public class FrameLayout extends View {public ArrayList<View> children=new ArrayList<>();ViewTreeObserver observer=new ViewTreeObserver();public FrameLayout(android.content.Context c){super(c);}public void addView(View v,LayoutParams p){children.add(v);}public ViewTreeObserver getViewTreeObserver(){return observer;}public static class LayoutParams {public int topMargin;public LayoutParams(int w,int h,int g){}public void setMarginEnd(int m){}}}''',
'android/widget/TextView.java':'package android.widget;public class TextView extends android.view.View {CharSequence text="";public TextView(android.content.Context c){super(c);}public void setTextColor(int c){}public void setTextSize(float s){}public void setText(CharSequence s){text=s;}public CharSequence getText(){return text;}}',
'android/graphics/Rect.java':'package android.graphics;public class Rect {public int left,top;public int width(){return 60;}public int height(){return 60;}}',
'android/graphics/drawable/Drawable.java':'''package android.graphics.drawable;public abstract class Drawable {public abstract void draw(android.graphics.Canvas c);public abstract void setAlpha(int a);public abstract void setColorFilter(android.graphics.ColorFilter f);public abstract int getOpacity();public void invalidateSelf(){}public int getIntrinsicWidth(){return -1;}public int getIntrinsicHeight(){return -1;}public android.graphics.Rect getBounds(){return new android.graphics.Rect();}}''',
'android/graphics/Paint.java':'''package android.graphics;public class Paint {public static final int ANTI_ALIAS_FLAG=1;public enum Style {STROKE}public enum Cap {ROUND}public enum Join {ROUND}public Paint(int n){}public void setColor(int c){}public void setStrokeWidth(float w){}public void setStyle(Style s){}public void setStrokeCap(Cap c){}public void setStrokeJoin(Join j){}public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}}''',
'android/graphics/ColorFilter.java':'package android.graphics;public class ColorFilter {}',
'android/graphics/Path.java':'package android.graphics;public class Path {public void moveTo(float x,float y){}public void lineTo(float x,float y){}}',
'android/graphics/Canvas.java':'package android.graphics;public class Canvas {public int paths,arcs;public int save(){return 0;}public void translate(float x,float y){}public void scale(float x,float y){}public void drawPath(Path p,Paint b){paths++;}public void drawArc(float a,float b,float c,float d,float e,float f,boolean g,Paint p){arcs++;}public void restoreToCount(int s){}}',
'com/ltpoxcos/Config.java':'package com.ltpoxcos;public class Config {static boolean enabled;static java.util.List<Runnable> listeners=new java.util.ArrayList<>();static boolean aod(String k){return enabled;}static void listen(Runnable r){listeners.add(r);}}',
'com/ltpoxcos/AodAccess.java':'package com.ltpoxcos;public class AodAccess {static boolean asleep;static int showing;static boolean asleep(android.content.Context c){return asleep;}static int showing(android.content.Context c){return showing;}}',
'com/ltpoxcos/AodPolicy.java':'package com.ltpoxcos;final class AodPolicy {static String binding;static void recordFeatureBinding(String feature,String result){binding=feature+"="+result;}}',
'com/ltpoxcos/xp/XC_MethodHook.java':'package com.ltpoxcos.xp;public class XC_MethodHook {protected void afterHookedMethod(MethodHookParam p){}public static class Unhook {}public static class MethodHookParam {public Object thisObject;}}',
'com/ltpoxcos/xp/XposedBridge.java':'package com.ltpoxcos.xp;public class XposedBridge {public static XC_MethodHook.Unhook hookMethod(java.lang.reflect.Method m,XC_MethodHook h){return new XC_MethodHook.Unhook();}}',
'com/android/systemui/shade/NotificationShadeWindowView.java':'package com.android.systemui.shade;public class NotificationShadeWindowView extends android.widget.FrameLayout {public NotificationShadeWindowView(android.content.Context c){super(c);}public void onAttachedToWindow(){}}',
'com/ltpoxcos/WidgetsTest.java':'''package com.ltpoxcos;
import android.content.*;import android.widget.*;import android.view.*;import android.graphics.*;import android.graphics.drawable.*;
public class WidgetsTest {
 static int checks;static void yes(boolean b){checks++;if(!b)throw new AssertionError("widget "+checks);}
 public static class Preference {public Drawable mJumpRes;public int changes;public void setJump(Drawable d){mJumpRes=d;changes++;}}
 public static void main(String[] args)throws Exception{
  Context c=new Context();Preference pref=new Preference();ToolbarIcon old=new ToolbarIcon(0);pref.mJumpRes=old;MenuIndicator.apply(pref,c);yes(pref.mJumpRes!=old);yes(pref.changes==1);yes(pref.mJumpRes.getIntrinsicWidth()==60);MenuIndicator.apply(pref,c);yes(pref.changes==1);Canvas canvas=new Canvas();pref.mJumpRes.draw(canvas);yes(canvas.paths==1);MenuIndicator.restore(pref);yes(pref.mJumpRes==old);MenuIndicator.restore(pref);yes(pref.changes==2);ToolbarIcon icon=new ToolbarIcon(0);icon.draw(canvas);yes(canvas.arcs==2&&canvas.paths==2);
  System.out.println("PASS "+checks+" native jump-slot restoration and toolbar icon assertions");
 }
}'''
}
for name,text in f.items():p=src/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text,encoding='utf-8')
out.mkdir(parents=True,exist_ok=True)
actual=[r/'module/src/com/ltpoxcos'/name for name in ['ui/MenuIndicator.java','ui/ToolbarIcon.java']]
subprocess.run(['javac','--release','11','-encoding','UTF-8','-cp',str(sdk.resolve()),'-d',str(out),*[str(p) for p in src.rglob('*.java')],*[str(p) for p in actual]],check=True)
subprocess.run(['java','-cp',str(out),'com.ltpoxcos.WidgetsTest'],check=True)
