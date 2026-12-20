package com.lody.virtual.client.hook;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Transaction codes of ICameraService calls that open or drive camera hardware. Codes shift
 * between Android releases, so they are read by name from the platform's own generated Stub.
 * Read-only queries (vendor tags, availability listeners, characteristics) must stay reachable.
 */
public final class CameraOpenTransactions {
    private static final String STUB = "android.hardware.ICameraService$Stub";
    private static final String PREFIX = "TRANSACTION_";
    private static final String[] GATED = {
            "connect", "connectDevice", "connectLegacy", "connectPro",
            "setTorchMode", "turnOnTorchWithStrengthLevel", "warmUp", "injectCamera"
    };

    private CameraOpenTransactions() {}

    /** Codes to gate, or null when the platform Stub is unreadable (caller must fail closed). */
    public static int[] resolve() {
        try {
            return resolve(Class.forName(STUB));
        } catch (Throwable e) {
            return null;
        }
    }

    static int[] resolve(Class<?> stub) {
        List<Integer> codes = new ArrayList<>();
        boolean sawConnect = false;
        for (String name : GATED) {
            try {
                Field field = stub.getDeclaredField(PREFIX + name);
                field.setAccessible(true);
                codes.add(field.getInt(null));
                if (name.equals("connect")) sawConnect = true;
            } catch (NoSuchFieldException absent) {
                // Not present on this release.
            } catch (Throwable unreadable) {
                return null;
            }
        }
        if (!sawConnect) return null;
        int[] result = new int[codes.size()];
        for (int i = 0; i < result.length; i++) result[i] = codes.get(i);
        return result;
    }
}
