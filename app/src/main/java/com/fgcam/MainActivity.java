package com.fgcam;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Configuration screen for FG Cam: media selection, preview source, target app sync,
 * behaviour switches, help, backup and diagnostics.
 */
public class MainActivity extends Activity {

    private static final String TAG = "FGCam";
    private static final String PREFS = "fgcam";
    private static final int REQUEST_LEGACY_STORAGE = 1;
    private static final int REQUEST_PICK_VIDEO = 10;
    private static final int REQUEST_PICK_PHOTO = 11;
    private static final int REQUEST_EXPORT_BACKUP = 20;
    private static final int REQUEST_IMPORT_BACKUP = 21;
    private static final int REQUEST_PROFILE_VIDEO = 30;
    private static final int REQUEST_PROFILE_PHOTO = 31;
    private static final String VIDEO_NAME = "virtual.mp4";
    private static final String PHOTO_NAME = "1000.bmp";
    private static final String PREVIEW_MARKER = "preview_image.jpg";
    private static final int COPY_BUFFER_SIZE = 64 * 1024;
    private static final String[] MARKER_FILES = {"no-silent.jpg", "private_dir.jpg", "no_toast.jpg",
            "preview_image.jpg", "preview_crop.jpg", "mirror_front.jpg", "disable.jpg", "force_show.jpg"};
    private static final String[] BACKUP_FILES = {"virtual.mp4", "1000.bmp", "no-silent.jpg",
            "private_dir.jpg", "no_toast.jpg", "preview_image.jpg", "preview_crop.jpg", "mirror_front.jpg",
            "no_intent_mock.jpg", "disable.jpg", "force_show.jpg"};

    private TextView versionView;
    private ImageView permissionIcon;
    private ImageView videoStateIcon;
    private ImageView photoStateIcon;
    private ImageView previewStateIcon;
    private ImageView syncStateIcon;
    private TextView permissionState;
    private TextView videoState;
    private TextView photoState;
    private TextView previewState;
    private TextView syncState;
    private ImageView videoThumb;
    private ImageView photoThumb;
    private TextView videoStatusView;
    private TextView photoStatusView;
    private TextView videoAspectHint;
    private TextView textSyncStatus;
    private TextView segVideo;
    private TextView segPhoto;
    private Switch playSoundSwitch;
    private Switch forcePrivateDirSwitch;
    private Switch disableToastSwitch;
    private Switch mirrorFrontSwitch;
    private Switch cropPreviewSwitch;
    private View configSection;
    private TextView configHintView;
    private Button grantAccessButton;
    private Button copyToAppButton;
    private Button perAppButton;
    private Button clearMediaButton;
    private Button helpButton;
    private Button backupButton;
    private Button diagnosticsButton;
    private ImageButton pickVideoButton;
    private ImageButton pickPhotoButton;
    private ImageButton deleteVideoButton;
    private ImageButton deletePhotoButton;
    private boolean permissionDialogShown = false;
    private boolean busy = false;
    private String pendingProfilePackage;
    private String pendingProfileLabel;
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

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyEdgeToEdgeInsets();

        versionView = findViewById(R.id.text_version);
        permissionIcon = findViewById(R.id.img_permission);
        videoStateIcon = findViewById(R.id.img_video);
        photoStateIcon = findViewById(R.id.img_photo);
        previewStateIcon = findViewById(R.id.img_preview);
        syncStateIcon = findViewById(R.id.img_sync);
        permissionState = findViewById(R.id.text_permission);
        videoState = findViewById(R.id.text_video_state);
        photoState = findViewById(R.id.text_photo_state);
        previewState = findViewById(R.id.text_preview_state);
        syncState = findViewById(R.id.text_sync_state);
        videoThumb = findViewById(R.id.video_thumb);
        photoThumb = findViewById(R.id.photo_thumb);
        videoStatusView = findViewById(R.id.video_status);
        photoStatusView = findViewById(R.id.photo_status);
        videoAspectHint = findViewById(R.id.video_aspect_hint);
        textSyncStatus = findViewById(R.id.text_sync_status);
        segVideo = findViewById(R.id.button_seg_video);
        segPhoto = findViewById(R.id.button_seg_photo);
        playSoundSwitch = findViewById(R.id.switch3);
        forcePrivateDirSwitch = findViewById(R.id.switch4);
        disableToastSwitch = findViewById(R.id.switch5);
        mirrorFrontSwitch = findViewById(R.id.switch7);
        cropPreviewSwitch = findViewById(R.id.switch8);
        configSection = findViewById(R.id.config_section);
        configHintView = findViewById(R.id.config_hint);
        grantAccessButton = findViewById(R.id.grant_access);
        copyToAppButton = findViewById(R.id.copy_to_app);
        perAppButton = findViewById(R.id.button_per_app);
        clearMediaButton = findViewById(R.id.button_clear_media);
        helpButton = findViewById(R.id.button_help);
        backupButton = findViewById(R.id.button_backup);
        diagnosticsButton = findViewById(R.id.button_diagnostics);
        pickVideoButton = findViewById(R.id.button_pick_video);
        pickPhotoButton = findViewById(R.id.button_pick_photo);
        deleteVideoButton = findViewById(R.id.button_delete_video);
        deletePhotoButton = findViewById(R.id.button_delete_photo);

        versionView.setText("v" + versionName());

        grantAccessButton.setOnClickListener(v -> requestPermission());
        pickVideoButton.setOnClickListener(v -> pickMedia(REQUEST_PICK_VIDEO, "video/*"));
        pickPhotoButton.setOnClickListener(v -> pickMedia(REQUEST_PICK_PHOTO, "image/*"));
        deleteVideoButton.setOnClickListener(v -> deleteMedia(VIDEO_NAME));
        deletePhotoButton.setOnClickListener(v -> deleteMedia(PHOTO_NAME));
        videoThumb.setOnClickListener(v -> openPreview(PreviewActivity.TYPE_VIDEO));
        photoThumb.setOnClickListener(v -> openPreview(PreviewActivity.TYPE_PHOTO));
        segVideo.setOnClickListener(v -> setPreviewMode(false));
        segPhoto.setOnClickListener(v -> setPreviewMode(true));
        copyToAppButton.setOnClickListener(v -> pickTargetApp());
        perAppButton.setOnClickListener(v -> showPerAppDialog());
        clearMediaButton.setOnClickListener(v -> confirmClearMedia());
        helpButton.setOnClickListener(v -> showHelpDialog());
        backupButton.setOnClickListener(v -> showBackupDialog());
        diagnosticsButton.setOnClickListener(v -> showDiagnosticsDialog());

        bindSwitch(playSoundSwitch, "no-silent.jpg");
        bindSwitch(forcePrivateDirSwitch, "private_dir.jpg");
        bindSwitch(disableToastSwitch, "no_toast.jpg");
        bindSwitch(mirrorFrontSwitch, "mirror_front.jpg");
        bindSwitch(cropPreviewSwitch, "preview_crop.jpg");

        syncStateWithFiles();
    }

    private String lspatchCommand() {
        return "java -jar lspatch.jar -m FGCam-" + versionName() + ".apk -f target.apk -o patched";
    }

    private String versionName() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return v != null ? v : "";
        } catch (Throwable t) {
            return "";
        }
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
        } else if (requestCode == REQUEST_EXPORT_BACKUP) {
            writeBackup(data.getData());
        } else if (requestCode == REQUEST_IMPORT_BACKUP) {
            importBackup(data.getData());
        } else if (requestCode == REQUEST_PROFILE_VIDEO) {
            onProfilePicked(data.getData(), "video");
        } else if (requestCode == REQUEST_PROFILE_PHOTO) {
            onProfilePicked(data.getData(), "photo");
        }
    }

    private void openPreview(String type) {
        if (!hasPermission()) {
            requestPermission();
            return;
        }
        File file = controlFile(PreviewActivity.TYPE_VIDEO.equals(type) ? VIDEO_NAME : PHOTO_NAME);
        if (!file.isFile() || file.length() == 0) {
            Toast.makeText(this, R.string.preview_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, PreviewActivity.class);
        intent.putExtra(PreviewActivity.EXTRA_TYPE, type);
        startActivity(intent);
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

    private void deleteMedia(String fileName) {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            return;
        }
        File file = controlFile(fileName);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            Toast.makeText(this, R.string.media_cleared, Toast.LENGTH_SHORT).show();
        }
        syncStateWithFiles();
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
        setStatusPlaceholder(targetName);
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

    private void setStatusPlaceholder(String targetName) {
        TextView view = VIDEO_NAME.equals(targetName) ? videoStatusView : photoStatusView;
        if (view != null) {
            view.setText(R.string.copying);
        }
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
        copyToAppButton.setEnabled(!value);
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

    private void setPreviewMode(boolean imageMode) {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        ensureCameraDir();
        File marker = controlFile(PREVIEW_MARKER);
        try {
            if (imageMode) {
                if (!marker.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    marker.createNewFile();
                }
            } else if (marker.exists()) {
                //noinspection ResultOfMethodCallIgnored
                marker.delete();
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to update preview mode", e);
            Toast.makeText(this, R.string.permission_lack_warn, Toast.LENGTH_SHORT).show();
        }
        syncStateWithFiles();
        syncMarkersToLastTarget();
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
        boolean videoOk = granted && controlFile(VIDEO_NAME).isFile() && controlFile(VIDEO_NAME).length() > 0;
        boolean photoOk = granted && controlFile(PHOTO_NAME).isFile() && controlFile(PHOTO_NAME).length() > 0;
        boolean imagePreviewMarker = controlFile(PREVIEW_MARKER).exists();
        boolean imagePreview = imagePreviewMarker && photoOk;
        boolean synced = prefs().getString("last_target_package", null) != null;

        setSwitchSilently(playSoundSwitch, controlFile("no-silent.jpg").exists());
        setSwitchSilently(forcePrivateDirSwitch, controlFile("private_dir.jpg").exists());
        setSwitchSilently(disableToastSwitch, controlFile("no_toast.jpg").exists());
        setSwitchSilently(mirrorFrontSwitch, controlFile("mirror_front.jpg").exists());
        setSwitchSilently(cropPreviewSwitch, controlFile("preview_crop.jpg").exists());

        updateStatusRow(permissionIcon, permissionState, R.string.status_permission,
                granted, granted ? R.string.status_ok : R.string.status_missing);
        updateStatusRow(videoStateIcon, videoState, R.string.status_video,
                videoOk, videoOk ? R.string.status_ok : R.string.status_missing);
        updateStatusRow(photoStateIcon, photoState, R.string.status_photo,
                photoOk, photoOk ? R.string.status_ok : R.string.status_missing);
        updateStatusRow(previewStateIcon, previewState, R.string.status_preview,
                true, imagePreview ? R.string.preview_photo : R.string.preview_video);
        String targetLabel = prefs().getString("last_target_label", null);
        updateStatusRow(syncStateIcon, syncState, R.string.status_sync,
                synced, synced ? R.string.status_ok : R.string.status_not_synced);

        int selectedColor = getColor(R.color.fgcam_on_primary);
        int unselectedColor = getColor(R.color.fgcam_on_surface_variant);
        boolean selectedVideo = !imagePreview;
        styleSegment(segVideo, selectedVideo, selectedColor, unselectedColor);
        styleSegment(segPhoto, !selectedVideo, selectedColor, unselectedColor);

        if (textSyncStatus != null) {
            textSyncStatus.setText(targetLabel != null
                    ? getString(R.string.sync_status_last, targetLabel)
                    : getString(R.string.sync_status_none));
        }
        if (configSection != null) {
            configSection.setAlpha(granted ? 1f : 0.45f);
        }
        if (grantAccessButton != null) {
            grantAccessButton.setVisibility(granted ? View.GONE : View.VISIBLE);
        }
        if (configHintView != null) {
            configHintView.setText(granted ? R.string.config_hint : R.string.config_none);
        }
        if (copyToAppButton != null) {
            copyToAppButton.setAlpha(granted ? 1f : 0.6f);
        }
        updateMediaStatus(videoThumb, videoStatusView, VIDEO_NAME, R.string.video_status, granted, true);
        updateMediaStatus(photoThumb, photoStatusView, PHOTO_NAME, R.string.photo_status, granted, false);

        if (videoAspectHint != null && !videoOk) {
            videoAspectHint.setVisibility(View.GONE);
        }
    }

    private void updateStatusRow(ImageView icon, TextView label, int labelRes, boolean ok, int stateRes) {
        if (label != null) {
            label.setText(getString(labelRes) + " — " + getString(stateRes));
        }
        if (icon != null) {
            icon.setImageResource(ok ? R.drawable.ic_check_circle : R.drawable.ic_error);
            icon.setImageTintList(ColorStateList.valueOf(getColor(ok ? R.color.fgcam_success : R.color.fgcam_warning)));
        }
    }

    private void styleSegment(TextView view, boolean selected, int selectedColor, int unselectedColor) {
        if (view == null) {
            return;
        }
        view.setBackgroundResource(selected ? R.drawable.bg_seg_selected : 0);
        view.setTextColor(selected ? selectedColor : unselectedColor);
    }

    private void updateMediaStatus(final ImageView thumb, final TextView view, final String fileName,
                                   final int statusFormat, boolean granted, final boolean isVideo) {
        if (view == null) {
            return;
        }
        if (!granted) {
            view.setText(R.string.config_none);
            if (thumb != null) {
                thumb.setImageDrawable(null);
            }
            return;
        }
        final File file = controlFile(fileName);
        if (file.isFile() && file.length() > 0) {
            final long length = file.length();
            final long lastModified = file.lastModified();
            final String sizeText = formatSize(length);
            view.setText(getString(statusFormat, fileName, sizeText));
            ioExecutor.execute(() -> {
                String resolution = isVideo ? probeVideoResolution(file) : probeImageResolution(file);
                final Bitmap thumbnail = isVideo ? loadVideoThumbnail(file) : loadImageThumbnail(file);
                final String aspectLabel = isVideo ? unusualAspect(file) : null;
                final String info = resolution == null ? sizeText : sizeText + " · " + resolution;
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    File current = controlFile(fileName);
                    if (!current.isFile() || current.length() != length || current.lastModified() != lastModified) {
                        return;
                    }
                    view.setText(getString(statusFormat, fileName, info));
                    if (thumb != null) {
                        if (thumbnail != null) {
                            thumb.setImageBitmap(thumbnail);
                        } else {
                            thumb.setImageDrawable(null);
                        }
                    }
                    if (isVideo && videoAspectHint != null) {
                        if (aspectLabel != null) {
                            videoAspectHint.setText(getString(R.string.aspect_hint, aspectLabel));
                            videoAspectHint.setVisibility(View.VISIBLE);
                        } else {
                            videoAspectHint.setVisibility(View.GONE);
                        }
                    }
                });
            });
        } else {
            view.setText(R.string.media_missing);
            if (thumb != null) {
                thumb.setImageDrawable(null);
            }
            if (isVideo && videoAspectHint != null) {
                videoAspectHint.setVisibility(View.GONE);
            }
        }
    }

    private static String probeImageResolution(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (options.outWidth > 0 && options.outHeight > 0) {
                return options.outWidth + "×" + options.outHeight;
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
                return width + "×" + height;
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

    /** Returns a ratio label like "5:4" when the video aspect is not a common camera aspect. */
    private static String unusualAspect(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            int width = parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int height = parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            if (width <= 0 || height <= 0) {
                return null;
            }
            double aspect = width / (double) height;
            double[] common = {4.0 / 3.0, 16.0 / 9.0, 1.0, 3.0 / 4.0, 9.0 / 16.0};
            for (double c : common) {
                if (Math.abs(aspect - c) / c < 0.03) {
                    return null;
                }
            }
            int g = gcd(width, height);
            return (width / g) + ":" + (height / g);
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.max(1, a);
    }

    private static Bitmap loadVideoThumbnail(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            Bitmap frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            return frame != null ? scaleDown(frame, 256) : null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static Bitmap loadImageThumbnail(File file) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            int max = Math.max(bounds.outWidth, bounds.outHeight);
            int sample = 1;
            while (max / (sample * 2) > 256) {
                sample *= 2;
            }
            options.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            return bitmap != null ? scaleDown(bitmap, 256) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap scaleDown(Bitmap bitmap, int maxSide) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int max = Math.max(width, height);
        if (max <= maxSide) {
            return bitmap;
        }
        float scale = maxSide / (float) max;
        return Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(width * scale)),
                Math.max(1, Math.round(height * scale)), true);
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

    private void pickTargetApp() {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        Map<String, String> appsByLabel = launchableApps();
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

    private Map<String, String> launchableApps() {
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
        return appsByLabel;
    }

    private void copyMediaToApp(String packageName, String label) {
        pushToApp(packageName, label, false);
    }

    private void pushToApp(String packageName, String label, boolean preferProfiles) {
        if (busy) {
            return;
        }
        Uri videoUri = null;
        Uri photoUri = null;
        if (preferProfiles && profileExists(packageName, "video")) {
            videoUri = profileUri(packageName, "video");
        } else if (controlFile(VIDEO_NAME).isFile()) {
            videoUri = Uri.parse("content://" + FgcamProvider.AUTHORITY + "/" + VIDEO_NAME);
        }
        if (preferProfiles && profileExists(packageName, "photo")) {
            photoUri = profileUri(packageName, "photo");
        } else if (controlFile(PHOTO_NAME).isFile()) {
            photoUri = Uri.parse("content://" + FgcamProvider.AUTHORITY + "/" + PHOTO_NAME);
        }
        if (videoUri == null && photoUri == null) {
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
        if (videoUri != null) {
            grantUriPermission(packageName, videoUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            launch.putExtra("com.fgcam.push.video", videoUri.toString());
        }
        if (photoUri != null) {
            grantUriPermission(packageName, photoUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            launch.putExtra("com.fgcam.push.photo", photoUri.toString());
        }
        putMarkerExtras(launch, markerState);
        try {
            Intent push = new Intent("com.fgcam.action.PUSH_MEDIA");
            push.setPackage(packageName);
            push.putExtra("com.fgcam.push", true);
            if (videoUri != null) {
                push.putExtra("com.fgcam.push.video", videoUri.toString());
            }
            if (photoUri != null) {
                push.putExtra("com.fgcam.push.photo", photoUri.toString());
            }
            putMarkerExtras(push, markerState);
            sendBroadcast(push);
            startActivity(launch);
            prefs().edit()
                    .putString("last_target_package", packageName)
                    .putString("last_target_label", label)
                    .apply();
            Toast.makeText(this, getString(R.string.copy_to_app_done, label), Toast.LENGTH_LONG).show();
            syncStateWithFiles();
        } catch (Throwable t) {
            Log.e(TAG, "Could not launch " + packageName, t);
            Toast.makeText(this, getString(R.string.copy_to_app_failed, label), Toast.LENGTH_LONG).show();
        }
    }

    private void showPerAppDialog() {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        Map<String, String> appsByLabel = launchableApps();
        if (appsByLabel.isEmpty()) {
            Toast.makeText(this, R.string.copy_to_app_no_apps, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> labels = new ArrayList<>(appsByLabel.keySet());
        final List<String> packages = new ArrayList<>(appsByLabel.values());
        new AlertDialog.Builder(this)
                .setTitle(R.string.per_app_title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which >= 0 && which < packages.size()) {
                        showAppActions(packages.get(which), labels.get(which));
                    }
                })
                .setNegativeButton(R.string.negative, null)
                .show();
    }

    private void showAppActions(final String packageName, final String label) {
        String path = new File(Environment.getExternalStorageDirectory(),
                "Android/data/" + packageName + "/files/Camera1").getAbsolutePath();
        boolean hasProfile = profileExists(packageName, "video") || profileExists(packageName, "photo");
        String[] items = {
                getString(R.string.per_app_sync),
                getString(R.string.choose_video_for_app),
                getString(R.string.choose_photo_for_app),
                getString(R.string.per_app_clear)
        };
        String title = label + "\n" + path
                + (hasProfile ? "\n" + getString(R.string.profile_saved) : "");
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        pushToApp(packageName, label, true);
                    } else if (which == 1) {
                        pickProfileMedia(packageName, label, REQUEST_PROFILE_VIDEO, "video/*");
                    } else if (which == 2) {
                        pickProfileMedia(packageName, label, REQUEST_PROFILE_PHOTO, "image/*");
                    } else {
                        clearAppOverrides(packageName);
                    }
                })
                .setNegativeButton(R.string.negative, null)
                .show();
    }

    private boolean profileExists(String packageName, String kind) {
        File dir = FgcamProvider.profileDir(this);
        return dir != null && new File(dir, packageName + "-" + kind).isFile();
    }

    private Uri profileUri(String packageName, String kind) {
        return Uri.parse("content://" + FgcamProvider.AUTHORITY + "/profile/" + packageName + "/" + kind);
    }

    private void pickProfileMedia(final String packageName, final String label, int requestCode, String mimeType) {
        if (busy) {
            return;
        }
        if (!hasPermission()) {
            requestPermission();
            syncStateWithFiles();
            return;
        }
        pendingProfilePackage = packageName;
        pendingProfileLabel = label;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType);
        try {
            startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.picker_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void onProfilePicked(final Uri uri, final String kind) {
        final String packageName = pendingProfilePackage;
        final String label = pendingProfileLabel;
        if (packageName == null || packageName.isEmpty()) {
            return;
        }
        File dir = FgcamProvider.profileDir(this);
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            Toast.makeText(this, R.string.copy_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        setBusy(true);
        ioExecutor.execute(() -> {
            boolean ok = copyToCameraDir(uri, dir, packageName + "-" + kind);
            mainHandler.post(() -> {
                setBusy(false);
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (ok) {
                    Toast.makeText(this, R.string.profile_saved, Toast.LENGTH_SHORT).show();
                    pushToApp(packageName, label, true);
                } else {
                    Toast.makeText(this, R.string.copy_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void clearAppOverrides(String packageName) {
        File dir = FgcamProvider.profileDir(this);
        if (dir != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(dir, packageName + "-video").delete();
            //noinspection ResultOfMethodCallIgnored
            new File(dir, packageName + "-photo").delete();
        }
        try {
            Intent push = new Intent("com.fgcam.action.PUSH_MEDIA");
            push.setPackage(packageName);
            push.putExtra("com.fgcam.push", true);
            push.putExtra("com.fgcam.push.clear", true);
            sendBroadcast(push);
            Toast.makeText(this, R.string.per_app_clear_sent, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Log.w(TAG, "Clear broadcast failed", t);
            Toast.makeText(this, R.string.per_app_clear_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private Map<String, Boolean> currentMarkerState() {
        Map<String, Boolean> state = new LinkedHashMap<>();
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
        String packageName = prefs().getString("last_target_package", null);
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

    private void showHelpDialog() {
        String message = getString(R.string.help_lspatch_title) + "\n\n" + getString(R.string.help_lspatch_body);
        new AlertDialog.Builder(this)
                .setTitle(R.string.help_title)
                .setMessage(message)
                .setPositiveButton(R.string.help_copy, (dialog, which) -> copyToClipboard(lspatchCommand()))
                .setNegativeButton(R.string.cd_close, null)
                .show();
    }

    private void showBackupDialog() {
        String[] options = {getString(R.string.backup_export), getString(R.string.backup_import)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.backup_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        startExportBackup();
                    } else {
                        startImportBackup();
                    }
                })
                .setNegativeButton(R.string.negative, null)
                .show();
    }

    private void startExportBackup() {
        if (!hasPermission()) {
            requestPermission();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "fgcam-backup.zip");
        try {
            startActivityForResult(intent, REQUEST_EXPORT_BACKUP);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void startImportBackup() {
        if (!hasPermission()) {
            requestPermission();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "*/*"});
        try {
            startActivityForResult(intent, REQUEST_IMPORT_BACKUP);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void writeBackup(final Uri uri) {
        ioExecutor.execute(() -> {
            boolean ok = true;
            try (OutputStream os = getContentResolver().openOutputStream(uri, "w");
                 ZipOutputStream zip = new ZipOutputStream(os)) {
                if (os == null) {
                    ok = false;
                } else {
                    byte[] buffer = new byte[COPY_BUFFER_SIZE];
                    for (String name : BACKUP_FILES) {
                        File file = controlFile(name);
                        if (!file.isFile()) {
                            continue;
                        }
                        zip.putNextEntry(new ZipEntry(name));
                        try (InputStream in = new FileInputStream(file)) {
                            int read;
                            while ((read = in.read(buffer)) != -1) {
                                zip.write(buffer, 0, read);
                            }
                        }
                        zip.closeEntry();
                    }
                    zip.flush();
                }
            } catch (Throwable t) {
                Log.e(TAG, "Backup export failed", t);
                ok = false;
            }
            final boolean success = ok;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(this, success ? R.string.backup_done : R.string.backup_failed, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void importBackup(final Uri uri) {
        ioExecutor.execute(() -> {
            int imported = 0;
            boolean ok = true;
            ensureCameraDir();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ZipInputStream zip = new ZipInputStream(is)) {
                if (is == null) {
                    ok = false;
                } else {
                    ZipEntry entry;
                    byte[] buffer = new byte[COPY_BUFFER_SIZE];
                    List<String> allowed = Arrays.asList(BACKUP_FILES);
                    while ((entry = zip.getNextEntry()) != null) {
                        if (entry.isDirectory()) {
                            continue;
                        }
                        String name = new File(entry.getName()).getName();
                        if (!allowed.contains(name)) {
                            continue;
                        }
                        File tmp = new File(cameraDir(), name + ".tmp");
                        File target = new File(cameraDir(), name);
                        try (OutputStream out = new FileOutputStream(tmp, false)) {
                            int read;
                            while ((read = zip.read(buffer)) != -1) {
                                out.write(buffer, 0, read);
                            }
                            out.flush();
                        }
                        if (target.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            target.delete();
                        }
                        if (tmp.renameTo(target)) {
                            imported++;
                        } else {
                            //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                        }
                    }
                }
            } catch (Throwable t) {
                Log.e(TAG, "Backup import failed", t);
                ok = false;
            }
            final boolean success = ok;
            final int count = imported;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(this, success ? getString(R.string.backup_imported, count)
                        : getString(R.string.backup_failed), Toast.LENGTH_LONG).show();
                syncStateWithFiles();
            });
        });
    }

    private void showDiagnosticsDialog() {
        String lastLabel = prefs().getString("last_target_label", null);
        String lastPackage = prefs().getString("last_target_package", null);
        StringBuilder markers = new StringBuilder();
        for (String marker : MARKER_FILES) {
            if (controlFile(marker).exists()) {
                if (markers.length() > 0) {
                    markers.append(", ");
                }
                markers.append(marker);
            }
        }
        boolean photoOk = controlFile(PHOTO_NAME).isFile();
        String previewMode = getString(controlFile(PREVIEW_MARKER).exists() && photoOk
                ? R.string.preview_photo : R.string.preview_video);
        String body = getString(R.string.diag_version) + ": " + versionName() + "\n"
                + getString(R.string.diag_path) + ": " + cameraDir().getAbsolutePath() + "\n"
                + getString(R.string.diag_permission) + ": "
                + getString(hasPermission() ? R.string.status_ok : R.string.status_missing) + "\n"
                + getString(R.string.diag_preview_mode) + ": " + previewMode + "\n"
                + getString(R.string.diag_last_target) + ": "
                + (lastLabel != null ? lastLabel + " (" + lastPackage + ")" : getString(R.string.status_none)) + "\n"
                + getString(R.string.diag_markers) + ": "
                + (markers.length() > 0 ? markers.toString() : getString(R.string.status_none));
        new AlertDialog.Builder(this)
                .setTitle(R.string.diagnostics_title)
                .setMessage(body)
                .setPositiveButton(R.string.diagnostics_copy_log,
                        (dialog, which) -> copyToClipboard("adb logcat -s VectorLegacyBridge"))
                .setNeutralButton(R.string.cd_close, null)
                .show();
    }

    private void copyToClipboard(String text) {
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("fgcam", text));
            }
            Toast.makeText(this, R.string.help_copied, Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Log.w(TAG, "Clipboard failed", t);
        }
    }

    private static void setSwitchSilently(Switch sw, boolean checked) {
        if (sw != null && sw.isChecked() != checked) {
            sw.setChecked(checked);
        }
    }
}
