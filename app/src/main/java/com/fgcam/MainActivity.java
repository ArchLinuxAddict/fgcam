package com.fgcam;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Configuration screen for FG Cam. Lets the user pick the replacement video and
 * photo (copied into {@code /sdcard/DCIM/Camera1}) and toggle the behaviour
 * switches, which are backed by marker files read by the hook at runtime.
 */
public class MainActivity extends Activity {

    private static final String TAG = "FGCam";
    private static final int REQUEST_LEGACY_STORAGE = 1;
    private static final int REQUEST_PICK_VIDEO = 10;
    private static final int REQUEST_PICK_PHOTO = 11;
    private static final String VIDEO_NAME = "virtual.mp4";
    private static final String PHOTO_NAME = "1000.bmp";
    private static final int COPY_BUFFER_SIZE = 64 * 1024;

    private Switch playSoundSwitch;
    private Switch forcePrivateDirSwitch;
    private Switch disableToastSwitch;
    private Switch imagePreviewSwitch;
    private TextView configHintView;
    private View configSection;
    private Button grantAccessButton;
    private Button pickVideoButton;
    private Button pickPhotoButton;
    private Button copyToAppButton;
    private Button clearMediaButton;
    private TextView videoStatusView;
    private TextView photoStatusView;
    private boolean permissionDialogShown = false;
    private boolean busy = false;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @SuppressWarnings("deprecation")
    private static File cameraDir() {
        File dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
        return new File(dcim, "Camera1");
    }

    private static File controlFile(String name) {
        return new File(cameraDir(), name);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyEdgeToEdgeInsets();

        playSoundSwitch = findViewById(R.id.switch3);
        forcePrivateDirSwitch = findViewById(R.id.switch4);
        disableToastSwitch = findViewById(R.id.switch5);
        imagePreviewSwitch = findViewById(R.id.switch6);
        configHintView = findViewById(R.id.config_hint);
        configSection = findViewById(R.id.config_section);
        grantAccessButton = findViewById(R.id.grant_access);
        pickVideoButton = findViewById(R.id.pick_video);
        pickPhotoButton = findViewById(R.id.pick_photo);
        copyToAppButton = findViewById(R.id.copy_to_app);
        clearMediaButton = findViewById(R.id.clear_media);
        videoStatusView = findViewById(R.id.video_status);
        photoStatusView = findViewById(R.id.photo_status);

        syncStateWithFiles();

        grantAccessButton.setOnClickListener(v -> requestPermission());
        pickVideoButton.setOnClickListener(v -> pickMedia(REQUEST_PICK_VIDEO, "video/*"));
        pickPhotoButton.setOnClickListener(v -> pickMedia(REQUEST_PICK_PHOTO, "image/*"));
        copyToAppButton.setOnClickListener(v -> pickTargetApp());
        clearMediaButton.setOnClickListener(v -> confirmClearMedia());

        bindSwitch(playSoundSwitch, "no-silent.jpg");
        bindSwitch(forcePrivateDirSwitch, "private_dir.jpg");
        bindSwitch(disableToastSwitch, "no_toast.jpg");
        bindSwitch(imagePreviewSwitch, "preview_image.jpg");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdownNow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncStateWithFiles();
        if (!hasPermission() && !permissionDialogShown) {
            permissionDialogShown = true;
            requestPermission();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_LEGACY_STORAGE) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_DENIED) {
            Toast.makeText(this, R.string.permission_lack_warn, Toast.LENGTH_SHORT).show();
        } else {
            ensureCameraDir();
        }
        syncStateWithFiles();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == REQUEST_PICK_VIDEO) {
            onMediaPicked(data.getData(), VIDEO_NAME, R.string.copy_done_video);
        } else if (requestCode == REQUEST_PICK_PHOTO) {
            onMediaPicked(data.getData(), PHOTO_NAME, R.string.copy_done_photo);
        }
    }

    private void pickTargetApp() {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        File video = controlFile(VIDEO_NAME);
        File photo = controlFile(PHOTO_NAME);
        if (!video.isFile() && !photo.isFile()) {
            Toast.makeText(this, R.string.copy_to_app_none, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent launcher = new Intent(Intent.ACTION_MAIN, null);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolveInfos = getPackageManager().queryIntentActivities(launcher, 0);
        Map<String, String> appsByLabel = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo info : resolveInfos) {
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            if (pkg == null || pkg.equals(getPackageName()) || appsByLabel.containsValue(pkg)) {
                continue;
            }
            CharSequence label = info.loadLabel(getPackageManager());
            appsByLabel.put(label != null ? label.toString() : pkg, pkg);
        }
        if (appsByLabel.isEmpty()) {
            Toast.makeText(this, R.string.copy_to_app_no_apps, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> labels = new ArrayList<>(appsByLabel.keySet());
        final List<String> packages = new ArrayList<>(appsByLabel.values());
        new AlertDialog.Builder(this)
                .setTitle(R.string.copy_to_app_title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which >= 0 && which < packages.size()) {
                        copyMediaToApp(packages.get(which), labels.get(which));
                    }
                })
                .setNegativeButton(R.string.negative, null)
                .show();
    }

    private void copyMediaToApp(String packageName, String label) {
        if (busy) {
            return;
        }
        boolean hasVideo = controlFile(VIDEO_NAME).isFile();
        boolean hasPhoto = controlFile(PHOTO_NAME).isFile();
        if (!hasVideo && !hasPhoto) {
            Toast.makeText(this, R.string.copy_to_app_none, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch == null) {
            Toast.makeText(this, getString(R.string.copy_to_app_failed, label), Toast.LENGTH_LONG).show();
            return;
        }
        Map<String, Boolean> markerState = currentMarkerState();
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        launch.putExtra("com.fgcam.push", true);
        if (hasVideo) {
            Uri uri = Uri.parse("content://" + FgcamProvider.AUTHORITY + "/" + VIDEO_NAME);
            grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            launch.putExtra("com.fgcam.push.video", uri.toString());
        }
        if (hasPhoto) {
            Uri uri = Uri.parse("content://" + FgcamProvider.AUTHORITY + "/" + PHOTO_NAME);
            grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            launch.putExtra("com.fgcam.push.photo", uri.toString());
        }
        putMarkerExtras(launch, markerState);
        try {
            Intent push = new Intent("com.fgcam.action.PUSH_MEDIA");
            push.setPackage(packageName);
            push.putExtra("com.fgcam.push", true);
            if (hasVideo) {
                push.putExtra("com.fgcam.push.video",
                        "content://" + FgcamProvider.AUTHORITY + "/" + VIDEO_NAME);
            }
            if (hasPhoto) {
                push.putExtra("com.fgcam.push.photo",
                        "content://" + FgcamProvider.AUTHORITY + "/" + PHOTO_NAME);
            }
            putMarkerExtras(push, markerState);
            sendBroadcast(push);
            startActivity(launch);
            getSharedPreferences("fgcam", MODE_PRIVATE).edit()
                    .putString("last_target_package", packageName)
                    .putString("last_target_label", label)
                    .apply();
            Toast.makeText(this, getString(R.string.copy_to_app_done, label), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Log.e(TAG, "Could not launch " + packageName, t);
            Toast.makeText(this, getString(R.string.copy_to_app_failed, label), Toast.LENGTH_LONG).show();
        }
    }

    private void pickMedia(int requestCode, String mimeType) {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType);
        try {
            startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.picker_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void onMediaPicked(Uri uri, String targetName, int doneMessage) {
        if (busy) {
            return;
        }
        ensureCameraDir();
        final File dir = cameraDir();
        if (!dir.isDirectory()) {
            Toast.makeText(this, R.string.copy_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        final String displayName = displayNameOf(uri);
        setBusy(true);
        setStatusView(targetName, R.string.copying);
        ioExecutor.execute(() -> {
            boolean ok = copyToCameraDir(uri, dir, targetName);
            mainHandler.post(() -> {
                setBusy(false);
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (ok) {
                    Toast.makeText(this, doneMessage, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, R.string.copy_failed, Toast.LENGTH_SHORT).show();
                }
                if (displayName != null) {
                    Log.i(TAG, "Replaced " + targetName + " from " + displayName);
                }
                syncStateWithFiles();
            });
        });
    }

    private boolean copyToCameraDir(Uri uri, File dir, String targetName) {
        File tmp = new File(dir, targetName + ".tmp");
        File target = new File(dir, targetName);
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return false;
            }
            try (OutputStream out = new FileOutputStream(tmp, false)) {
                byte[] buffer = new byte[COPY_BUFFER_SIZE];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }
            if (tmp.length() == 0) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            if (target.exists() && !target.delete()) {
                // Rename over an existing file works on most file systems; if delete fails
                // try the rename anyway and let it report the error.
                Log.w(TAG, "Could not delete old " + targetName);
            }
            if (!tmp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Copy failed for " + targetName, t);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
    }

    private String displayNameOf(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    return cursor.getString(index);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void setBusy(boolean value) {
        busy = value;
        pickVideoButton.setEnabled(!value);
        pickPhotoButton.setEnabled(!value);
    }

    private void setStatusView(String targetName, int stringRes) {
        TextView view = VIDEO_NAME.equals(targetName) ? videoStatusView : photoStatusView;
        if (view != null) {
            view.setText(stringRes);
        }
    }

    @SuppressWarnings("deprecation")
    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.root);
        if (root == null) {
            return;
        }
        final int basePadding = Math.round(16 * getResources().getDisplayMetrics().density);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(basePadding + left, basePadding + top,
                    basePadding + right, basePadding + bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    private void bindSwitch(Switch sw, String fileName) {
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) {
                return;
            }
            if (!hasPermission()) {
                requestPermission();
                syncStateWithFiles();
                return;
            }
            File file = controlFile(fileName);
            try {
                if (isChecked) {
                    ensureCameraDir();
                    if (!file.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        file.createNewFile();
                    }
                } else if (file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            } catch (IOException e) {
                Log.e(TAG, "Failed to update " + fileName, e);
                Toast.makeText(this, R.string.permission_lack_warn, Toast.LENGTH_SHORT).show();
            }
            syncStateWithFiles();
            syncMarkersToLastTarget();
        });
    }

    private void ensureCameraDir() {
        File dir = cameraDir();
        if (!dir.exists() && !dir.mkdirs()) {
            Log.w(TAG, "Unable to create " + dir);
        }
    }

    private void requestPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.permission_lack_warn)
                    .setMessage(R.string.permission_description)
                    .setNegativeButton(R.string.negative, (dialog, which) ->
                            Toast.makeText(this, R.string.permission_lack_warn, Toast.LENGTH_SHORT).show())
                    .setPositiveButton(R.string.positive, (dialog, which) -> openAllFilesAccessSettings())
                    .show();
        } else {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_DENIED
                    || checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_DENIED) {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.permission_lack_warn)
                        .setMessage(R.string.permission_description)
                        .setNegativeButton(R.string.negative, (dialog, which) ->
                                Toast.makeText(this, R.string.permission_lack_warn, Toast.LENGTH_SHORT).show())
                        .setPositiveButton(R.string.positive, (dialog, which) ->
                                requestPermissions(new String[]{
                                        Manifest.permission.READ_EXTERNAL_STORAGE,
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                                }, REQUEST_LEGACY_STORAGE))
                        .show();
            }
        }
    }

    private void openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        try {
            startActivity(permissionIntent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(permissionIntent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, null));
            } catch (ActivityNotFoundException ee) {
                Toast.makeText(this, R.string.permission_lack_warn, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static Intent permissionIntent(String action, Uri data) {
        Intent intent = new Intent(action);
        if (data != null) {
            intent.setData(data);
        }
        return intent;
    }

    private boolean hasPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_DENIED
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_DENIED;
    }

    private void syncStateWithFiles() {
        boolean granted = hasPermission();
        if (granted) {
            ensureCameraDir();
        }
        setSwitchSilently(playSoundSwitch, controlFile("no-silent.jpg").exists());
        setSwitchSilently(forcePrivateDirSwitch, controlFile("private_dir.jpg").exists());
        setSwitchSilently(disableToastSwitch, controlFile("no_toast.jpg").exists());
        setSwitchSilently(imagePreviewSwitch, controlFile("preview_image.jpg").exists());

        updateMediaStatus(videoStatusView, VIDEO_NAME, R.string.video_status, granted);
        updateMediaStatus(photoStatusView, PHOTO_NAME, R.string.photo_status, granted);

        if (configSection != null) {
            configSection.setAlpha(granted ? 1f : 0.45f);
        }
        if (grantAccessButton != null) {
            grantAccessButton.setVisibility(granted ? View.GONE : View.VISIBLE);
        }
        if (configHintView != null) {
            configHintView.setText(granted ? R.string.config_hint : R.string.config_none);
        }
        if (pickVideoButton != null) {
            pickVideoButton.setAlpha(granted ? 1f : 0.6f);
        }
        if (pickPhotoButton != null) {
            pickPhotoButton.setAlpha(granted ? 1f : 0.6f);
        }
    }

    private static final String[] MARKER_FILES = {"no-silent.jpg", "private_dir.jpg", "no_toast.jpg",
            "preview_image.jpg", "disable.jpg", "force_show.jpg"};

    private Map<String, Boolean> currentMarkerState() {
        Map<String, Boolean> state = new java.util.LinkedHashMap<>();
        for (String marker : MARKER_FILES) {
            state.put(marker, controlFile(marker).exists());
        }
        return state;
    }

    private static void putMarkerExtras(Intent intent, Map<String, Boolean> markerState) {
        for (Map.Entry<String, Boolean> entry : markerState.entrySet()) {
            intent.putExtra("com.fgcam.push.marker." + entry.getKey(), entry.getValue());
        }
    }

    /** Push current switch states to the last selected app without bringing it to the front. */
    private void syncMarkersToLastTarget() {
        SharedPreferences prefs = getSharedPreferences("fgcam", MODE_PRIVATE);
        String packageName = prefs.getString("last_target_package", null);
        if (packageName == null) {
            return;
        }
        try {
            Intent push = new Intent("com.fgcam.action.PUSH_MEDIA");
            push.setPackage(packageName);
            push.putExtra("com.fgcam.push", true);
            putMarkerExtras(push, currentMarkerState());
            sendBroadcast(push);
        } catch (Throwable t) {
            Log.w(TAG, "Marker sync failed", t);
        }
    }

    private void confirmClearMedia() {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.clear_media)
                .setMessage(R.string.clear_media_confirm)
                .setNegativeButton(R.string.negative, null)
                .setPositiveButton(R.string.positive, (dialog, which) -> clearSelectedMedia())
                .show();
    }

    private void clearSelectedMedia() {
        boolean removed = false;
        for (String name : new String[]{VIDEO_NAME, PHOTO_NAME}) {
            File file = controlFile(name);
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                removed = true;
            }
        }
        if (removed) {
            Toast.makeText(this, R.string.media_cleared, Toast.LENGTH_SHORT).show();
        }
        syncStateWithFiles();
    }

    private static String probeImageResolution(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (options.outWidth > 0 && options.outHeight > 0) {
                return options.outWidth + "\u00d7" + options.outHeight;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String probeVideoResolution(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if (width != null && height != null) {
                return width + "\u00d7" + height;
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private void updateMediaStatus(final TextView view, final String fileName, final int statusFormat, boolean granted) {
        if (view == null) {
            return;
        }
        if (!granted) {
            view.setText(R.string.config_none);
            return;
        }
        final File file = controlFile(fileName);
        if (file.isFile() && file.length() > 0) {
            final long length = file.length();
            final long lastModified = file.lastModified();
            final String sizeText = formatSize(length);
            view.setText(getString(statusFormat, fileName, sizeText));
            ioExecutor.execute(() -> {
                String resolution = fileName.equals(VIDEO_NAME)
                        ? probeVideoResolution(file) : probeImageResolution(file);
                if (resolution == null) {
                    return;
                }
                final String info = sizeText + " \u00b7 " + resolution;
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    File current = controlFile(fileName);
                    if (current.isFile() && current.length() == length
                            && current.lastModified() == lastModified) {
                        view.setText(getString(statusFormat, fileName, info));
                    }
                });
            });
        } else {
            view.setText(R.string.media_missing);
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.ROOT, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        return String.format(Locale.ROOT, "%.2f MB", mb);
    }

    private static void setSwitchSilently(Switch sw, boolean checked) {
        if (sw != null && sw.isChecked() != checked) {
            sw.setChecked(checked);
        }
    }
}
