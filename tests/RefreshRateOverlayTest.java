package com.ltpoxcos;

import java.io.IOException;

public final class RefreshRateOverlayTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        check(RefreshRateOverlay.parseEnabledState("Result: Parcel(00000000 00000001 '........')"));
        check(!RefreshRateOverlay.parseEnabledState("Result: Parcel(00000000 00000000 '........')"));
        expectInvalid("");
        expectInvalid("Result: Parcel()");
        expectInvalid("Result: Parcel(00000000 00000002)");
        OverlaySwitchState s = new OverlaySwitchState();
        check(s.needsRead() && !s.visible() && !s.interactive());
        long first = s.beginRead();
        check(!s.needsRead() && !s.visible() && !s.interactive());
        check(s.finishRead(first, true) && s.visible() && s.checked() && s.interactive());
        // Reopening Monitoring or returning from a permission dialog needs no new read.
        check(!s.needsRead());
        s.invalidate();
        check(s.needsRead() && s.checked() && !s.interactive());
        long second = s.beginRead();
        s.invalidate(); // Activity left again while the old query was pending.
        check(!s.finishRead(second, false) && s.needsRead() && s.checked());
        check(s.finishRead(s.beginRead(), false) && !s.checked() && s.interactive());
        long write = s.beginWrite(true);
        check(s.checked() && !s.interactive() && !s.needsRead());
        check(s.finishWrite(write, false) && !s.checked() && s.interactive());
        check(s.finishWrite(s.beginWrite(true), true) && s.checked() && s.interactive());
        s.invalidate();
        check(s.finishRead(s.beginRead(), null) && s.checked() && s.interactive());
        OverlaySwitchState.Presentation presentation = new OverlaySwitchState.Presentation();
        check(presentation.remaining(true, 0) == 0); // known state: no delay
        check(presentation.remaining(false, 10) == -1);
        check(presentation.remaining(false, 30) == -1); // repeated callbacks don't extend the hold
        check(presentation.remaining(true, 60) == 250); // quick read
        check(presentation.remaining(true, 309) == 1);
        check(presentation.remaining(true, 310) == 0);
        check(presentation.remaining(true, 311) == 0);
        check(presentation.remaining(false, 400) == -1);
        check(presentation.remaining(true, 800) == 0); // slow read: no extra delay
        check(presentation.remaining(false, 900) == -1);
        presentation.reset(); // tab changes: cancel pending reveal
        check(presentation.remaining(true, 901) == 0);
        check(presentation.remaining(false, 902) == -1);
        check(presentation.remaining(true, 903) == 299);
        System.out.println("PASS " + checks + " SurfaceFlinger response and overlay switch lifecycle assertions");
    }

    private static void check(boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("refresh-rate overlay response check " + checks);
    }

    private static void expectInvalid(String response) throws Exception {
        try {
            RefreshRateOverlay.parseEnabledState(response);
            throw new AssertionError("Invalid SurfaceFlinger response was accepted");
        } catch (IOException expected) {
            checks++;
        }
    }

    private RefreshRateOverlayTest() {}
}
