package com.fgcam;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AndroidAppHelper;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.InputConfiguration;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.media.ImageReader;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

@SuppressWarnings("deprecation")
public class HookMain implements IXposedHookLoadPackage {
    public static volatile Surface mSurface;
    public static SurfaceTexture previewSurfaceTexture;
    public static MediaPlayer c1MediaPlayer;
    public static SurfaceTexture c1FakeSurfaceTexture;
    public static Camera c1PreviewCamera;

    public static Camera c1FrameCallbackCamera;
    public static Camera c1StartCamera;
    public static final Object frameLock = new Object();
    public static volatile byte[] latestNv21Frame;
    public static volatile byte[] input;
    public static int previewHeight;
    public static int previewWidth;
    public static boolean audioPlaying;
    public static boolean previewTextureHookSkip;
    public static VideoToFrames c1FrameDecoder;
    public static VideoToFrames c2ReaderDecoder;
    public static VideoToFrames c2ReaderDecoder1;
    public static SurfaceTexture c1FakeSurfaceTexturePeer;
    public static Surface c1FakeSurface;
    public static SurfaceHolder c1PreviewHolder;
    public static MediaPlayer c1HolderPlayer;
    public static Camera c1HolderCamera;
    public int imageReaderFormat = 0;
    public static boolean firstBuild = true;

    public static int photoHeight;
    public static int photoWidth;
    public static Class c1PreviewCallbackClass;

    public static String videoPath = publicCamera1Dir();

    public static Surface c2PreviewSurface;
    public static Surface c2PreviewSurface2;
    public static Surface c2ReaderSurface;
    public static Surface c2ReaderSurface2;
    public static volatile MediaPlayer c2PreviewPlayer;
    public static volatile MediaPlayer c2PreviewPlayer2;
    public static Surface c2VirtualSurface;
    public static SurfaceTexture c2VirtualSurfaceTexture;
    public boolean needRecreate;
    public static CameraDevice.StateCallback c2StateCallback;
    public static CaptureRequest.Builder c2RequestBuilder;
    public static SessionConfiguration fakeSessionConfiguration;
    public static SessionConfiguration originalSessionConfiguration;
    public static OutputConfiguration fakeOutputConfiguration;
    public boolean need_to_show_toast = true;

    public int readerRequestedWidth = 1280;
    public int readerRequestedHeight = 720;

    public static Class c2StateCallbackClass;
    private volatile Context appContext;

    private static final String PROVIDER_AUTHORITY = "com.fgcam.files";
    private static final Uri PROVIDER_URI = Uri.parse("content://" + PROVIDER_AUTHORITY);
    private static final String TAG = "【FG CAM】";
    private static final String MODULE_PACKAGE = "com.fgcam";
    private static final String EXTRA_PUSH = "com.fgcam.push";
    private static final String EXTRA_PUSH_VIDEO = "com.fgcam.push.video";
    private static final String EXTRA_PUSH_PHOTO = "com.fgcam.push.photo";
    private static final String ACTION_PUSH = "com.fgcam.action.PUSH_MEDIA";
    private static final long CONFIG_CACHE_MS = 500L;

    private String currentPackageName = "";
    private boolean contextInitialized = false;
    private boolean targetCanReadPublic = false;
    private boolean useProvider = false;
    private boolean forcePrivateMode = false;
    private String lastToastMessage;
    private long lastToastTime;
    private boolean pushReceiverRegistered = false;
    private final Set<String> shownToasts = ConcurrentHashMap.newKeySet();

    private final Set<Class<?>> hookedStateCallbackClasses = Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private final Set<Class<?>> hookedSessionCallbackClasses = Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private final Set<Class<?>> hookedDeviceClasses = Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private final Set<Class<?>> hookedPreviewCallbackClasses = Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private final Set<Class<?>> hookedJpegCallbackClasses = Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private final Set<Class<?>> hookedYuvCallbackClasses = Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private final Set<Surface> readerSurfaces = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<Surface, Boolean>()));
    private final Map<String, CachedBool> fileCache = new ConcurrentHashMap<>();

    private static final class CachedBool {
        final boolean value;
        final long time;

        CachedBool(boolean value) {
            this.value = value;
            this.time = SystemClock.elapsedRealtime();
        }

        boolean isValid(long now) {
            return now - time < CONFIG_CACHE_MS;
        }
    }

    private static final class VideoSource {
        final String path;
        final Uri uri;

        VideoSource(String path, Uri uri) {
            this.path = path;
            this.uri = uri;
        }

        boolean isValid() {
            return path != null || uri != null;
        }
    }

    @SuppressWarnings("deprecation")
    private static File publicCamera1DirFile() {
        File dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
        return new File(dcim, "Camera1");
    }

    private static String publicCamera1Dir() {
        return publicCamera1DirFile().getAbsolutePath() + File.separator;
    }

    private static File publicFile(String name) {
        return new File(publicCamera1DirFile(), name);
    }

    @SuppressWarnings("deprecation")
    private static SurfaceTexture createDetachedSurfaceTexture() {
        // The boolean constructor (detached from GL context) exists from API 26.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return new SurfaceTexture(false);
        }
        return new SurfaceTexture(10);
    }

    private static void releasePlayer(MediaPlayer player) {
        if (player == null) {
            return;
        }
        try {
            player.stop();
        } catch (Throwable ignored) {
        }
        try {
            player.reset();
        } catch (Throwable ignored) {
        }
        try {
            player.release();
        } catch (Throwable ignored) {
        }
    }

    private static void stopDecoder(VideoToFrames decoder) {
        if (decoder != null) {
            decoder.stopDecode();
        }
    }

    private static void tryHook(String className, ClassLoader cl, String methodName, Object... args) {
        try {
            XposedHelpers.findAndHookMethod(className, cl, methodName, args);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [hook-skip] " + className + "." + methodName + " : " + t);
        }
    }

    private static void tryHook(Class<?> clazz, String methodName, Object... args) {
        try {
            XposedHelpers.findAndHookMethod(clazz, methodName, args);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [hook-skip] " + clazz.getName() + "." + methodName + " : " + t);
        }
    }

    private Context getAppContext() {
        if (appContext != null) {
            return appContext;
        }
        try {
            Application app = AndroidAppHelper.currentApplication();
            if (app != null) {
                appContext = app;
                return app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private volatile boolean providerUnavailable = false;

    private Bundle providerCall(String method, String arg) {
        Context ctx = getAppContext();
        if (ctx == null || providerUnavailable) {
            return null;
        }
        try {
            return ctx.getContentResolver().call(PROVIDER_URI, method, arg, null);
        } catch (Throwable t) {
            // Target apps cannot always resolve the module's provider (Android 11+
            // package visibility). Not fatal: fall back to the private directory.
            providerUnavailable = true;
            XposedBridge.log(TAG + " [provider] " + t);
            return null;
        }
    }

    private boolean providerCanAccess() {
        Bundle result = providerCall("can_access", null);
        return result != null && result.getBoolean("result", false);
    }

    private boolean providerHasFile(String name) {
        Bundle result = providerCall("has_file", name);
        return result != null && result.getBoolean("exists", false);
    }

    private boolean canTargetReadPublicStorage(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    && context.checkSelfPermission(Manifest.permission.MANAGE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
            return context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [permission-check] " + t);
            return false;
        }
    }

    /**
     * Permission checks alone are not enough: on legacy sdcardfs a granted media
     * permission still cannot open files owned by another uid. Probe the file.
     */
    private static boolean canReadFile(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            return in.read() >= -1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** True when the target process can actually list the public Camera1 directory. */
    private static boolean canListPublicCamera1() {
        File dir = publicCamera1DirFile();
        if (!dir.isDirectory()) {
            // Directory does not exist: permission to create it is all we need.
            return dir.getParentFile() != null && dir.getParentFile().canWrite();
        }
        String[] entries = dir.list();
        return entries != null;
    }

    private boolean hasConfig(String name) {
        if (!contextInitialized) {
            Context ctx = getAppContext();
            if (ctx != null) {
                initContextIfNeeded(ctx, currentPackageName);
            }
        }
        long now = SystemClock.elapsedRealtime();
        CachedBool cached = fileCache.get(name);
        if (cached != null && cached.isValid(now)) {
            return cached.value;
        }
        boolean result = false;
        try {
            boolean localReadable = videoPath != null
                    && new File(videoPath, name).exists()
                    && (isPrivateDirMode() || targetCanReadPublic);
            if (localReadable) {
                result = true;
            } else if (useProvider && !forcePrivateMode) {
                result = providerHasFile(name);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [config] " + t);
        }
        fileCache.put(name, new CachedBool(result));
        return result;
    }

    private void showToastIfAllowed(String message) {
        if (hasConfig("no_toast.jpg")) {
            return;
        }
        if (message != null && !shownToasts.add(message)) {
            // Show each informational toast once per app process instead of spamming it.
            return;
        }
        showToastNow(message);
    }

    private static boolean isChineseLocale() {
        try {
            return "zh".equals(Locale.getDefault().getLanguage());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String msgMissingVideo(String path) {
        return isChineseLocale()
                ? "FG Cam：未找到替换视频 virtual.mp4\n请将其放入：\n" + path
                : "FG Cam: virtual.mp4 not found\nPut the video in:\n" + path;
    }

    private static String msgRedirected(String path) {
        return isChineseLocale()
                ? "FG Cam：无法读取 DCIM/Camera1，已切换到应用私有目录：\n" + path
                : "FG Cam: cannot read DCIM/Camera1\nUsing app-private folder:\n" + path;
    }

    private static String msgRecording(String appName) {
        return isChineseLocale()
                ? "FG Cam：应用 " + appName + " 触发了录像，目前无法拦截"
                : "FG Cam: " + appName + " started video recording; recording is not intercepted";
    }

    private static String msgPhoto(int width, int height, String format) {
        return isChineseLocale()
                ? "FG Cam：发现拍照 " + width + "x" + height + " (" + format + ")\n请让 1000.bmp 分辨率与之一致"
                : "FG Cam: photo " + width + "x" + height + " (" + format + ")\nMatch 1000.bmp to this resolution";
    }

    private static String msgPreview(int width, int height) {
        return isChineseLocale()
                ? "FG Cam：发现预览 " + width + "x" + height + "\n视频分辨率需与其一致"
                : "FG Cam: preview " + width + "x" + height + "\nMatch virtual.mp4 to this resolution";
    }

    private static String msgMediaReceived() {
        return isChineseLocale()
                ? "FG Cam：已接收素材并保存到应用私有目录"
                : "FG Cam: media copied into the app's private folder";
    }

    private static String msgRenderer(int width, int height) {
        return isChineseLocale()
                ? "FG Cam：应用创建了渲染器 " + width + "x" + height + "\n视频宽高比需与其匹配"
                : "FG Cam: ImageReader " + width + "x" + height + "\nVideo aspect ratio should match";
    }

    private boolean isPrivateDirMode() {
        return videoPath != null && !videoPath.equals(publicCamera1Dir());
    }

    private void showToastNow(String message) {
        long now = SystemClock.elapsedRealtime();
        if (message != null && message.equals(lastToastMessage) && now - lastToastTime < 1500) {
            return;
        }
        lastToastMessage = message;
        lastToastTime = now;
        Context ctx = getAppContext();
        if (ctx == null) {
            XposedBridge.log(TAG + " [toast] " + message);
            return;
        }
        Runnable runnable = () -> {
            try {
                Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                XposedBridge.log(TAG + " [toast] " + t);
            }
        };
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                runnable.run();
            } else {
                new Handler(Looper.getMainLooper()).post(runnable);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [toast] " + t);
        }
    }

    private void initContextIfNeeded(Context context, String packageName) {
        if (context == null || contextInitialized) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (appCtx == null) {
            appCtx = context;
        }
        appContext = appCtx;
        contextInitialized = true;
        registerPushReceiver(appCtx);
        fileCache.clear();

        boolean canReadPublic = canTargetReadPublicStorage(appCtx)
                && (canReadFile(publicFile("virtual.mp4")) || canListPublicCamera1());
        targetCanReadPublic = canReadPublic;
        useProvider = !canReadPublic && providerCanAccess();
        forcePrivateMode = hasConfig("private_dir.jpg");
        XposedBridge.log(TAG + " init pkg=" + packageName + " canReadPublic=" + canReadPublic
                + " useProvider=" + useProvider + " forcePrivate=" + forcePrivateMode);

        if (forcePrivateMode || (!canReadPublic && !useProvider)) {
            File ext = appCtx.getExternalFilesDir(null);
            if (ext != null) {
                File privateDir = new File(ext, "Camera1");
                if (!privateDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    privateDir.mkdirs();
                }
                videoPath = privateDir.getAbsolutePath() + File.separator;
                File shownFile = new File(privateDir, "has_shown");
                boolean forceShow = hasConfig("force_show.jpg");
                if (!packageName.equals(MODULE_PACKAGE) && (!shownFile.exists() || forceShow)) {
                    showToastNow(msgRedirected(videoPath));
                    try (FileOutputStream fos = new FileOutputStream(shownFile)) {
                        fos.write("shown".getBytes());
                        fos.flush();
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " [switch-dir] " + t);
                    }
                }
                fileCache.clear();
                return;
            }
        }
        videoPath = publicCamera1Dir();
        File publicDir = new File(videoPath);
        if (!publicDir.exists() && publicDir.canWrite()) {
            //noinspection ResultOfMethodCallIgnored
            publicDir.mkdirs();
        }
        fileCache.clear();
    }

    private VideoSource resolveVideoSource() {
        if (!hasConfig("virtual.mp4")) {
            return null;
        }
        File local = new File(videoPath, "virtual.mp4");
        if (local.exists() && (isPrivateDirMode() || targetCanReadPublic)) {
            return new VideoSource(local.getAbsolutePath(), null);
        }
        if (useProvider && !forcePrivateMode && providerHasFile("virtual.mp4")) {
            return new VideoSource(null, Uri.parse(PROVIDER_URI + "/virtual.mp4"));
        }
        return null;
    }

    private boolean setPlayerDataSource(MediaPlayer player, VideoSource source) throws IOException {
        if (source == null || !source.isValid()) {
            return false;
        }
        if (source.path != null) {
            player.setDataSource(source.path);
            return true;
        }
        Context ctx = getAppContext();
        if (ctx == null) {
            return false;
        }
        player.setDataSource(ctx, source.uri);
        return true;
    }

    private void startDecode(VideoToFrames decoder, VideoSource source) {
        if (decoder == null || source == null || !source.isValid()) {
            return;
        }
        try {
            if (source.path != null) {
                decoder.decode(source.path);
            } else {
                Context ctx = getAppContext();
                if (ctx != null) {
                    decoder.decode(ctx, source.uri);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [decoder] " + t);
        }
    }

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Exception {
        currentPackageName = lpparam.packageName;
        tryHook("android.hardware.Camera", lpparam.classLoader, "setPreviewTexture", SurfaceTexture.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (previewTextureHookSkip) {
                    previewTextureHookSkip = false;
                    return;
                }
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                if (param.args[0] == null) {
                    return;
                }
                if (param.args[0].equals(c1FakeSurfaceTexturePeer)) {
                    return;
                }
                if (c1PreviewCamera != null && c1PreviewCamera.equals(param.thisObject)) {
                    param.args[0] = c1FakeSurfaceTexture;
                    XposedBridge.log(TAG + " 发现重复" + c1PreviewCamera.toString());
                    return;
                } else {
                    XposedBridge.log(TAG + " 创建预览");
                }

                c1PreviewCamera = (Camera) param.thisObject;
                previewSurfaceTexture = (SurfaceTexture) param.args[0];
                if (c1FakeSurfaceTexture != null) {
                    try {
                        c1FakeSurfaceTexture.release();
                    } catch (Throwable ignored) {
                    }
                }
                c1FakeSurfaceTexture = createDetachedSurfaceTexture();
                param.args[0] = c1FakeSurfaceTexture;
            }
        });

        tryHook("android.hardware.camera2.CameraManager", lpparam.classLoader, "openCamera",
                String.class, CameraDevice.StateCallback.class, Handler.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        handleOpenCamera(param, 1, lpparam);
                    }
                });

        tryHook("android.hardware.camera2.CameraManager", lpparam.classLoader, "openCamera",
                String.class, Executor.class, CameraDevice.StateCallback.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        handleOpenCamera(param, 2, lpparam);
                    }
                });

        tryHook("android.hardware.Camera", lpparam.classLoader, "setPreviewCallbackWithBuffer", Camera.PreviewCallback.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    process_callback(param, lpparam);
                }
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "addCallbackBuffer", byte[].class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    param.args[0] = new byte[((byte[]) param.args[0]).length];
                }
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "setPreviewCallback", Camera.PreviewCallback.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    process_callback(param, lpparam);
                }
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "setOneShotPreviewCallback", Camera.PreviewCallback.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    process_callback(param, lpparam);
                }
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "takePicture",
                Camera.ShutterCallback.class, Camera.PictureCallback.class, Camera.PictureCallback.class, Camera.PictureCallback.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        XposedBridge.log(TAG + " 4参数拍照");
                        if (param.args[1] != null) {
                            process_a_shot_YUV(param, 1);
                        }
                        if (param.args[3] != null) {
                            process_a_shot_jpeg(param, 3);
                        }
                    }
                });

        tryHook("android.hardware.Camera", lpparam.classLoader, "takePicture",
                Camera.ShutterCallback.class, Camera.PictureCallback.class, Camera.PictureCallback.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        XposedBridge.log(TAG + " 3参数拍照");
                        if (param.args[1] != null) {
                            process_a_shot_YUV(param, 1);
                        }
                        if (param.args[2] != null) {
                            process_a_shot_jpeg(param, 2);
                        }
                    }
                });

        tryHook("android.media.MediaRecorder", lpparam.classLoader, "setCamera", Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " [record]" + lpparam.packageName);
                String appName = lpparam.packageName;
                try {
                    if (lpparam.appInfo != null && lpparam.appInfo.name != null) {
                        appName = lpparam.appInfo.name + "(" + lpparam.packageName + ")";
                    }
                } catch (Throwable ignored) {
                }
                showToastIfAllowed(msgRecording(appName));
            }
        });

        tryHook("android.app.Instrumentation", lpparam.classLoader, "callActivityOnCreate",
                android.app.Activity.class, Bundle.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args[0] instanceof android.app.Activity) {
                            handlePushIntent((android.app.Activity) param.args[0]);
                        }
                    }
                });

        tryHook("android.app.Instrumentation", lpparam.classLoader, "callActivityOnNewIntent",
                android.app.Activity.class, android.content.Intent.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args[0] instanceof android.app.Activity) {
                            handlePushIntent((android.app.Activity) param.args[0]);
                        }
                    }
                });

        try {
            Class<?> componentCallerClass = Class.forName("android.app.ComponentCaller");
            tryHook("android.app.Instrumentation", lpparam.classLoader, "callActivityOnNewIntent",
                    android.app.Activity.class, android.content.Intent.class, componentCallerClass, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.args[0] instanceof android.app.Activity) {
                                handlePushIntent((android.app.Activity) param.args[0]);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [hook-skip] ComponentCaller: " + t);
        }

        tryHook("android.app.Instrumentation", lpparam.classLoader, "callActivityOnCreate",
                android.app.Activity.class, Bundle.class, android.os.PersistableBundle.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args[0] instanceof android.app.Activity) {
                            handlePushIntent((android.app.Activity) param.args[0]);
                        }
                    }
                });

        tryHook("android.app.Application", lpparam.classLoader, "attach", Context.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.args[0] instanceof Context) {
                    initContextIfNeeded((Context) param.args[0], lpparam.packageName);
                }
            }
        });

        tryHook("android.app.Instrumentation", lpparam.classLoader, "callApplicationOnCreate", Application.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.args[0] instanceof Application) {
                    initContextIfNeeded((Application) param.args[0], lpparam.packageName);
                }
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "startPreview", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                VideoSource source = resolveVideoSource();
                if (source == null) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                audioPlaying = false;
                XposedBridge.log(TAG + " 开始预览");
                c1StartCamera = (Camera) param.thisObject;
                boolean playSound = hasConfig("no-silent.jpg");

                if (c1PreviewHolder != null) {
                    releasePlayer(c1HolderPlayer);
                    c1HolderPlayer = new MediaPlayer();
                    Surface holderSurface = c1PreviewHolder.getSurface();
                    if (holderSurface == null || !holderSurface.isValid()) {
                        return;
                    }
                    c1HolderPlayer.setSurface(holderSurface);
                    if (!playSound) {
                        c1HolderPlayer.setVolume(0, 0);
                        audioPlaying = false;
                    } else {
                        audioPlaying = true;
                    }
                    c1HolderPlayer.setLooping(true);
                    c1HolderPlayer.setOnPreparedListener(mp -> {
                        try {
                            mp.start();
                        } catch (Throwable t) {
                            XposedBridge.log(TAG + " [player] " + t);
                        }
                    });
                    try {
                        setPlayerDataSource(c1HolderPlayer, source);
                        c1HolderPlayer.prepare();
                    } catch (Exception e) {
                        XposedBridge.log(TAG + " " + e.toString());
                    }
                }

                if (previewSurfaceTexture != null) {
                    if (mSurface != null) {
                        try {
                            mSurface.release();
                        } catch (Throwable ignored) {
                        }
                    }
                    mSurface = new Surface(previewSurfaceTexture);
                    releasePlayer(c1MediaPlayer);
                    c1MediaPlayer = new MediaPlayer();
                    c1MediaPlayer.setSurface(mSurface);
                    if (!playSound) {
                        c1MediaPlayer.setVolume(0, 0);
                        audioPlaying = false;
                    } else {
                        audioPlaying = true;
                    }
                    c1MediaPlayer.setLooping(true);
                    c1MediaPlayer.setOnPreparedListener(mp -> {
                        try {
                            mp.start();
                        } catch (Throwable t) {
                            XposedBridge.log(TAG + " [player] " + t);
                        }
                    });
                    try {
                        setPlayerDataSource(c1MediaPlayer, source);
                        c1MediaPlayer.prepare();
                    } catch (Exception e) {
                        XposedBridge.log(TAG + " " + e.toString());
                    }
                }
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "setPreviewDisplay", SurfaceHolder.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " 添加Surfaceview预览");
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                if (param.args[0] == null) {
                    return;
                }
                c1HolderCamera = (Camera) param.thisObject;
                c1PreviewHolder = (SurfaceHolder) param.args[0];
                if (c1FakeSurfaceTexturePeer != null) {
                    try {
                        c1FakeSurfaceTexturePeer.release();
                    } catch (Throwable ignored) {
                    }
                }
                c1FakeSurfaceTexturePeer = createDetachedSurfaceTexture();
                if (c1FakeSurface != null) {
                    try {
                        c1FakeSurface.release();
                    } catch (Throwable ignored) {
                    }
                }
                c1FakeSurface = new Surface(c1FakeSurfaceTexturePeer);
                previewTextureHookSkip = true;
                try {
                    c1HolderCamera.setPreviewTexture(c1FakeSurfaceTexturePeer);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + " [setPreviewTexture] " + t);
                }
                param.setResult(null);
            }
        });

        tryHook("android.hardware.camera2.CaptureRequest.Builder", lpparam.classLoader, "addTarget", Surface.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] == null || param.thisObject == null) {
                    return;
                }
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                Surface target = (Surface) param.args[0];
                if (c2VirtualSurface == null) {
                    return;
                }
                if (target.equals(c2VirtualSurface)) {
                    return;
                }
                boolean isReader = readerSurfaces.contains(target)
                        || (readerSurfaces.isEmpty() && target.toString().contains("Surface(name=null)"));
                if (isReader) {
                    if (c2ReaderSurface == null) {
                        c2ReaderSurface = target;
                    } else if (!c2ReaderSurface.equals(target) && c2ReaderSurface2 == null) {
                        c2ReaderSurface2 = target;
                    }
                } else {
                    if (c2PreviewSurface == null) {
                        c2PreviewSurface = target;
                    } else if (!c2PreviewSurface.equals(target) && c2PreviewSurface2 == null) {
                        c2PreviewSurface2 = target;
                    }
                }
                XposedBridge.log(TAG + " 添加目标：" + target.toString());
                param.args[0] = c2VirtualSurface;
            }
        });

        tryHook("android.hardware.camera2.CaptureRequest.Builder", lpparam.classLoader, "removeTarget", Surface.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] == null || param.thisObject == null) {
                    return;
                }
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                Surface rm_surf = (Surface) param.args[0];
                if (rm_surf.equals(c2PreviewSurface)) {
                    c2PreviewSurface = null;
                }
                if (rm_surf.equals(c2PreviewSurface2)) {
                    c2PreviewSurface2 = null;
                }
                if (rm_surf.equals(c2ReaderSurface2)) {
                    c2ReaderSurface2 = null;
                }
                if (rm_surf.equals(c2ReaderSurface)) {
                    c2ReaderSurface = null;
                }
                XposedBridge.log(TAG + " 移除目标：" + rm_surf.toString());
            }
        });

        tryHook("android.hardware.camera2.CaptureRequest.Builder", lpparam.classLoader, "build", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject == null) {
                    return;
                }
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                if (param.thisObject.equals(c2RequestBuilder)) {
                    return;
                }
                c2RequestBuilder = (CaptureRequest.Builder) param.thisObject;
                XposedBridge.log(TAG + " 开始build请求");
                process_camera2_play();
            }
        });

        tryHook("android.media.ImageReader", lpparam.classLoader, "newInstance",
                int.class, int.class, int.class, int.class, new ImageReaderHook());
        tryHook("android.media.ImageReader", lpparam.classLoader, "newInstance",
                int.class, int.class, int.class, int.class, long.class, new ImageReaderHook());

        tryHook("android.hardware.camera2.CameraCaptureSession.CaptureCallback", lpparam.classLoader, "onCaptureFailed",
                CameraCaptureSession.class, CaptureRequest.class, CaptureFailure.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        XposedBridge.log(TAG + " onCaptureFailed" + "原因：" + ((CaptureFailure) param.args[2]).getReason());
                    }
                });
    }

    private class ImageReaderHook extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            int width = (int) param.args[0];
            int height = (int) param.args[1];
            int format = (int) param.args[2];
            XposedBridge.log(TAG + " 应用创建了渲染器：宽：" + width + " 高：" + height + "格式" + format);
            readerRequestedWidth = width;
            readerRequestedHeight = height;
            imageReaderFormat = format;
            showToastIfAllowed(msgRenderer(width, height));
        }

        @Override
        protected void afterHookedMethod(MethodHookParam param) {
            Object result = param.getResult();
            if (result instanceof ImageReader) {
                try {
                    Surface surface = ((ImageReader) result).getSurface();
                    if (surface != null) {
                        readerSurfaces.add(surface);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerPushReceiver(Context ctx) {
        if (pushReceiverRegistered) {
            return;
        }
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent != null) {
                        processPushIntent(context, intent);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(ACTION_PUSH);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            pushReceiverRegistered = true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [push-receiver] " + t);
        }
    }

    private void handlePushIntent(android.app.Activity activity) {
        if (activity == null) {
            return;
        }
        try {
            Intent intent = activity.getIntent();
            if (intent == null || !intent.getBooleanExtra(EXTRA_PUSH, false)) {
                return;
            }
            intent.removeExtra(EXTRA_PUSH);
            Context ctx = activity.getApplicationContext();
            if (ctx == null) {
                ctx = activity;
            }
            processPushIntent(ctx, intent);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [push] " + t);
        }
    }

    private void processPushIntent(Context ctx, Intent intent) {
        try {
            if (ctx == null || intent == null || !intent.getBooleanExtra(EXTRA_PUSH, false)) {
                return;
            }
            initContextIfNeeded(ctx, currentPackageName);
            File ext = ctx.getExternalFilesDir(null);
            if (ext == null) {
                return;
            }
            File cameraDir = new File(ext, "Camera1");
            if (!cameraDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                cameraDir.mkdirs();
            }
            boolean any = false;
            any |= copyUriToFile(ctx, intent.getStringExtra(EXTRA_PUSH_VIDEO), new File(cameraDir, "virtual.mp4"));
            any |= copyUriToFile(ctx, intent.getStringExtra(EXTRA_PUSH_PHOTO), new File(cameraDir, "1000.bmp"));
            if (any) {
                XposedBridge.log(TAG + " received media from FG Cam: " + cameraDir);
                fileCache.clear();
                shownToasts.remove(msgMediaReceived());
                showToastIfAllowed(msgMediaReceived());
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [push] " + t);
        }
    }

    private boolean copyUriToFile(Context ctx, String uriString, File target) {
        if (uriString == null || uriString.isEmpty()) {
            return false;
        }
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (InputStream in = ctx.getContentResolver().openInputStream(Uri.parse(uriString));
             FileOutputStream out = new FileOutputStream(tmp, false)) {
            if (in == null) {
                return false;
            }
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [push-copy] " + t);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        if (target.exists() && !target.delete()) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        if (!tmp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        return true;
    }

    private void handleOpenCamera(XC_MethodHook.MethodHookParam param, int callbackIndex, XC_LoadPackage.LoadPackageParam lpparam) {
        if (callbackIndex >= param.args.length || !(param.args[callbackIndex] instanceof CameraDevice.StateCallback)) {
            return;
        }
        Object callbackObj = param.args[callbackIndex];
        if (callbackObj.equals(c2StateCallback)) {
            return;
        }
        c2StateCallback = (CameraDevice.StateCallback) callbackObj;
        if (hasConfig("disable.jpg")) {
            return;
        }
        if (!hasConfig("virtual.mp4")) {
            showToastIfAllowed(msgMissingVideo(videoPath));
            return;
        }
        Class<?> callbackClass = callbackObj.getClass();
        c2StateCallbackClass = callbackClass;
        XposedBridge.log(TAG + " 初始化相机，类：" + callbackClass);
        firstBuild = true;
        process_camera2_init(callbackClass);
    }

    private void process_camera2_play() {
        VideoSource source = resolveVideoSource();
        if (source == null) {
            return;
        }
        if (c2ReaderSurface != null) {
            stopDecoder(c2ReaderDecoder);
            c2ReaderDecoder = null;
            c2ReaderDecoder = new VideoToFrames();
            try {
                if (imageReaderFormat == ImageFormat.JPEG) {
                    c2ReaderDecoder.setSaveFrames("null", OutputImageFormat.JPEG);
                } else {
                    c2ReaderDecoder.setSaveFrames("null", OutputImageFormat.NV21);
                }
                c2ReaderDecoder.set_surfcae(c2ReaderSurface);
                startDecode(c2ReaderDecoder, source);
            } catch (Throwable throwable) {
                XposedBridge.log(TAG + " " + throwable);
            }
        }

        if (c2ReaderSurface2 != null) {
            stopDecoder(c2ReaderDecoder1);
            c2ReaderDecoder1 = null;
            c2ReaderDecoder1 = new VideoToFrames();
            try {
                if (imageReaderFormat == ImageFormat.JPEG) {
                    c2ReaderDecoder1.setSaveFrames("null", OutputImageFormat.JPEG);
                } else {
                    c2ReaderDecoder1.setSaveFrames("null", OutputImageFormat.NV21);
                }
                c2ReaderDecoder1.set_surfcae(c2ReaderSurface2);
                startDecode(c2ReaderDecoder1, source);
            } catch (Throwable throwable) {
                XposedBridge.log(TAG + " " + throwable);
            }
        }

        boolean playSound = hasConfig("no-silent.jpg");
        if (c2PreviewSurface != null) {
            releasePlayer(c2PreviewPlayer);
            c2PreviewPlayer = new MediaPlayer();
            c2PreviewPlayer.setSurface(c2PreviewSurface);
            if (!playSound) {
                c2PreviewPlayer.setVolume(0, 0);
            }
            c2PreviewPlayer.setLooping(true);
            try {
                c2PreviewPlayer.setOnPreparedListener(mp -> {
                    try {
                        mp.start();
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " [c2player] " + t);
                    }
                });
                setPlayerDataSource(c2PreviewPlayer, source);
                c2PreviewPlayer.prepare();
            } catch (Exception e) {
                XposedBridge.log(TAG + " [c2player][" + c2PreviewSurface.toString() + "]" + e);
            }
        }

        if (c2PreviewSurface2 != null) {
            releasePlayer(c2PreviewPlayer2);
            c2PreviewPlayer2 = new MediaPlayer();
            c2PreviewPlayer2.setSurface(c2PreviewSurface2);
            if (!playSound) {
                c2PreviewPlayer2.setVolume(0, 0);
            }
            c2PreviewPlayer2.setLooping(true);
            try {
                c2PreviewPlayer2.setOnPreparedListener(mp -> {
                    try {
                        mp.start();
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " [c2player1] " + t);
                    }
                });
                setPlayerDataSource(c2PreviewPlayer2, source);
                c2PreviewPlayer2.prepare();
            } catch (Exception e) {
                XposedBridge.log(TAG + " [c2player1]" + "[ " + c2PreviewSurface2.toString() + "]" + e);
            }
        }
        XposedBridge.log(TAG + " Camera2处理过程完全执行");
    }

    private Surface create_virtual_surface() {
        if (needRecreate || c2VirtualSurface == null) {
            if (c2VirtualSurfaceTexture != null) {
                try {
                    c2VirtualSurfaceTexture.release();
                } catch (Throwable ignored) {
                }
                c2VirtualSurfaceTexture = null;
            }
            if (c2VirtualSurface != null) {
                try {
                    c2VirtualSurface.release();
                } catch (Throwable ignored) {
                }
                c2VirtualSurface = null;
            }
            c2VirtualSurfaceTexture = createDetachedSurfaceTexture();
            c2VirtualSurface = new Surface(c2VirtualSurfaceTexture);
            needRecreate = false;
        }
        XposedBridge.log(TAG + " 【重建垃圾场】" + c2VirtualSurface.toString());
        return c2VirtualSurface;
    }

    private void process_camera2_init(final Class<?> hooked_class) {
        if (!hookedStateCallbackClasses.add(hooked_class)) {
            return;
        }

        tryHook(hooked_class, "onOpened", CameraDevice.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                needRecreate = true;
                create_virtual_surface();
                releasePlayer(c2PreviewPlayer);
                c2PreviewPlayer = null;
                releasePlayer(c2PreviewPlayer2);
                c2PreviewPlayer2 = null;
                stopDecoder(c2ReaderDecoder1);
                c2ReaderDecoder1 = null;
                stopDecoder(c2ReaderDecoder);
                c2ReaderDecoder = null;
                c2PreviewSurface2 = null;
                c2ReaderSurface2 = null;
                c2ReaderSurface = null;
                c2PreviewSurface = null;
                c2RequestBuilder = null;
                firstBuild = true;
                fileCache.clear();
                XposedBridge.log(TAG + " 打开相机C2");

                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4")) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                if (param.args[0] != null) {
                    hookCameraDeviceClass(param.args[0].getClass());
                }
            }
        });

        tryHook(hooked_class, "onError", CameraDevice.class, int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " 相机错误onerror：" + (int) param.args[1]);
            }
        });

        tryHook(hooked_class, "onDisconnected", CameraDevice.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " 相机断开onDisconnected ：");
            }
        });
    }

    @SuppressLint("NewApi")
    private void hookCameraDeviceClass(Class<?> deviceClass) {
        if (!hookedDeviceClasses.add(deviceClass)) {
            return;
        }

        tryHook(deviceClass, "createCaptureSession", java.util.List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] == null || c2VirtualSurface == null) {
                    return;
                }
                XposedBridge.log(TAG + " createCaptureSession创建捕获，原始:" + param.args[0].toString() + "虚拟：" + c2VirtualSurface.toString());
                param.args[0] = Collections.singletonList(c2VirtualSurface);
                if (param.args[1] != null) {
                    process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[1]);
                }
            }
        });

        tryHook(deviceClass, "createCaptureSessionByOutputConfigurations",
                java.util.List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args[0] == null || c2VirtualSurface == null) {
                            return;
                        }
                        fakeOutputConfiguration = new OutputConfiguration(c2VirtualSurface);
                        param.args[0] = Collections.singletonList(fakeOutputConfiguration);
                        XposedBridge.log(TAG + " 执行了createCaptureSessionByOutputConfigurations-144777");
                        if (param.args[1] != null) {
                            process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[1]);
                        }
                    }
                });

        tryHook(deviceClass, "createConstrainedHighSpeedCaptureSession",
                java.util.List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args[0] == null || c2VirtualSurface == null) {
                            return;
                        }
                        param.args[0] = Collections.singletonList(c2VirtualSurface);
                        XposedBridge.log(TAG + " 执行了 createConstrainedHighSpeedCaptureSession -5484987");
                        if (param.args[1] != null) {
                            process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[1]);
                        }
                    }
                });

        tryHook(deviceClass, "createReprocessableCaptureSession",
                InputConfiguration.class, java.util.List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args[1] == null || c2VirtualSurface == null) {
                            return;
                        }
                        param.args[1] = Collections.singletonList(c2VirtualSurface);
                        XposedBridge.log(TAG + " 执行了 createReprocessableCaptureSession ");
                        if (param.args[2] != null) {
                            process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[2]);
                        }
                    }
                });

        tryHook(deviceClass, "createReprocessableCaptureSessionByConfigurations",
                InputConfiguration.class, java.util.List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args[1] == null || c2VirtualSurface == null) {
                            return;
                        }
                        fakeOutputConfiguration = new OutputConfiguration(c2VirtualSurface);
                        param.args[1] = Collections.singletonList(fakeOutputConfiguration);
                        XposedBridge.log(TAG + " 执行了 createReprocessableCaptureSessionByConfigurations");
                        if (param.args[2] != null) {
                            process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[2]);
                        }
                    }
                });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tryHook(deviceClass, "createCaptureSession", SessionConfiguration.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    if (param.args[0] == null || c2VirtualSurface == null) {
                        return;
                    }
                    XposedBridge.log(TAG + " 执行了 createCaptureSession -5484987");
                    originalSessionConfiguration = (SessionConfiguration) param.args[0];
                    fakeOutputConfiguration = new OutputConfiguration(c2VirtualSurface);
                    fakeSessionConfiguration = new SessionConfiguration(originalSessionConfiguration.getSessionType(),
                            Collections.singletonList(fakeOutputConfiguration),
                            originalSessionConfiguration.getExecutor(),
                            originalSessionConfiguration.getStateCallback());
                    InputConfiguration inputConfig = originalSessionConfiguration.getInputConfiguration();
                    if (inputConfig != null) {
                        fakeSessionConfiguration.setInputConfiguration(inputConfig);
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        try {
                            CaptureRequest sessionParams = originalSessionConfiguration.getSessionParameters();
                            if (sessionParams != null) {
                                fakeSessionConfiguration.setSessionParameters(sessionParams);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log(TAG + " [session-params] " + t);
                        }
                    }
                    param.args[0] = fakeSessionConfiguration;
                    process_camera2Session_callback(originalSessionConfiguration.getStateCallback());
                }
            });
        }
    }

    private void process_a_shot_jpeg(XC_MethodHook.MethodHookParam param, int index) {
        if (index >= param.args.length || param.args[index] == null) {
            return;
        }
        XposedBridge.log(TAG + " jpeg回调:" + param.args[index]);
        Class<?> callback = param.args[index].getClass();
        if (!hookedJpegCallbackClasses.add(callback)) {
            return;
        }
        tryHook(callback, "onPictureTaken", byte[].class, Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam paramd) {
                try {
                    Camera localcam = (Camera) paramd.args[1];
                    if (localcam != null) {
                        Camera.Parameters parameters = localcam.getParameters();
                        if (parameters != null && parameters.getPreviewSize() != null) {
                            photoWidth = parameters.getPreviewSize().width;
                            photoHeight = parameters.getPreviewSize().height;
                        }
                    }
                    XposedBridge.log(TAG + " JPEG拍照回调初始化：宽：" + photoWidth + "高：" + photoHeight);
                    showToastIfAllowed(msgPhoto(photoWidth, photoHeight, "JPEG"));
                    if (hasConfig("disable.jpg")) {
                        return;
                    }
                    Bitmap pict = getBMP("1000.bmp");
                    if (pict == null) {
                        XposedBridge.log(TAG + " [photo] 1000.bmp 不存在");
                        return;
                    }
                    pict = scaleBitmap(pict, photoWidth, photoHeight);
                    ByteArrayOutputStream temp_array = new ByteArrayOutputStream();
                    pict.compress(Bitmap.CompressFormat.JPEG, 100, temp_array);
                    paramd.args[0] = temp_array.toByteArray();
                } catch (Throwable ee) {
                    XposedBridge.log(TAG + " " + ee.toString());
                }
            }
        });
    }

    private void process_a_shot_YUV(XC_MethodHook.MethodHookParam param, int index) {
        if (index >= param.args.length || param.args[index] == null) {
            return;
        }
        XposedBridge.log(TAG + " YUV拍照回调:" + param.args[index]);
        Class<?> callback = param.args[index].getClass();
        if (!hookedYuvCallbackClasses.add(callback)) {
            return;
        }
        tryHook(callback, "onPictureTaken", byte[].class, Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam paramd) {
                try {
                    Camera localcam = (Camera) paramd.args[1];
                    if (localcam != null) {
                        Camera.Parameters parameters = localcam.getParameters();
                        if (parameters != null && parameters.getPreviewSize() != null) {
                            photoWidth = parameters.getPreviewSize().width;
                            photoHeight = parameters.getPreviewSize().height;
                        }
                    }
                    XposedBridge.log(TAG + " YUV拍照回调初始化：宽：" + photoWidth + "高：" + photoHeight);
                    showToastIfAllowed(msgPhoto(photoWidth, photoHeight, "YUV_420_888"));
                    if (hasConfig("disable.jpg")) {
                        return;
                    }
                    Bitmap pict = getBMP("1000.bmp");
                    if (pict == null) {
                        XposedBridge.log(TAG + " [photo] 1000.bmp 不存在");
                        return;
                    }
                    pict = scaleBitmap(pict, photoWidth, photoHeight);
                    input = getYUVByBitmap(pict);
                    if (input != null) {
                        paramd.args[0] = input;
                    }
                } catch (Throwable ee) {
                    XposedBridge.log(TAG + " " + ee.toString());
                }
            }
        });
    }

    private void process_callback(XC_MethodHook.MethodHookParam param, final XC_LoadPackage.LoadPackageParam lpparam) {
        if (param.args[0] == null) {
            return;
        }
        if (!hasConfig("disable.jpg") && !hasConfig("virtual.mp4")) {
            showToastIfAllowed(msgMissingVideo(videoPath));
        }
        Class<?> preview_cb_class = param.args[0].getClass();
        if (!hookedPreviewCallbackClasses.add(preview_cb_class)) {
            return;
        }
        tryHook(preview_cb_class, "onPreviewFrame", byte[].class, Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam paramd) {
                try {
                    if (hasConfig("disable.jpg") || !hasConfig("virtual.mp4")) {
                        return;
                    }
                    Camera localcam = (Camera) paramd.args[1];
                    byte[] target = (byte[]) paramd.args[0];
                    if (localcam == null || target == null) {
                        return;
                    }
                    if (localcam.equals(c1FrameCallbackCamera)) {
                        byte[] frame = waitForFrame(1000);
                        if (frame != null) {
                            System.arraycopy(frame, 0, target, 0, Math.min(frame.length, target.length));
                        }
                        return;
                    }
                    c1PreviewCallbackClass = preview_cb_class;
                    c1FrameCallbackCamera = localcam;
                    Camera.Parameters parameters = localcam.getParameters();
                    if (parameters != null && parameters.getPreviewSize() != null) {
                        previewWidth = parameters.getPreviewSize().width;
                        previewHeight = parameters.getPreviewSize().height;
                    }
                    int frame_Rate = parameters != null ? parameters.getPreviewFrameRate() : 0;
                    XposedBridge.log(TAG + " 帧预览回调初始化：宽：" + previewWidth + " 高：" + previewHeight + " 帧率：" + frame_Rate);
                    showToastIfAllowed(msgPreview(previewWidth, previewHeight));
                    if (hasConfig("disable.jpg") || !hasConfig("virtual.mp4")) {
                        return;
                    }
                    VideoSource source = resolveVideoSource();
                    if (source == null) {
                        return;
                    }
                    stopDecoder(c1FrameDecoder);
                    c1FrameDecoder = new VideoToFrames();
                    c1FrameDecoder.setSaveFrames("", OutputImageFormat.NV21);
                    synchronized (frameLock) {
                        latestNv21Frame = null;
                    }
                    startDecode(c1FrameDecoder, source);
                    byte[] frame = waitForFrame(3000);
                    if (frame != null) {
                        System.arraycopy(frame, 0, target, 0, Math.min(frame.length, target.length));
                    }
                } catch (Throwable t) {
                    XposedBridge.log(TAG + " [preview] " + t);
                }
            }
        });
    }

    private static byte[] waitForFrame(long timeoutMs) {
        synchronized (frameLock) {
            long deadline = SystemClock.uptimeMillis() + timeoutMs;
            while (latestNv21Frame == null) {
                long remaining = deadline - SystemClock.uptimeMillis();
                if (remaining <= 0) {
                    return null;
                }
                try {
                    frameLock.wait(remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            return latestNv21Frame;
        }
    }

    private void process_camera2Session_callback(CameraCaptureSession.StateCallback callback_class) {
        if (callback_class == null) {
            return;
        }
        Class<?> callbackClass = callback_class.getClass();
        if (!hookedSessionCallbackClasses.add(callbackClass)) {
            return;
        }
        tryHook(callbackClass, "onConfigureFailed", CameraCaptureSession.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " onConfigureFailed ：" + param.args[0]);
            }
        });
        tryHook(callbackClass, "onConfigured", CameraCaptureSession.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " onConfigured ：" + param.args[0]);
            }
        });
        tryHook(callbackClass, "onClosed", CameraCaptureSession.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " onClosed ：" + param.args[0]);
            }
        });
    }

    //以下代码来源：https://blog.csdn.net/jacke121/article/details/73888732
    private Bitmap getBMP(String name) {
        try {
            File local = new File(videoPath, name);
            if (local.exists() && (isPrivateDirMode() || targetCanReadPublic)) {
                Bitmap bitmap = BitmapFactory.decodeFile(local.getAbsolutePath());
                if (bitmap != null) {
                    return bitmap;
                }
            }
            if (useProvider && !forcePrivateMode) {
                Context ctx = getAppContext();
                if (ctx != null) {
                    try (InputStream in = ctx.getContentResolver().openInputStream(Uri.parse(PROVIDER_URI + "/" + name))) {
                        if (in != null) {
                            Bitmap bitmap = BitmapFactory.decodeStream(in);
                            if (bitmap != null) {
                                return bitmap;
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [bitmap] " + t);
        }
        return null;
    }

    private static Bitmap scaleBitmap(Bitmap bitmap, int width, int height) {
        if (bitmap == null || width <= 0 || height <= 0) {
            return bitmap;
        }
        if (bitmap.getWidth() == width && bitmap.getHeight() == height) {
            return bitmap;
        }
        return Bitmap.createScaledBitmap(bitmap, width, height, true);
    }

    private static byte[] rgb2YCbCr420(int[] pixels, int width, int height) {
        int len = width * height;
        // yuv格式数组大小，y亮度占len长度，u,v各占len/4长度。
        byte[] yuv = new byte[len * 3 / 2];
        int y, u, v;
        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                int rgb = pixels[i * width + j];
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                // 套用公式
                y = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                u = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                v = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                y = y < 16 ? 16 : (Math.min(y, 255));
                u = u < 0 ? 0 : (Math.min(u, 255));
                v = v < 0 ? 0 : (Math.min(v, 255));
                // 赋值
                yuv[i * width + j] = (byte) y;
                yuv[len + (i >> 1) * width + (j & ~1)] = (byte) v;
                yuv[len + (i >> 1) * width + (j & ~1) + 1] = (byte) u;
            }
        }
        return yuv;
    }

    private static byte[] getYUVByBitmap(Bitmap bitmap) {
        if (bitmap == null) {
            return null;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int size = width * height;
        int[] pixels = new int[size];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        return rgb2YCbCr420(pixels, width, height);
    }
}
