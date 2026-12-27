package com.ltpoxcos;

import android.graphics.Region;
import java.lang.reflect.Method;
import java.util.function.Supplier;

/* JADX INFO: loaded from: classes.dex */
final class ImeTouch {
    private static Method getRegion;
    private static final ThreadLocal<Region> scratch = ThreadLocal.withInitial(Region::new);
    private static Class<?> windowType;
    private volatile Region area;

    ImeTouch() {
    }

    void capture(Object obj) {
        if (obj != null) {
            try {
                if (windowType != obj.getClass()) {
                    Class<?> superclass = obj.getClass();
                    windowType = superclass;
                    getRegion = null;
                    while (superclass != null) {
                        try {
                            Method declaredMethod = superclass.getDeclaredMethod("getTouchableRegion", Region.class);
                            declaredMethod.setAccessible(true);
                            getRegion = declaredMethod;
                            break;
                        } catch (NoSuchMethodException unused) {
                            superclass = superclass.getSuperclass();
                        }
                    }
                }
                if (getRegion == null) {
                    this.area = null;
                    return;
                }
                Region region = scratch.get();
                region.setEmpty();
                getRegion.invoke(obj, region);
                if (!region.isEmpty()) {
                    if (this.area == null || !region.equals(this.area)) {
                        this.area = new Region(region);
                        return;
                    }
                    return;
                }
            } catch (Throwable unused2) {
            }
        }
        this.area = null;
    }

    Boolean outside(float f, float f2) {
        Region region = this.area;
        if (region == null || !Float.isFinite(f) || !Float.isFinite(f2) || f < 0.0f || f2 < 0.0f) {
            return null;
        }
        return Boolean.valueOf(!region.contains((int) f, (int) f2));
    }
}
