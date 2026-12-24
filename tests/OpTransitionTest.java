package com.ltpoxcos;

public class OpTransitionTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) {
    OpTransition state = new OpTransition();
    check(!state.unrestricted());
    check(!state.active(true, 0));
    check(state.observe(true, true, false, true, 10));
    check(!state.active(true, 11));
    check(state.observe(true, false, false, true, 20));
    check(!state.active(false, 30));
    check(state.active(true, 40));
    check(state.active(true, 489));
    check(!state.active(true, 490));

    check(state.observe(true, true, false, true, 500));
    check(state.observe(true, false, true, true, 510));
    check(!state.pending(510));
    check(!state.active(true, 520));
    check(state.observe(true, false, false, false, 530));
    check(state.pending(530));
    check(state.active(true, 530));
    check(state.observe(true, false, true, false, 531));
    check(!state.active(true, 532));

    state.observe(true, true, false, true, 600);
    state.observe(true, false, false, true, 610);
    check(!state.active(true, 851));
    state.observe(true, true, false, false, 900);
    state.observe(true, false, false, false, 910);
    check(!state.active(true, 911));
    state.observe(true, true, false, true, 1000);
    state.observe(true, false, false, true, 1010);
    state.observe(false, false, false, false, 1011);
    check(!state.active(true, 1012) && !state.unrestricted());
    System.out.println("PASS guarded fingerprint handoff assertions");
  }
}
