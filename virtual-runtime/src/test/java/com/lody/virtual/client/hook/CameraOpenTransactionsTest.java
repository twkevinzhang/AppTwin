package com.lody.virtual.client.hook;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CameraOpenTransactionsTest {
    static class StubApi34 {
        static final int TRANSACTION_getNumberOfCameras = 1;
        static final int TRANSACTION_connect = 3;
        static final int TRANSACTION_connectDevice = 4;
        static final int TRANSACTION_addListener = 5;
        static final int TRANSACTION_getCameraVendorTagDescriptor = 12;
        static final int TRANSACTION_setTorchMode = 17;
    }

    static class StubShifted {
        static final int TRANSACTION_addListener = 2;
        static final int TRANSACTION_connect = 9;
        static final int TRANSACTION_connectLegacy = 11;
    }

    static class StubWithoutConnect {
        static final int TRANSACTION_addListener = 5;
    }

    @Test
    public void gatesOnlyOpeningCalls() {
        assertArrayEquals(new int[] {3, 4, 17}, CameraOpenTransactions.resolve(StubApi34.class));
    }

    @Test
    public void followsCodesAcrossReleases() {
        assertArrayEquals(new int[] {9, 11}, CameraOpenTransactions.resolve(StubShifted.class));
    }

    @Test
    public void failsClosedWhenConnectIsUnknown() {
        assertNull(CameraOpenTransactions.resolve(StubWithoutConnect.class));
    }
}
