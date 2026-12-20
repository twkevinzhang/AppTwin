package com.lody.virtual.client;

import android.os.Binder;
import android.os.Build;
import android.os.Process;

import com.lody.virtual.client.core.VirtualCore;
import com.lody.virtual.client.env.VirtualRuntime;
import com.lody.virtual.client.ipc.VActivityManager;
import com.lody.virtual.client.natives.NativeMethods;
import com.lody.virtual.helper.compat.BuildCompat;
import com.lody.virtual.helper.utils.DeviceUtil;
import com.lody.virtual.helper.utils.VLog;
import com.lody.virtual.os.VUserHandle;
import com.lody.virtual.remote.InstalledAppInfo;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * VirtualApp Native Project
 */
public class NativeEngine {
    private static final String TAG = NativeEngine.class.getSimpleName();

    private static final String VESCAPE = "/6decacfa7aad11e8a718985aebe4663a";

    private static Map<String, InstalledAppInfo> sDexOverrideMap;

    private static boolean sFlag = false;

    private static final String LIB_NAME = "va++";

    static {
        try {
            android.util.Log.i("AppTwinStartup", "native-load-begin");
            System.loadLibrary(LIB_NAME);
            android.util.Log.i("AppTwinStartup", "native-load-complete");
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
    }

    static {
        android.util.Log.i("AppTwinStartup", "native-methods-begin");
        NativeMethods.init();
        android.util.Log.i("AppTwinStartup", "native-methods-complete");
    }


    public static void startDexOverride() {
        List<InstalledAppInfo> installedAppInfos = VirtualCore.get().getInstalledApps(0);
        sDexOverrideMap = new HashMap<>(installedAppInfos.size());
        for (InstalledAppInfo info : installedAppInfos) {
            try {
                sDexOverrideMap.put(new File(info.apkPath).getCanonicalPath(), info);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public static String getRedirectedPath(String redirectPath) {
        try {
            return nativeGetRedirectedPath(redirectPath);
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
        return redirectPath;
    }

    public static String resverseRedirectedPath(String origPath) {
        try {
            return nativeReverseRedirectedPath(origPath);
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
        return origPath;
    }

    public static void redirectDirectory(String origPath, String newPath) {
        if (!origPath.endsWith("/")) {
            origPath = origPath + "/";
        }
        if (!newPath.endsWith("/")) {
            newPath = newPath + "/";
        }
        try {
            nativeIORedirect(origPath, newPath);
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
    }

    public static String getEscapePath(String path) {
        if (path == null) {
            return null;
        }
        File file = new File(path);
        if (file.exists()) {
            return file.getAbsolutePath();
        }
        return new File(VESCAPE, path).getAbsolutePath();
    }

    public static void redirectFile(String origPath, String newPath) {
        if (origPath.endsWith("/")) {
            origPath = origPath.substring(0, origPath.length() - 1);
        }
        if (newPath.endsWith("/")) {
            newPath = newPath.substring(0, newPath.length() - 1);
        }

        try {
            nativeIORedirect(origPath, newPath);
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
    }

    /** Registers the directional boundary before exposing a real shared directory. */
    public static boolean sharedMediaAccess(String path, boolean readAllowed, boolean writeAllowed) {
        if (path == null || !path.startsWith("/") || (!readAllowed && !writeAllowed)) return false;
        if (!path.endsWith("/")) path += "/";
        try {
            return nativeIOSharedMediaAccess(path, readAllowed, writeAllowed);
        } catch (Throwable unavailable) {
            // Failed registration must never create an unrestricted native whitelist.
            return false;
        }
    }

    private static native boolean nativeIOSharedMediaAccess(String path, boolean readAllowed,
                                                           boolean writeAllowed);

    public static void whitelist(String path, boolean directory) {
        if (directory && !path.endsWith("/")) {
            path = path + "/";
        } else if (!directory && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        try {
            nativeIOWhitelist(path);
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
    }

    public static void forbid(String path) {
        if (!path.endsWith("/")) {
            path = path + "/";
        }
        try {
            nativeIOForbid(path);
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
        }
    }

    public static boolean enableIORedirect(String guestProcessName) {
        try {
            String soPath = VirtualCore.get().getContext().getApplicationInfo().nativeLibraryDir + File.separator + "lib" + LIB_NAME + ".so";
            if (!new File(soPath).exists()) {
                throw new RuntimeException("io redirect failed.");
            }
            redirectDirectory(VESCAPE, "/");
            if (!nativeEnableIORedirect(soPath, VirtualCore.get().getHostPkg(), guestProcessName,
                    Build.VERSION.SDK_INT, BuildCompat.getPreviewSDKInt())) return false;
            VLog.i(TAG, "proc-maps-sanitizer host=%s remainingLeaks=%d",
                    VirtualCore.get().getHostPkg(), nativeCountProcMapsLeaksForProbe());
            return true;
        } catch (Throwable e) {
            VLog.e(TAG, VLog.getStackTraceString(e));
            return false;
        }
    }

    static void launchEngine() {
        if (sFlag) {
            return;
        }
        Method[] methods = {NativeMethods.gOpenDexFileNative, NativeMethods.gCameraNativeSetup, NativeMethods.gAudioRecordNativeCheckPermission};
        try {
            nativeLaunchEngine(methods, VirtualCore.get().getHostPkg(), VirtualRuntime.isArt(), Build.VERSION.SDK_INT, NativeMethods.gCameraMethodType);
        } catch (Throwable e) {
            throw new IllegalStateException("Unable to establish guest native permission boundary", e);
        }
        sFlag = true;
    }

    public static void onKillProcess(int pid, int signal) {
        VLog.e(TAG, "killProcess: pid = %d, signal = %d.", pid, signal);
        if (pid == android.os.Process.myPid()) {
            VLog.e(TAG, VLog.getStackTraceString(new Throwable()));
        }
    }

    /** Called before native camera/audio identity is rewritten to the host. */
    public static boolean onCheckGuestPermission(String permission) {
        boolean granted = com.lody.virtual.client.hook.GuestPermissionPolicy.isGranted(permission);
        com.lody.virtual.helper.compat.LinePermissionDiagnostics.record("native", permission,
                granted ? android.content.pm.PackageManager.PERMISSION_GRANTED
                        : android.content.pm.PackageManager.PERMISSION_DENIED);
        return granted;
    }

    /** Called once by the native Binder gate; null makes it block every camera service call. */
    public static int[] onResolveCameraOpenTransactions() {
        return com.lody.virtual.client.hook.CameraOpenTransactions.resolve();
    }

    public static int onGetCallingUid(int originUid) {
        int callingPid = Binder.getCallingPid();
        if (callingPid == Process.myPid()) {
            return VClientImpl.get().getBaseVUid();
        }
        if (callingPid == VirtualCore.get().getSystemPid()) {
            return Process.SYSTEM_UID;
        }
        int vuid = VActivityManager.get().getUidByPid(callingPid);
        if (vuid != -1) {
            return VUserHandle.getAppId(vuid);
        }
        VLog.w(TAG, String.format("Unknown uid: %s", callingPid));
        return VClientImpl.get().getBaseVUid();
    }

    public static void onOpenDexFileNative(String[] params) {
        String dexOrJarPath = params[0];
        String outputPath = params[1];
        VLog.d(TAG, "DexOrJarPath = %s, OutputPath = %s.", dexOrJarPath, outputPath);
        try {
            String canonical = new File(dexOrJarPath).getCanonicalPath();
            InstalledAppInfo info = sDexOverrideMap.get(canonical);
            if (info != null && !info.dependSystem || info != null && DeviceUtil.isMeizuBelowN() && params[1] == null) {
                outputPath = info.getOdexFile().getPath();
                params[1] = outputPath;
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }


    private static native void nativeLaunchEngine(Object[] method, String hostPackageName, boolean isArt, int apiLevel, int cameraMethodType);

    private static native void nativeMark();

    private static native String nativeReverseRedirectedPath(String redirectedPath);

    private static native String nativeGetRedirectedPath(String orgPath);

    private static native void nativeIORedirect(String origPath, String newPath);

    private static native void nativeIOWhitelist(String path);

    private static native void nativeIOForbid(String path);

    private static native boolean nativeEnableIORedirect(String selfSoPath, String hostPackageName,
                                                       String guestProcessName, int apiLevel,
                                                       int previewApiLevel);

    private static native void nativeConfigureUidOverride(int uidOverride);

    public static int nativeTcpState(java.io.FileDescriptor descriptor) {
        return nativeReadTcpState(descriptor);
    }

    // fbjni's raw jobject maps to java.lang.Object, not java.io.FileDescriptor.
    private static native int nativeReadTcpState(Object descriptor);

    private static native int nativeReadUidForProbe();

    private static native int nativeCountProcMapsLeaksForProbe();

    public static void configureUidOverride(int uidOverride) {
        nativeConfigureUidOverride(uidOverride);
    }

    public static int readUidForProbe() {
        return nativeReadUidForProbe();
    }

    public static native void disableJit(int apiLevel);

    public static int onGetUid(int uid) {
        return VClientImpl.get().getBaseReportedUid(uid);
    }
}
