package com.ltpoxcos;

/* JADX INFO: loaded from: classes.dex */
final class OpTransition {
    private static final long HANDOFF_MS = 450;
    private static final long RELEASE_WINDOW_MS = 240;
    private boolean armed;
    private final boolean c86;
    private long contactUntil;
    private boolean fingerprint;
    private long handoffDeadline;
    private boolean observed;
    private boolean otherProtection;
    private boolean protectedScene;
    private long releaseDeadline;

    OpTransition() {
        this(false);
    }

    OpTransition(boolean z) {
        this.protectedScene = true;
        this.c86 = z;
    }

    synchronized boolean contact(long j) {
        return this.c86 && this.observed && !this.otherProtection && this.contactUntil > j;
    }

    synchronized void cancelContact() {
        this.contactUntil = 0L;
    }

    synchronized boolean observe(boolean z, boolean z2, boolean z3, boolean z4, long j) {
        boolean z5 = !this.observed || this.fingerprint != z2 || this.protectedScene != (z3 || z2);
        boolean z6 = true;
        try {
            if (!z) {
                boolean z7 = this.observed || this.fingerprint || this.armed || this.releaseDeadline != 0 || this.handoffDeadline != 0;
                this.observed = false;
                this.fingerprint = false;
                this.armed = false;
                this.protectedScene = true;
                this.contactUntil = 0L;
                this.handoffDeadline = 0L;
                this.releaseDeadline = 0L;
                return z7;
            }
            if (this.observed && this.fingerprint == z2) {
                z5 = this.protectedScene != (z3 || z2);
            }
            if (this.c86) {
                boolean z8 = z5 | (this.otherProtection != z3);
                this.otherProtection = z3;
                if (z3) this.contactUntil = 0L;
                if (z2 && !this.fingerprint && !z3) {
                    this.contactUntil = j + 1500;
                }
                this.observed = true;
                this.fingerprint = z2;
                if (!z3 && !z2) {
                    z6 = false;
                }
                this.protectedScene = z6;
                return z8;
            }
            this.observed = true;
            if (!z3 && !z2) {
                z6 = false;
            }
            this.protectedScene = z6;
            if (z2 && !this.fingerprint) {
                this.armed = z4;
                this.handoffDeadline = 0L;
                this.releaseDeadline = 0L;
            } else if (!z2 && this.fingerprint) {
                this.releaseDeadline = this.armed ? j + RELEASE_WINDOW_MS : 0L;
                this.armed = false;
            }
            this.fingerprint = z2;
            if (z6) {
                this.handoffDeadline = 0L;
            }
            return z5;
        } catch (Throwable th) {
            throw th;
        }
    }

    synchronized boolean active(boolean z, long j) {
        if (this.c86) {
            return z && contact(j);
        }
        if (this.protectedScene) {
            return false;
        }
        if (z) {
            long j2 = this.releaseDeadline;
            if (j2 > 0 && j <= j2) {
                this.releaseDeadline = 0L;
                this.handoffDeadline = HANDOFF_MS + j;
            }
        }
        if (!z) {
            this.handoffDeadline = 0L;
        }
        if (j > this.releaseDeadline) {
            this.releaseDeadline = 0L;
        }
        return this.handoffDeadline > j;
    }

    synchronized long remaining(long j) {
        if (this.c86) {
            return Math.max(0L, this.contactUntil - j);
        }
        return Math.max(0L, Math.max(this.releaseDeadline, this.handoffDeadline) - j);
    }

    synchronized boolean pending(long j) {
        if (this.c86) {
            return contact(j);
        }
        return !this.protectedScene && this.releaseDeadline > j;
    }

    synchronized boolean isActive(long j) {
        if (this.c86) {
            return contact(j);
        }
        return !this.protectedScene && this.handoffDeadline > j;
    }

    synchronized boolean unrestricted() {
        return !this.protectedScene;
    }

    synchronized boolean allowExit() {
        return this.c86 && this.observed && !this.otherProtection;
    }

    synchronized String status(long j) {
        if (!this.observed) {
            return "unknown";
        }
        if (this.fingerprint) {
            return "fingerprint";
        }
        if (this.protectedScene) {
            return "protected";
        }
        if (this.c86) {
            return contact(j) ? "handoff" : "ready";
        }
        if (this.handoffDeadline > j) {
            return "handoff";
        }
        return this.releaseDeadline > j ? "pending" : "ready";
    }
}
