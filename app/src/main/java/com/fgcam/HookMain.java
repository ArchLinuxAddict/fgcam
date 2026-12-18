package com.fgcam;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AndroidAppHelper;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.InputConfiguration;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.media.Image;
import android.media.ImageReader;
import android.media.ImageWriter;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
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
    private static final String EXTRA_PUSH_CLEAR = "com.fgcam.push.clear";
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
    private final Map<ImageReader, ReaderSpec> hookedReaders = new ConcurrentHashMap<>();
    private final Map<Surface, ReaderSpec> readerSurfaceSpecs = new ConcurrentHashMap<>();
    private volatile Class<?> runtimeImageClass;
    private volatile Class<?> runtimePlaneClass;
    private final Map<Object, FakeImageData> fakeImageData = Collections.synchronizedMap(new WeakHashMap<>());
    private static final class CachedBytes {
        final byte[] bytes;
        final long sourceStamp;
        CachedBytes(byte[] bytes, long sourceStamp) { this.bytes = bytes; this.sourceStamp = sourceStamp; }
    }
    private final Map<String, CachedBytes> fakeBytesCache = new ConcurrentHashMap<>();
    private final Map<String, CachedJpegList> jpegCache = new ConcurrentHashMap<>();
    private String perAppDirPath;
    private volatile boolean frontCameraActive = false;
    private final Set<String> loggedOnce = ConcurrentHashMap.newKeySet();
    private final Set<ImageReader> shadowReaders = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<ImageReader, Boolean>()));
    private final Map<String, ShadowPair> shadowPairCache = new ConcurrentHashMap<>();
    private volatile boolean creatingShadowReader = false;
    private final Map<String, ShadowPair> shadowRequests = new ConcurrentHashMap<>();

    private static final class ShadowPair {
        final ImageReader reader;
        final ImageWriter writer;

        ShadowPair(ImageReader reader, ImageWriter writer) {
            this.reader = reader;
            this.writer = writer;
        }
    }
    private ImageSurfaceRenderer c1HolderImageRenderer;
    private ImageSurfaceRenderer c1TextureImageRenderer;
    private ImageSurfaceRenderer c2PreviewImageRenderer;
    private ImageSurfaceRenderer c2PreviewImageRenderer2;
    private VideoSurfaceRenderer c1HolderVideoRenderer;
    private VideoSurfaceRenderer c1TextureVideoRenderer;
    private VideoSurfaceRenderer c2VideoRenderer;
    private VideoSurfaceRenderer c2VideoRenderer2;
    private static final class FakeImageData {
        final int width, height, format;
        final Image.Plane[] planes;
        final long timestamp;
        final Rect cropRect;
        FakeImageData(int width, int height, int format, Image.Plane[] planes, long timestamp) {
            this.width = width;
            this.height = height;
            this.format = format;
            this.planes = planes;
            this.timestamp = timestamp;
            this.cropRect = new Rect(0, 0, width, height);
        }
    }

    private static final class ReaderSpec {
        final int width;
        final int height;
        final int format;

        ReaderSpec(int width, int height, int format) {
            this.width = width;
            this.height = height;
            this.format = format;
        }
    }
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
            if (perAppDirPath != null && new File(perAppDirPath, name).exists()) {
                result = true;
            }
            boolean localReadable = videoPath != null
                    && new File(videoPath, name).exists()
                    && (isPrivateDirMode() || targetCanReadPublic);
            if (!result && localReadable) {
                result = true;
            } else if (!result && useProvider && !forcePrivateMode) {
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

    private static String msgOverridesCleared() {
        return isChineseLocale()
                ? "FG Cam：已清除应用私有覆盖"
                : "FG Cam: private overrides cleared";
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

    private boolean isFrontMirrorActive() {
        return frontCameraActive && hasConfig("mirror_front.jpg");
    }

    private static Bitmap mirrorBitmap(Bitmap source) {
        if (source == null) {
            return null;
        }
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setScale(-1f, 1f);
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    private static byte[] mirrorNv21(byte[] nv21, int width, int height) {
        if (nv21 == null || width <= 0 || height <= 0) {
            return null;
        }
        byte[] out = new byte[nv21.length];
        for (int row = 0; row < height; row++) {
            int base = row * width;
            for (int col = 0; col < width; col++) {
                out[base + col] = nv21[base + width - 1 - col];
            }
        }
        int ySize = width * height;
        int cWidth = width / 2;
        int cHeight = height / 2;
        for (int row = 0; row < cHeight && ySize + (row + 1) * cWidth * 2 <= nv21.length; row++) {
            int base = ySize + row * cWidth * 2;
            for (int col = 0; col < cWidth; col++) {
                int src = base + (cWidth - 1 - col) * 2;
                out[base + col * 2] = nv21[src];
                out[base + col * 2 + 1] = nv21[src + 1];
            }
        }
        return out;
    }

    private static boolean isCameraCaptureAction(String action) {
        return MediaStore.ACTION_IMAGE_CAPTURE.equals(action)
                || "android.media.action.IMAGE_CAPTURE_SECURE".equals(action);
    }

    private static ResolveInfo dummyCameraResolveInfo() {
        ResolveInfo info = new ResolveInfo();
        ActivityInfo ai = new ActivityInfo();
        ai.packageName = MODULE_PACKAGE;
        ai.name = "com.fgcam.MainActivity";
        ai.exported = true;
        info.activityInfo = ai;
        return info;
    }

    /**
     * Intent camera mock: intercept ACTION_IMAGE_CAPTURE launches and deliver 1000.bmp as
     * the captured photo without opening the system camera app.
     */
    private boolean handleIntentCameraMock(android.app.Activity activity, Object[] args) {
        if (activity == null || args == null) {
            return false;
        }
        if (hasConfig("disable.jpg") || hasConfig("no_intent_mock.jpg")) {
            return false;
        }
        Intent intent = null;
        int requestCode = -1;
        boolean requestCodeFound = false;
        for (Object arg : args) {
            if (arg instanceof Intent) {
                intent = (Intent) arg;
            } else if (!requestCodeFound && arg instanceof Integer) {
                requestCode = (Integer) arg;
                requestCodeFound = true;
            }
        }
        if (intent == null || !requestCodeFound || !isCameraCaptureAction(intent.getAction())) {
            return false;
        }
        Context ctx = activity.getApplicationContext();
        if (ctx == null) {
            ctx = activity;
        }
        initContextIfNeeded(ctx, currentPackageName);
        Bitmap bmp = getBMP("1000.bmp");
        if (bmp == null) {
            return false;
        }
        Uri output = null;
        try {
            output = intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        } catch (Throwable ignored) {
        }
        Intent resultData = new Intent();
        if (output != null) {
            try (OutputStream out = ctx.getContentResolver().openOutputStream(output, "w")) {
                if (out == null) {
                    return false;
                }
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, out);
                out.flush();
            } catch (Throwable t) {
                XposedBridge.log(TAG + " [intent-mock] output write failed: " + t);
                return false;
            }
        } else {
            Bitmap thumb = bmp;
            int maxSide = Math.max(bmp.getWidth(), bmp.getHeight());
            if (maxSide > 1024) {
                float factor = 1024f / maxSide;
                thumb = scaleBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * factor)),
                        Math.max(1, Math.round(bmp.getHeight() * factor)));
            }
            resultData.putExtra("data", thumb);
        }
        final int finalRequestCode = requestCode;
        final Intent finalResult = resultData;
        XposedBridge.log(TAG + " [intent-mock] ACTION_IMAGE_CAPTURE mocked, output=" + output);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                XposedHelpers.callMethod(activity, "onActivityResult", finalRequestCode, -1, finalResult);
            } catch (Throwable t) {
                XposedBridge.log(TAG + " [intent-mock-result] " + t);
            }
        }, 150);
        return true;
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
        File appExt = appCtx.getExternalFilesDir(null);
        perAppDirPath = appExt != null ? new File(appExt, "Camera1").getAbsolutePath() : null;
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

    private boolean isImagePreviewEnabled() {
        return hasConfig("preview_image.jpg") && hasConfig("1000.bmp");
    }

    private ImageSurfaceRenderer startImageRenderer(Surface surface) {
        try {
            if (surface == null || !surface.isValid()) {
                return null;
            }
            Bitmap bmp = getBMP("1000.bmp");
            if (bmp == null) {
                return null;
            }
            int maxSide = Math.max(bmp.getWidth(), bmp.getHeight());
            if (maxSide > 2048) {
                float factor = 2048f / maxSide;
                bmp = scaleBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * factor)),
                        Math.max(1, Math.round(bmp.getHeight() * factor)));
            }
            ImageSurfaceRenderer renderer = new ImageSurfaceRenderer(surface, bmp, isFrontMirrorActive());
            renderer.start();
            XposedBridge.log(TAG + " [image-preview] renderer started " + surface);
            return renderer;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [image-preview] " + t);
            return null;
        }
    }

    private static void stopImageRenderer(ImageSurfaceRenderer renderer) {
        if (renderer != null) {
            try {
                renderer.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean useGlVideoPreview() {
        return isFrontMirrorActive() || hasConfig("preview_crop.jpg");
    }

    private VideoSurfaceRenderer startVideoRenderer(Surface surface, VideoSource source, boolean playSound) {
        try {
            if (surface == null || !surface.isValid() || source == null) {
                return null;
            }
            VideoSurfaceRenderer renderer = new VideoSurfaceRenderer(surface, source.path, source.uri,
                    getAppContext(), isFrontMirrorActive(), hasConfig("preview_crop.jpg"), playSound);
            renderer.start();
            logOnce("video-gl-start", TAG + " [video-gl] renderer started");
            return renderer;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [video-gl] " + t);
            return null;
        }
    }

    private static void stopVideoRenderer(VideoSurfaceRenderer renderer) {
        if (renderer != null) {
            try {
                renderer.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    private byte[] imagePreviewFrame() {
        if (previewWidth <= 0 || previewHeight <= 0) {
            return null;
        }
        byte[] yuv = getCachedYuv(previewWidth, previewHeight, imageSourceStamp());
        if (yuv == null) {
            yuv = new byte[previewWidth * previewHeight * 3 / 2];
            Arrays.fill(yuv, (byte) 0x80);
        }
        return yuv;
    }

    private VideoSource resolveVideoSource() {
        if (!hasConfig("virtual.mp4")) {
            return null;
        }
        if (perAppDirPath != null) {
            File perApp = new File(perAppDirPath, "virtual.mp4");
            if (perApp.exists() && (isPrivateDirMode() || canReadFile(perApp))) {
                return new VideoSource(perApp.getAbsolutePath(), null);
            }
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
                if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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

        try {
            XposedBridge.hookAllMethods(android.hardware.Camera.class, "open", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.args != null && param.args.length == 1 && param.args[0] instanceof Integer) {
                            android.hardware.Camera.CameraInfo info = new android.hardware.Camera.CameraInfo();
                            android.hardware.Camera.getCameraInfo((Integer) param.args[0], info);
                            frontCameraActive = info.facing == android.hardware.Camera.CameraInfo.CAMERA_FACING_FRONT;
                        } else {
                            frontCameraActive = false;
                        }
                    } catch (Throwable ignored) {
                        frontCameraActive = false;
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [hook-skip] Camera.open: " + t);
        }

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

        try {
            XposedBridge.hookAllMethods(android.app.Activity.class, "startActivityForResult", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof android.app.Activity
                                && handleIntentCameraMock((android.app.Activity) param.thisObject, param.args)) {
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " [intent-mock] " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [hook-skip] Activity.startActivityForResult: " + t);
        }

        try {
            XposedBridge.hookAllMethods(android.content.Intent.class, "resolveActivity", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Intent intent = (Intent) param.thisObject;
                        if (param.getResult() == null && intent != null
                                && isCameraCaptureAction(intent.getAction())
                                && !hasConfig("disable.jpg") && !hasConfig("no_intent_mock.jpg")) {
                            param.setResult(dummyCameraResolveInfo());
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [hook-skip] Intent.resolveActivity: " + t);
        }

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
                boolean imagePreview = isImagePreviewEnabled();
                if (!hasConfig("virtual.mp4") && !imagePreview) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                VideoSource source = imagePreview ? null : resolveVideoSource();
                if (!imagePreview && source == null) {
                    showToastIfAllowed(msgMissingVideo(videoPath));
                    return;
                }
                audioPlaying = false;
                XposedBridge.log(TAG + " 开始预览" + (imagePreview ? "（图片）" : ""));
                c1StartCamera = (Camera) param.thisObject;
                boolean playSound = hasConfig("no-silent.jpg");

                if (c1PreviewHolder != null) {
                    releasePlayer(c1HolderPlayer);
                    c1HolderPlayer = null;
                    stopImageRenderer(c1HolderImageRenderer);
                    c1HolderImageRenderer = null;
                    stopVideoRenderer(c1HolderVideoRenderer);
                    c1HolderVideoRenderer = null;
                    Surface holderSurface = c1PreviewHolder.getSurface();
                    if (holderSurface == null || !holderSurface.isValid()) {
                        return;
                    }
                    if (imagePreview) {
                        c1HolderImageRenderer = startImageRenderer(holderSurface);
                    } else if (useGlVideoPreview()) {
                        c1HolderVideoRenderer = startVideoRenderer(holderSurface, source, playSound);
                    } else {
                        c1HolderPlayer = new MediaPlayer();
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
                    c1MediaPlayer = null;
                    stopImageRenderer(c1TextureImageRenderer);
                    c1TextureImageRenderer = null;
                    stopVideoRenderer(c1TextureVideoRenderer);
                    c1TextureVideoRenderer = null;
                    if (imagePreview) {
                        c1TextureImageRenderer = startImageRenderer(mSurface);
                    } else if (useGlVideoPreview()) {
                        c1TextureVideoRenderer = startVideoRenderer(mSurface, source, playSound);
                    } else {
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
            }
        });

        tryHook("android.hardware.Camera", lpparam.classLoader, "setPreviewDisplay", SurfaceHolder.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log(TAG + " 添加Surfaceview预览");
                if (hasConfig("disable.jpg")) {
                    return;
                }
                if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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
                if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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
                ReaderSpec targetSpec = readerSurfaceSpecs.get(target);
                if (targetSpec != null) {
                    if (isFakeableReaderFormat(targetSpec.format)) {
                        // Keep the reader surface in the request so the HAL can satisfy still-capture
                        // templates (JPEG/YUV streams). The app gets synthesized images on acquire.
                        return;
                    }
                    // ImageReader with a format we cannot feed (e.g. PRIVATE): its images are
                    // faked on acquire; never attach a decoder/MediaPlayer surface to it.
                    XposedBridge.log(TAG + " 忽略不支持的渲染器：" + targetSpec.format);
                    param.args[0] = c2VirtualSurface;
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
                XposedBridge.log(TAG + " 添加目标：" + target.toString() + " -> " + (isReader ? "reader" : "preview"));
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
                if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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
                if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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

        XC_MethodHook acquireHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (shadowReaders.contains(param.thisObject)) {
                    return;
                }
                if (!hookedReaders.containsKey(param.thisObject)) {
                    return;
                }
                ensureRuntimeImageClasses();
                Object real = param.getResult();
                if (real instanceof Image) {
                    Image img = (Image) real;
                    ReaderSpec spec = hookedReaders.get(param.thisObject);
                    Image result = injectImage(img, spec);
                    if (result != null) {
                        if (result != img) {
                            try {
                                img.close();
                            } catch (Throwable ignored) {
                            }
                        }
                        // The app receives either the real Image with our content written in
                        // place, or a shadow-reader image containing our JPEG.
                        param.setResult(result);
                        return;
                    }
                    try {
                        img.close();
                    } catch (Throwable ignored) {
                    }
                }
                Image fake = createFakeImage((ImageReader) param.thisObject);
                if (fake != null) {
                    param.setResult(fake);
                }
            }
        };
        tryHook(ImageReader.class, "acquireLatestImage", acquireHook);
        tryHook(ImageReader.class, "acquireNextImage", acquireHook);

        tryHook("android.hardware.camera2.CameraCaptureSession.CaptureCallback", lpparam.classLoader, "onCaptureFailed",
                CameraCaptureSession.class, CaptureRequest.class, CaptureFailure.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        XposedBridge.log(TAG + " onCaptureFailed reason=" + ((CaptureFailure) param.args[2]).getReason());
                    }
                });
    }

    private class ImageReaderHook extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            if (creatingShadowReader) {
                return;
            }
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
            if (creatingShadowReader) {
                if (result instanceof ImageReader) {
                    shadowReaders.add((ImageReader) result);
                }
                return;
            }
            if (result instanceof ImageReader) {
                ImageReader reader = (ImageReader) result;
                int format = (int) param.args[2];
                ReaderSpec spec = new ReaderSpec((int) param.args[0], (int) param.args[1], format);
                hookedReaders.put(reader, spec);
                try {
                    Surface surface = reader.getSurface();
                    if (surface != null) {
                        readerSurfaceSpecs.put(surface, spec);
                        boolean fakeable = format == ImageFormat.JPEG || format == ImageFormat.YUV_420_888 || format == ImageFormat.NV21;
                        if (fakeable) {
                            readerSurfaces.add(surface);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void ensureRuntimeImageClasses() {
        if (runtimeImageClass != null && runtimePlaneClass != null) {
            return;
        }
        try {
            Class<?> imageClass = Class.forName("android.media.ImageReader$SurfaceImage");
            Class<?> planeClass = Class.forName("android.media.ImageReader$SurfaceImage$SurfacePlane");
            runtimeImageClass = imageClass;
            runtimePlaneClass = planeClass;
            XposedBridge.log(TAG + " [fake-image] resolved " + imageClass.getSimpleName());
            hookFakeImageMethods(imageClass, planeClass);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [fake-image] class lookup failed: " + t);
        }
    }

    private static Object allocateInstance(Class<?> clazz) throws Exception {
        try {
            java.lang.reflect.Constructor<?> ctor = clazz.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            Class<?>[] types = ctor.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) {
                if (types[i] == int.class) args[i] = 0;
                else if (types[i] == long.class) args[i] = 0L;
                else if (types[i] == boolean.class) args[i] = false;
                else args[i] = null;
            }
            try {
                return ctor.newInstance(args);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        return null;
    }

    private void hookFakeImageMethods(Class<?> imageClass, Class<?> planeClass) {
        try {
            // Image level (may be inherited from Image base class).
            hookGetter(Image.class, "getWidth", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.width); return true; }
                return false;
            });
            hookGetter(Image.class, "getHeight", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.height); return true; }
                return false;
            });
            hookGetter(Image.class, "getFormat", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.format); return true; }
                return false;
            });
            hookGetter(imageClass, "getFormat", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.format); return true; }
                return false;
            });
            hookGetter(imageClass, "getWidth", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.width); return true; }
                return false;
            });
            hookGetter(imageClass, "getHeight", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.height); return true; }
                return false;
            });
            hookGetter(Image.class, "getPlanes", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.planes); return true; }
                return false;
            });
            hookGetter(imageClass, "getPlanes", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.planes); return true; }
                return false;
            });
            hookGetter(Image.class, "getTimestamp", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.timestamp); return true; }
                return false;
            });
            hookGetter(imageClass, "getTimestamp", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(d.timestamp); return true; }
                return false;
            });
            hookGetter(Image.class, "getCropRect", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(new Rect(0, 0, d.width, d.height)); return true; }
                return false;
            });
            hookGetter(imageClass, "getCropRect", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(new Rect(0, 0, d.width, d.height)); return true; }
                return false;
            });
            hookGetter(Image.class, "close", param -> {
                if (fakeImageData.remove(param.thisObject) != null) {
                    param.setResult(null);
                    return true;
                }
                return false;
            });
            hookGetter(imageClass, "close", param -> {
                if (fakeImageData.remove(param.thisObject) != null) {
                    param.setResult(null);
                    return true;
                }
                return false;
            });
            hookGetter(Image.class, "getDataSpace", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(0); return true; }
                return false;
            });
            hookGetter(imageClass, "getDataSpace", param -> {
                FakeImageData d = fakeImageData.get(param.thisObject);
                if (d != null) { param.setResult(0); return true; }
                return false;
            });
            hookGetter(Image.class, "setCropRect", param -> {
                if (fakeImageData.containsKey(param.thisObject)) { param.setResult(null); return true; }
                return false;
            });
            hookGetter(imageClass, "setCropRect", param -> {
                if (fakeImageData.containsKey(param.thisObject)) { param.setResult(null); return true; }
                return false;
            });
            hookGetter(Image.class, "setTimestamp", param -> {
                if (fakeImageData.containsKey(param.thisObject)) { param.setResult(null); return true; }
                return false;
            });
            hookGetter(imageClass, "setTimestamp", param -> {
                if (fakeImageData.containsKey(param.thisObject)) { param.setResult(null); return true; }
                return false;
            });

            // Plane level: SurfacePlane getters read fields, but hook for safety.
            if (planeClass != null) {
                hookGetter(planeClass, "getBuffer", param -> {
                    try {
                        java.lang.reflect.Field f = planeClass.getDeclaredField("mBuffer");
                        f.setAccessible(true);
                        param.setResult(f.get(param.thisObject));
                        return true;
                    } catch (Throwable ignored) { return false; }
                });
                hookGetter(planeClass, "getRowStride", param -> {
                    try {
                        java.lang.reflect.Field f = planeClass.getDeclaredField("mRowStride");
                        f.setAccessible(true);
                        param.setResult(f.getInt(param.thisObject));
                        return true;
                    } catch (Throwable ignored) { return false; }
                });
                hookGetter(planeClass, "getPixelStride", param -> {
                    try {
                        java.lang.reflect.Field f = planeClass.getDeclaredField("mPixelStride");
                        f.setAccessible(true);
                        param.setResult(f.getInt(param.thisObject));
                        return true;
                    } catch (Throwable ignored) { return false; }
                });
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [fake-image] hook methods failed: " + t);
        }
    }

    private interface FakeGetter {
        boolean apply(XC_MethodHook.MethodHookParam param);
    }

    private void hookGetter(Class<?> clazz, String name, FakeGetter getter) {
        try {
            XposedHelpers.findAndHookMethod(clazz, name, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (getter.apply(param)) {
                            // setResult() before the original runs skips the original method.
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private Object buildFakePlane(byte[] bytes, int rowStride, int pixelStride) throws Exception {
        Class<?> planeClass = runtimePlaneClass;
        if (planeClass == null) {
            return null;
        }
        Object plane = allocateViaUnsafe(planeClass);
        if (plane == null) {
            return null;
        }
        setField(planeClass, plane, "mBuffer", ByteBuffer.wrap(bytes), "mByteBuffer");
        setField(planeClass, plane, "mRowStride", rowStride);
        setField(planeClass, plane, "mPixelStride", pixelStride);
        return plane;
    }

    private static Object allocateViaUnsafe(Class<?> clazz) throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        java.lang.reflect.Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        java.lang.reflect.Method allocateInstance = unsafeClass.getMethod("allocateInstance", Class.class);
        return allocateInstance.invoke(unsafe, clazz);
    }

    private static void setField(Class<?> clazz, Object obj, String name, Object value, String... alternatives) {
        String[] names = new String[alternatives.length + 1];
        names[0] = name;
        System.arraycopy(alternatives, 0, names, 1, alternatives.length);
        Class<?> c = clazz;
        while (c != null) {
            for (String n : names) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    f.set(obj, value);
                    return;
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
    }

    private static long imageSourceStamp() {
        try {
            File f = publicFile("1000.bmp");
            long a = f.exists() ? f.lastModified() : 0L;
            if (videoPath != null) {
                File g = new File(videoPath, "1000.bmp");
                if (g.exists()) {
                    a = Math.max(a, g.lastModified());
                }
            }
            return a;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static final int[] JPEG_QUALITIES = {100, 92, 85, 75, 65, 50, 35, 20};

    private static final class CachedJpegList {
        final java.util.List<byte[]> candidates;
        final long sourceStamp;

        CachedJpegList(java.util.List<byte[]> candidates, long sourceStamp) {
            this.candidates = candidates;
            this.sourceStamp = sourceStamp;
        }
    }

    /**
     * Returns the highest-quality JPEG encoding of 1000.bmp at the given size that fits in
     * {@code capacity} bytes. Images are cached per size and regenerated when the source changes.
     */
    private byte[] getCachedJpegFitting(int width, int height, long stamp, int capacity) {
        boolean mirror = isFrontMirrorActive();
        String key = (mirror ? "mjpeg:" : "jpeg:") + width + "x" + height;
        CachedJpegList cached = jpegCache.get(key);
        boolean fits = false;
        if (cached != null && cached.sourceStamp == stamp) {
            for (byte[] candidate : cached.candidates) {
                if (candidate.length + 8 <= capacity) {
                    fits = true;
                    break;
                }
            }
        }
        if (cached == null || cached.sourceStamp != stamp || !fits) {
            Bitmap pict = getBMP("1000.bmp");
            if (pict == null) {
                return null;
            }
            Bitmap scaled = scaleBitmap(pict, width, height);
            if (mirror) {
                scaled = mirrorBitmap(scaled);
            }
            java.util.List<byte[]> candidates = new ArrayList<>();
            for (int quality : JPEG_QUALITIES) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out);
                byte[] bytes = out.toByteArray();
                candidates.add(bytes);
                if (bytes.length + 8 <= capacity) {
                    break;
                }
            }
            cached = new CachedJpegList(candidates, stamp);
            jpegCache.put(key, cached);
        }
        byte[] best = null;
        for (byte[] candidate : cached.candidates) {
            if (candidate.length <= capacity) {
                best = candidate;
                if (candidate.length + 8 <= capacity) {
                    break;
                }
            }
        }
        return best;
    }

    private byte[] getCachedJpeg(int width, int height, long stamp) {
        boolean mirror = isFrontMirrorActive();
        String key = (mirror ? "mjpeg:" : "jpeg:") + width + "x" + height;
        CachedJpegList cached = jpegCache.get(key);
        if (cached == null || cached.sourceStamp != stamp) {
            Bitmap pict = getBMP("1000.bmp");
            if (pict == null) {
                return null;
            }
            pict = scaleBitmap(pict, width, height);
            if (mirror) {
                pict = mirrorBitmap(pict);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            pict.compress(Bitmap.CompressFormat.JPEG, 100, out);
            cached = new CachedJpegList(Collections.singletonList(out.toByteArray()), stamp);
            jpegCache.put(key, cached);
        }
        return cached.candidates.get(0);
    }

    private byte[] getCachedYuv(int width, int height, long stamp) {
        boolean mirror = isFrontMirrorActive();
        String key = (mirror ? "myuv:" : "yuv:") + width + "x" + height;
        CachedBytes cached = fakeBytesCache.get(key);
        if (cached == null || cached.sourceStamp != stamp) {
            Bitmap pict = getBMP("1000.bmp");
            byte[] yuv;
            if (pict != null) {
                pict = scaleBitmap(pict, width, height);
                if (mirror) {
                    pict = mirrorBitmap(pict);
                }
                yuv = getYUVByBitmap(pict);
            } else {
                yuv = new byte[width * height * 3 / 2];
                java.util.Arrays.fill(yuv, (byte) 0x80);
            }
            if (yuv == null) {
                return null;
            }
            cached = new CachedBytes(yuv, stamp);
            fakeBytesCache.put(key, cached);
        }
        return cached.bytes;
    }

    /**
     * In-place buffer injection: keep the real Image returned by the camera
     * (so HAL state, buffer ownership and getters stay valid) and overwrite its plane buffers
     * with the replacement JPEG/YUV data. When the real JPEG buffer is too small for any
     * quality level, fall back to a shadow ImageWriter/ImageReader image.
     *
     * @return the Image to hand back to the app (the real image, a shadow image, or null to
     * let the caller fall back to the synthetic image)
     */
    private Image injectImage(Image img, ReaderSpec spec) {
        try {
            if (img == null || hasConfig("disable.jpg") || hasConfig("no_fake_image.jpg")) {
                return null;
            }
            int format = spec != null ? spec.format : img.getFormat();
            int width = spec != null ? spec.width : img.getWidth();
            int height = spec != null ? spec.height : img.getHeight();
            long stamp = imageSourceStamp();
            Image.Plane[] planes = img.getPlanes();
            if (planes == null || planes.length == 0 || planes[0] == null) {
                return null;
            }
            if (format == ImageFormat.JPEG) {
                ByteBuffer buf = planes[0].getBuffer();
                int capacity = buf.capacity();
                byte[] jpeg = getCachedJpegFitting(width, height, stamp, capacity);
                if (jpeg == null) {
                    Image shadow = acquireShadowJpegImage(width, height, stamp);
                    if (shadow != null) {
                        logOnce("shadow:" + width + "x" + height, TAG + " [inject-real] shadow reader used for " + width + "x" + height + " cap=" + capacity);
                    }
                    return shadow;
                }
                buf.clear();
                buf.put(jpeg);
                int remainder = capacity - jpeg.length;
                if (remainder >= 8) {
                    byte[] zeros = new byte[Math.min(remainder, 64 * 1024)];
                    int left = remainder;
                    while (left > 0) {
                        int chunk = Math.min(left, zeros.length);
                        buf.put(zeros, 0, chunk);
                        left -= chunk;
                    }
                    // 8-byte trailer with the payload size.
                    buf.position(capacity - 8);
                    buf.order(java.nio.ByteOrder.LITTLE_ENDIAN);
                    buf.putShort((short) 0x00FF);
                    buf.putShort((short) 0);
                    buf.putInt(jpeg.length);
                }
                buf.position(0);
                logOnce("jpeg:" + width + "x" + height + ":" + capacity,
                        TAG + " [inject-real] JPEG " + width + "x" + height + " jpeg=" + jpeg.length + " cap=" + capacity);
                return img;
            }
            if (format == ImageFormat.YUV_420_888 && planes.length >= 3) {
                byte[] yuv = getCachedYuv(width, height, stamp);
                logOnce("yuv:" + width + "x" + height + ":" + planes[0].getRowStride() + ":" + planes[0].getPixelStride(),
                        TAG + " [inject-real] YUV " + width + "x" + height + " stride=" + planes[0].getRowStride() + "/" + planes[0].getPixelStride());
                if (yuv == null) {
                    return null;
                }
                int ySize = width * height;
                int cWidth = Math.max(1, width / 2);
                int cHeight = Math.max(1, height / 2);
                Image.Plane yPlane = planes[0];
                Image.Plane uPlane = planes[1];
                Image.Plane vPlane = planes[2];
                int yRowStride = yPlane.getRowStride();
                int yPixelStride = yPlane.getPixelStride();
                ByteBuffer yBuf = yPlane.getBuffer();
                if (yPixelStride == 1) {
                    for (int row = 0; row < height; row++) {
                        int off = row * width;
                        int pos = row * yRowStride;
                        if (pos + width > yBuf.capacity()) {
                            return null;
                        }
                        yBuf.position(pos);
                        yBuf.put(yuv, off, Math.min(width, ySize - off));
                    }
                } else {
                    return null;
                }
                int uRowStride = uPlane.getRowStride();
                int uPixelStride = uPlane.getPixelStride();
                int vRowStride = vPlane.getRowStride();
                int vPixelStride = vPlane.getPixelStride();
                ByteBuffer uBuf = uPlane.getBuffer();
                ByteBuffer vBuf = vPlane.getBuffer();
                int chromaOffset = ySize;
                int cSize = cWidth * cHeight;
                if (uPixelStride == 1 && vPixelStride == 1) {
                    for (int row = 0; row < cHeight; row++) {
                        for (int col = 0; col < cWidth; col++) {
                            int idx = row * cWidth + col;
                            int src = chromaOffset + idx * 2;
                            if (src + 1 >= yuv.length) {
                                break;
                            }
                            uBuf.position(row * uRowStride + col);
                            uBuf.put(yuv[src + 1]);
                            vBuf.position(row * vRowStride + col);
                            vBuf.put(yuv[src]);
                        }
                    }
                } else if (uPixelStride == 2 && vPixelStride == 2) {
                    for (int row = 0; row < cHeight; row++) {
                        for (int col = 0; col < cWidth; col++) {
                            int idx = row * cWidth + col;
                            int src = chromaOffset + idx * 2;
                            if (src + 1 >= yuv.length) {
                                break;
                            }
                            int pos = row * uRowStride + col * 2;
                            uBuf.position(pos);
                            uBuf.put(yuv[src + 1]);
                            vBuf.position(pos);
                            vBuf.put(yuv[src]);
                        }
                    }
                } else {
                    return null;
                }
                yBuf.position(0);
                uBuf.position(0);
                vBuf.position(0);
                return img;
            }
            logOnce("unsupported:" + format + ":" + width + "x" + height,
                    TAG + " [inject-real] unsupported format=" + format + " planes=" + planes.length + " " + width + "x" + height);
            return null;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [inject-real-image] " + t);
            return null;
        }
    }

    private void logOnce(String key, String message) {
        if (loggedOnce.add(key)) {
            XposedBridge.log(message);
        }
    }

    /**
     * Shadow path: when the app's real JPEG ImageReader buffer is too small for the
     * mock JPEG, write it into a shadow ImageReader/ImageWriter of the same size and return
     * that image instead (the real image is closed by the caller).
     */
    private Image acquireShadowJpegImage(int width, int height, long stamp) {
        try {
            byte[] jpeg = getCachedJpeg(width, height, stamp);
            if (jpeg == null) {
                return null;
            }
            String key = width + "x" + height;
            ShadowPair pair = shadowPairCache.get(key);
            if (pair == null) {
                creatingShadowReader = true;
                try {
                    ImageReader reader = ImageReader.newInstance(width, height, ImageFormat.JPEG, 2);
                    ImageWriter writer = ImageWriter.newInstance(reader.getSurface(), 2);
                    pair = new ShadowPair(reader, writer);
                } finally {
                    creatingShadowReader = false;
                }
                shadowPairCache.put(key, pair);
            }
            Image input = pair.writer.dequeueInputImage();
            if (input == null) {
                return null;
            }
            ByteBuffer buf = input.getPlanes()[0].getBuffer();
            if (buf.capacity() < jpeg.length) {
                try {
                    input.close();
                } catch (Throwable ignored) {
                }
                return null;
            }
            buf.clear();
            buf.put(jpeg);
            buf.position(0);
            pair.writer.queueInputImage(input);
            return pair.reader.acquireLatestImage();
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [shadow-reader] " + t);
            return null;
        }
    }

    private Image createFakeImage(ImageReader reader) {
        try {
            if (reader == null || hasConfig("disable.jpg") || hasConfig("no_fake_image.jpg")) {
                return null;
            }
            if (runtimeImageClass == null || runtimePlaneClass == null) {
                return null;
            }
            ReaderSpec spec = hookedReaders.get(reader);
            int format = spec != null ? spec.format : ImageFormat.YUV_420_888;
            int width = spec != null ? spec.width : reader.getWidth();
            int height = spec != null ? spec.height : reader.getHeight();
            long stamp = imageSourceStamp();
            Object[] planes;
            if (format != ImageFormat.JPEG && format != ImageFormat.YUV_420_888 && format != ImageFormat.NV21) {
                byte[] dummy = new byte[Math.max(1, width * height)];
                planes = new Object[]{buildFakePlane(dummy, width, 1)};
            } else if (format == ImageFormat.JPEG) {
                byte[] jpeg = getCachedJpeg(width, height, stamp);
                if (jpeg == null) {
                    return null;
                }
                planes = new Object[]{buildFakePlane(jpeg, jpeg.length, 1)};
            } else {
                byte[] yuv = getCachedYuv(width, height, stamp);
                if (yuv == null) {
                    return null;
                }
                int ySize = width * height;
                int cWidth = Math.max(1, width / 2);
                int cHeight = Math.max(1, height / 2);
                int cSize = cWidth * cHeight;
                byte[] yPlane = new byte[ySize];
                System.arraycopy(yuv, 0, yPlane, 0, Math.min(ySize, yuv.length));
                byte[] uPlane = new byte[cSize];
                byte[] vPlane = new byte[cSize];
                int offset = ySize;
                for (int i = 0; i < cSize; i++) {
                    int src = offset + i * 2;
                    if (src + 1 < yuv.length) {
                        vPlane[i] = yuv[src];
                        uPlane[i] = yuv[src + 1];
                    }
                }
                planes = new Object[]{
                        buildFakePlane(yPlane, width, 1),
                        buildFakePlane(uPlane, cWidth, 1),
                        buildFakePlane(vPlane, cWidth, 1)
                };
            }
            Object planeArray = java.lang.reflect.Array.newInstance(Image.Plane.class, planes.length);
            for (int i = 0; i < planes.length; i++) {
                java.lang.reflect.Array.set(planeArray, i, planes[i]);
            }
            Class<?> imageClass = runtimeImageClass;
            Object image = allocateViaUnsafe(imageClass);
            if (image == null) {
                return null;
            }
            Image.Plane[] typedPlanes = new Image.Plane[planes.length];
            for (int i = 0; i < planes.length; i++) {
                typedPlanes[i] = (Image.Plane) planes[i];
            }
            fakeImageData.put(image, new FakeImageData(width, height, format, typedPlanes, System.nanoTime()));
            setField(imageClass, image, "mWidth", width);
            setField(imageClass, image, "mHeight", height);
            setField(imageClass, image, "mFormat", format);
            setField(imageClass, image, "mTimestamp", System.nanoTime());
            setField(imageClass, image, "mPlanes", planeArray);
            setField(imageClass, image, "mCropRect", new Rect(0, 0, width, height));
            setField(imageClass, image, "mIsImageValid", true);
            setField(imageClass, image, "this$0", reader);
            setField(imageClass, image, "mDataSpace", 0);
            setField(imageClass, image, "mNativeBuffer", 0L);
            setField(imageClass, image, "mTransform", 0);
            return (Image) image;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " [fake-image] " + t);
            return null;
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
            if (intent.getBooleanExtra(EXTRA_PUSH_CLEAR, false)) {
                boolean cleared = false;
                String[] clearNames = {"virtual.mp4", "1000.bmp", "no-silent.jpg", "private_dir.jpg",
                        "no_toast.jpg", "preview_image.jpg", "preview_crop.jpg", "mirror_front.jpg", "disable.jpg", "force_show.jpg", "has_shown"};
                for (String n : clearNames) {
                    File f = new File(cameraDir, n);
                    if (f.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                        cleared = true;
                    }
                }
                XposedBridge.log(TAG + " cleared private overrides: " + cameraDir + " changed=" + cleared);
                fileCache.clear();
                shownToasts.remove(msgOverridesCleared());
                showToastIfAllowed(msgOverridesCleared());
                return;
            }
            boolean any = false;
            any |= copyUriToFile(ctx, intent.getStringExtra(EXTRA_PUSH_VIDEO), new File(cameraDir, "virtual.mp4"));
            any |= copyUriToFile(ctx, intent.getStringExtra(EXTRA_PUSH_PHOTO), new File(cameraDir, "1000.bmp"));
            boolean markersChanged = false;
            String[] markers = {"no-silent.jpg", "private_dir.jpg", "no_toast.jpg",
                    "preview_image.jpg", "preview_crop.jpg", "mirror_front.jpg", "disable.jpg", "force_show.jpg"};
            for (String marker : markers) {
                String key = "com.fgcam.push.marker." + marker;
                if (!intent.hasExtra(key)) {
                    continue;
                }
                boolean enabled = intent.getBooleanExtra(key, false);
                File markerFile = new File(cameraDir, marker);
                try {
                    if (enabled) {
                        if (!markerFile.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            markerFile.createNewFile();
                            markersChanged = true;
                        }
                    } else if (markerFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        markerFile.delete();
                        markersChanged = true;
                    }
                } catch (Throwable t) {
                    XposedBridge.log(TAG + " [push-marker] " + marker + ": " + t);
                }
            }
            if (any || markersChanged) {
                XposedBridge.log(TAG + " received media from FG Cam: " + cameraDir + " markersChanged=" + markersChanged);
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
        if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
            showToastIfAllowed(msgMissingVideo(videoPath));
            return;
        }
        try {
            if (param.args[0] instanceof String && param.thisObject != null) {
                Object manager = param.thisObject;
                Object characteristics = XposedHelpers.callMethod(manager, "getCameraCharacteristics", param.args[0]);
                if (characteristics instanceof CameraCharacteristics) {
                    Integer facing = ((CameraCharacteristics) characteristics)
                            .get(CameraCharacteristics.LENS_FACING);
                    frontCameraActive = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT;
                }
            }
        } catch (Throwable t) {
            frontCameraActive = false;
        }
        Class<?> callbackClass = callbackObj.getClass();
        c2StateCallbackClass = callbackClass;
        XposedBridge.log(TAG + " 初始化相机，类：" + callbackClass + " front=" + frontCameraActive);
        firstBuild = true;
        process_camera2_init(callbackClass);
    }

    private void process_camera2_play() {
        boolean imagePreview = isImagePreviewEnabled();
        VideoSource source = resolveVideoSource();
        if (source == null && !imagePreview) {
            return;
        }
        if (source != null && c2ReaderSurface != null) {
            ReaderSpec spec1 = readerSurfaceSpecs.get(c2ReaderSurface);
            int fmt1 = spec1 != null ? spec1.format : imageReaderFormat;
            stopDecoder(c2ReaderDecoder);
            c2ReaderDecoder = null;
            c2ReaderDecoder = new VideoToFrames();
            try {
                if (fmt1 == ImageFormat.JPEG) {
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

        if (source != null && c2ReaderSurface2 != null) {
            ReaderSpec spec2 = readerSurfaceSpecs.get(c2ReaderSurface2);
            int fmt2 = spec2 != null ? spec2.format : imageReaderFormat;
            stopDecoder(c2ReaderDecoder1);
            c2ReaderDecoder1 = null;
            c2ReaderDecoder1 = new VideoToFrames();
            try {
                if (fmt2 == ImageFormat.JPEG) {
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
            c2PreviewPlayer = null;
            stopImageRenderer(c2PreviewImageRenderer);
            c2PreviewImageRenderer = null;
            stopVideoRenderer(c2VideoRenderer);
            c2VideoRenderer = null;
            if (imagePreview) {
                c2PreviewImageRenderer = startImageRenderer(c2PreviewSurface);
            } else if (useGlVideoPreview()) {
                c2VideoRenderer = startVideoRenderer(c2PreviewSurface, source, playSound);
            } else {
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
        }

        if (c2PreviewSurface2 != null) {
            releasePlayer(c2PreviewPlayer2);
            c2PreviewPlayer2 = null;
            stopImageRenderer(c2PreviewImageRenderer2);
            c2PreviewImageRenderer2 = null;
            stopVideoRenderer(c2VideoRenderer2);
            c2VideoRenderer2 = null;
            if (imagePreview) {
                c2PreviewImageRenderer2 = startImageRenderer(c2PreviewSurface2);
            } else if (useGlVideoPreview()) {
                c2VideoRenderer2 = startVideoRenderer(c2PreviewSurface2, source, playSound);
            } else {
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
                stopImageRenderer(c2PreviewImageRenderer);
                c2PreviewImageRenderer = null;
                stopImageRenderer(c2PreviewImageRenderer2);
                c2PreviewImageRenderer2 = null;
                stopVideoRenderer(c2VideoRenderer);
                c2VideoRenderer = null;
                stopVideoRenderer(c2VideoRenderer2);
                c2VideoRenderer2 = null;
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
                if (!hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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
    private static boolean isFakeableReaderFormat(int format) {
        return format == ImageFormat.JPEG || format == ImageFormat.YUV_420_888 || format == ImageFormat.NV21;
    }

    private boolean isFakeableReaderSurface(Surface s) {
        ReaderSpec spec = s != null ? readerSurfaceSpecs.get(s) : null;
        return spec != null && isFakeableReaderFormat(spec.format);
    }

    private List<OutputConfiguration> buildFakeOutputConfigurations(List<OutputConfiguration> originals) {
        List<OutputConfiguration> result = new ArrayList<>();
        result.add(new OutputConfiguration(c2VirtualSurface));
        if (originals != null) {
            for (OutputConfiguration oc : originals) {
                try {
                    Surface s = oc != null ? oc.getSurface() : null;
                    if (s != null && isFakeableReaderSurface(s)) {
                        boolean dup = false;
                        for (OutputConfiguration r : result) {
                            if (r.getSurface() != null && r.getSurface().equals(s)) {
                                dup = true;
                                break;
                            }
                        }
                        if (!dup) {
                            result.add(oc);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return result;
    }

    private List<Surface> buildFakeSurfaces(List<Surface> originals) {
        List<Surface> result = new ArrayList<>();
        result.add(c2VirtualSurface);
        if (originals != null) {
            for (Surface s : originals) {
                if (s != null && isFakeableReaderSurface(s) && !result.contains(s)) {
                    result.add(s);
                }
            }
        }
        return result;
    }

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
                @SuppressWarnings("unchecked")
                List<Surface> originals = (List<Surface>) param.args[0];
                param.args[0] = buildFakeSurfaces(originals);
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
                        @SuppressWarnings("unchecked")
                        List<OutputConfiguration> originals = (List<OutputConfiguration>) param.args[0];
                        param.args[0] = buildFakeOutputConfigurations(originals);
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
                        @SuppressWarnings("unchecked")
                        List<Surface> originals = (List<Surface>) param.args[0];
                        param.args[0] = buildFakeSurfaces(originals);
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
                        @SuppressWarnings("unchecked")
                        List<Surface> originals = (List<Surface>) param.args[1];
                        param.args[1] = buildFakeSurfaces(originals);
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
                        @SuppressWarnings("unchecked")
                        List<OutputConfiguration> originals = (List<OutputConfiguration>) param.args[1];
                        param.args[1] = buildFakeOutputConfigurations(originals);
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
                    XposedBridge.log(TAG + " 执行了 createCaptureSession -5484987 surf=" + c2VirtualSurface);
                    originalSessionConfiguration = (SessionConfiguration) param.args[0];
                    fakeOutputConfiguration = new OutputConfiguration(c2VirtualSurface);
                    List<OutputConfiguration> fakeOutputs = buildFakeOutputConfigurations(
                            originalSessionConfiguration.getOutputConfigurations());
                    fakeSessionConfiguration = new SessionConfiguration(originalSessionConfiguration.getSessionType(),
                            fakeOutputs,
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
        if (!hasConfig("disable.jpg") && !hasConfig("virtual.mp4") && !isImagePreviewEnabled()) {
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
                    if (hasConfig("disable.jpg") || (!hasConfig("virtual.mp4") && !isImagePreviewEnabled())) {
                        return;
                    }
                    Camera localcam = (Camera) paramd.args[1];
                    byte[] target = (byte[]) paramd.args[0];
                    if (localcam == null || target == null) {
                        return;
                    }
                    if (localcam.equals(c1FrameCallbackCamera)) {
                        byte[] frame = isImagePreviewEnabled() ? imagePreviewFrame() : waitForFrame(1000);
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
                    if (hasConfig("disable.jpg") || (!hasConfig("virtual.mp4") && !isImagePreviewEnabled())) {
                        return;
                    }
                    if (isImagePreviewEnabled()) {
                        byte[] imageFrame = imagePreviewFrame();
                        if (imageFrame != null) {
                            System.arraycopy(imageFrame, 0, target, 0, Math.min(imageFrame.length, target.length));
                        }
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
            if (perAppDirPath != null) {
                File perAppFile = new File(perAppDirPath, name);
                if (perAppFile.exists() && (isPrivateDirMode() || canReadFile(perAppFile))) {
                    Bitmap bitmap = BitmapFactory.decodeFile(perAppFile.getAbsolutePath());
                    if (bitmap != null) {
                        return bitmap;
                    }
                }
            }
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
