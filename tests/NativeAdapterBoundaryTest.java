package com.ltpoxcos;

import android.util.SparseArray;
import com.ltpoxcos.xp.XC_MethodHook;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

/** Direct tests for native translation and exact binding, in addition to production callbacks. */
public final class NativeAdapterBoundaryTest {
  private static int n;
  private static void yes(boolean condition, String reason) {
    n++;
    if (!condition) throw new AssertionError(reason);
  }

  static class FloatRange { private float max; final float min = 30; FloatRange(float max) { this.max=max; } }
  static final class InheritedRange extends FloatRange { InheritedRange(float max) { super(max); } }
  static final class BoxedFloatRange { private Float max = 165f; }
  static final class DoubleRange { private double max = 165; }
  static final class BoxedDoubleRange { private Double max = 165d; }
  static final class UnsupportedRange { private String max = "165"; }
  static final class Ranges {
    final Object physical, render;
    Ranges(Object physical, Object render) { this.physical=physical; this.render=render; }
  }
  static final class Specs {
    final Ranges primary, appRequest;
    Specs(Ranges primary, Ranges appRequest) { this.primary=primary; this.appRequest=appRequest; }
  }
  private static void resolvedRanges() throws Exception {
    for (float limit : new float[]{60,90,120,144}) {
      InheritedRange physical = new InheritedRange(165);
      BoxedFloatRange render = new BoxedFloatRange();
      DoubleRange appPhysical = new DoubleRange();
      BoxedDoubleRange appRender = new BoxedDoubleRange();
      DisplayVoteAdapterAndroid.clampResolvedRanges(new Specs(new Ranges(physical,render),
          new Ranges(appPhysical,appRender)),limit);
      yes(((FloatRange)physical).max==limit && physical.min==30, "inherited max, minimum untouched");
      yes(render.max==limit, "boxed float");
      yes(appPhysical.max==limit && appRender.max==limit, "double/boxed double");
      FloatRange low = new FloatRange(30);
      DisplayVoteAdapterAndroid.clampResolvedRanges(new Specs(new Ranges(low,low),null),limit);
      yes(low.max==30,"no raising; optional app request");
    }
    for (Object bad : new Object[]{null,new Object(),new UnsupportedRange()}) {
      try {
        DisplayVoteAdapterAndroid.clampResolvedRanges(
            new Specs(new Ranges(bad,new FloatRange(165)),null),120);
        throw new AssertionError("unknown range not rejected");
      } catch (IllegalStateException expected) { n++; }
    }
  }

  static final class Vote { final float min,max; Vote(float min,float max){this.min=min;this.max=max;} }
  static final class Combined {
    final List<Object> votes;
    Combined(List<Object> votes){this.votes=votes;}
  }
  public static Vote physical(float min,float max){return new Vote(min,max);}
  public static Vote render(float min,float max){return new Vote(min,max);}
  public static Vote failing(float min,float max){throw new IllegalStateException();}
  private static Method factory(String name) throws Exception {
    return NativeAdapterBoundaryTest.class.getDeclaredMethod(name,float.class,float.class);
  }
  private static void ceiling() throws Exception {
    SparseArray<Object> original = new SparseArray<>();
    Object old = new Object(), safety = new Object();
    original.put(10,old);original.put(21,safety);
    Constructor<?> ctor = Combined.class.getDeclaredConstructor(List.class);
    ctor.setAccessible(true);
    SparseArray<Object> copy=original.clone();
    DisplayVoteAdapterAndroid.addCeiling(copy,10,120,90,factory("physical"),factory("render"),ctor);
    Combined result=(Combined)copy.get(10);
    yes(result.votes.size()==3 && result.votes.get(0)==old,"native vote preserved in combination");
    Vote physical=(Vote)result.votes.get(1),render=(Vote)result.votes.get(2);
    yes(physical.min==0 && Math.abs(physical.max-120.01f)<0.001f,"physical ceiling");
    yes(render.min==0 && Math.abs(render.max-90.01f)<0.001f,"render ceiling");
    yes(original.get(10)==old && copy.get(21)==safety && original.get(21)==safety,"original and safety untouched");
    copy=original.clone();
    try {
      DisplayVoteAdapterAndroid.addCeiling(copy,10,120,90,factory("physical"),factory("failing"),ctor);
      throw new AssertionError("factory failure not propagated");
    } catch (java.lang.reflect.InvocationTargetException expected) {
      yes(copy.get(10)==old && copy.get(21)==safety,"failed construction leaves copy unchanged");
    }
  }

  public static final class HookTarget { public boolean known(int v){return true;} }
  private static void exactHook() {
    ClassLoader cl=NativeAdapterBoundaryTest.class.getClassLoader();
    String type=HookTarget.class.getName();
    XC_MethodHook cb=new XC_MethodHook(){};
    yes("ClassNotFoundException".equals(AodHookAdapterOplus.install(cl,"no.such.class","known",
        boolean.class,new Class<?>[]{int.class},cb)),"missing class");
    yes("NoSuchMethodException".equals(AodHookAdapterOplus.install(cl,type,"known",
        boolean.class,new Class<?>[]{long.class},cb)),"wrong argument");
    yes("return-type-boolean".equals(AodHookAdapterOplus.install(cl,type,"known",
        void.class,new Class<?>[]{int.class},cb)),"wrong result");
    yes(AodHookAdapterOplus.install(cl,type,"known",boolean.class,new Class<?>[]{int.class},cb)==null,
        "exact signature");
  }

  public static void main(String[] args) throws Exception {
    resolvedRanges(); ceiling(); exactHook();
    System.out.println("PASS "+n+" native range / vote construction / exact hook assertions");
  }
}
