package com.ltpoxcos;

import android.os.SystemClock;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;

/* JADX INFO: loaded from: classes.dex */
final class UnlockPower {
    private Method acquire;
    private int animation;
    private Method boost;
    private Method clearScene;
    private Constructor<?> event;
    private int interaction;
    private Object osense;
    private Object powerService;
    private Method release;
    private Constructor<?> scene;
    private Method setScene;
    private Object uah;
    private long graphics = -1;
    private long fallback = -1;

    UnlockPower() {
    }

    void bind(ClassLoader classLoader) {
        try {
            Class<?> cls = Class.forName("com.oplus.uah.UAHResClient", false, classLoader);
            Class<?> cls2 = Class.forName("com.oplus.uah.info.UAHEventRequest", false, classLoader);
            this.event = cls2.getConstructor(Integer.TYPE, String.class, Integer.TYPE, ArrayList.class);
            this.acquire = cls.getMethod("acquireEvent", cls2);
            this.release = cls.getMethod("release", Integer.TYPE);
            this.uah = cls.getMethod("get", Class.class).invoke(null, UnlockPower.class);
        } catch (Throwable unused) {
            this.uah = null;
        }
        try {
            Class<?> cls3 = Class.forName("com.oplus.osense.OsenseResClient", false, classLoader);
            Class<?> cls4 = Class.forName("com.oplus.osense.info.OsenseSaRequest", false, classLoader);
            this.scene = cls4.getConstructor(String.class, String.class, Integer.TYPE);
            this.setScene = cls3.getMethod("osenseSetSceneAction", cls4);
            this.clearScene = cls3.getMethod("osenseClrSceneAction", Long.TYPE);
            this.osense = cls3.getMethod("get", Class.class).invoke(null, UnlockPower.class);
        } catch (Throwable unused2) {
            this.osense = null;
        }
        try {
            Class<?> cls5 = Class.forName("com.android.server.LocalServices", false, classLoader);
            Class<?> cls6 = Class.forName("android.os.PowerManagerInternal", false, classLoader);
            this.interaction = Class.forName("android.hardware.power.Boost", false, classLoader).getField("INTERACTION").getInt(null);
            this.boost = cls6.getMethod("setPowerBoost", Integer.TYPE, Integer.TYPE);
            this.powerService = cls5.getMethod("getService", Class.class).invoke(null, cls6);
        } catch (Throwable unused3) {
            this.powerService = null;
        }
    }

    private int remaining(long j) {
        return (int) Math.max(0L, Math.min(1750L, j - SystemClock.elapsedRealtime()));
    }

    private long requestScene(String str, long j) {
        try {
            int iRemaining = remaining(j);
            Object obj = this.osense;
            if (obj == null || iRemaining <= 0) {
                return -1L;
            }
            return ((Long) this.setScene.invoke(obj, this.scene.newInstance("", str, Integer.valueOf(iRemaining)))).longValue();
        } catch (Throwable unused) {
            return -1L;
        }
    }

    String request(long j) {
        String str;
        try {
            int iRemaining = remaining(j);
            Object obj = this.uah;
            if (obj != null && iRemaining > 0) {
                this.animation = ((Integer) this.acquire.invoke(obj, this.event.newInstance(432, "systemui_ripple", Integer.valueOf(iRemaining), null))).intValue();
            }
        } catch (Throwable unused) {
            this.animation = 0;
        }
        if (this.animation <= 0) {
            this.fallback = requestScene("OSENSE_ACTION_UNLOCK_BOOST", j);
        }
        this.graphics = requestScene("OSENSE_ACTION_SYSTEM_UI_SWIPE", j);
        int i = this.animation;
        if (i > 0) {
            str = "UAH";
        } else {
            str = this.fallback >= 0 ? "OSense" : "No unlock hint";
        }
        if (i <= 0 && this.fallback < 0 && this.powerService != null) {
            try {
                int iMin = Math.min(400, remaining(j));
                if (iMin > 0) {
                    this.boost.invoke(this.powerService, Integer.valueOf(this.interaction), Integer.valueOf(iMin));
                    str = "Android interaction";
                }
            } catch (Throwable unused2) {
            }
        }
        return str.concat(this.graphics >= 0 ? " + graphics" : " / graphics unavailable");
    }

    void release() {
        int i = this.animation;
        this.animation = 0;
        if (i > 0) {
            try {
                this.release.invoke(this.uah, Integer.valueOf(i));
            } catch (Throwable unused) {
            }
        }
        long j = this.graphics;
        long j2 = this.fallback;
        this.fallback = -1L;
        this.graphics = -1L;
        if (j >= 0) {
            try {
                this.clearScene.invoke(this.osense, Long.valueOf(j));
            } catch (Throwable unused2) {
            }
        }
        if (j2 < 0 || j2 == j) {
            return;
        }
        try {
            this.clearScene.invoke(this.osense, Long.valueOf(j2));
        } catch (Throwable unused3) {
        }
    }
}
