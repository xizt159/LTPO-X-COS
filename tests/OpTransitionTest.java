package com.ltpoxcos;
public class OpTransitionTest {
  static int n;
  static void check(boolean b) { n++; if (!b) throw new AssertionError(n); }
  public static void main(String[] args) {
    OpTransition c = new OpTransition(true);
    check(!c.contact(0)); check(c.observe(true,true,false,true,100));
    check(c.contact(100)); check(c.active(true,1599)); check(!c.active(true,1600));
    c.observe(true,true,true,true,200); check(!c.contact(200));
    c.observe(false,false,true,false,300); check(!c.contact(300));
    OpTransition old = new OpTransition(false);
    old.observe(true,true,false,true,100); old.observe(true,false,false,false,200);
    check(old.pending(201)); check(old.active(true,210)); check(!old.active(true,660));
    check(FirmwareCompatibility.dynamicFrameBuild("CPH2745","CPH2745_17.0.2.301",37));
    check(!FirmwareCompatibility.dynamicFrameBuild("CPH2745","CPH2745_17.0.2.302",37));
    check(!FirmwareCompatibility.dynamicFrameBuild("other","CPH2745_17.0.2.301",37));
    check(DynamicFrameAdapterOplus.supportedRate(165)); check(!DynamicFrameAdapterOplus.supportedRate(144));
    System.out.println("PASS " + n + " transition and firmware guard assertions");
  }
}
