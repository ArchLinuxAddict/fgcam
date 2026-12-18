package com.fgcam;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/**
 * Read-only provider that exposes the files in {@code /sdcard/DCIM/Camera1} to
 * apps that have FG Cam enabled but lack direct storage access. The provider is
 * only useful while the FG Cam app itself holds storage permission; it refuses
 * to serve anything outside its own directory.
 */
public class FgcamProvider extends ContentProvider {
    public static final String AUTHORITY = "com.fgcam.files";
    public static final String METHOD_CAN_ACCESS = "can_access";
    public static final String METHOD_HAS_FILE = "has_file";
    public static final String KEY_EXISTS = "exists";
    public static final String KEY_RESULT = "result";

    @SuppressWarnings("deprecation")
    private static File cameraDir() {
        File dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
        return new File(dcim, "Camera1");
    }

    private boolean canAccessStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        Context context = getContext();
        return context != null
                && context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    static File profileDir(Context context) {
        if (context == null || context.getExternalFilesDir(null) == null) {
            return null;
        }
        return new File(context.getExternalFilesDir(null), "profiles");
    }

    static boolean isSafePackage(String name) {
        if (name == null || name.isEmpty() || name.length() > 128 || name.equals(".") || name.equals("..")) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** Resolves {@code content://authority/profile/<package>/<video|photo>} to an app-private profile file. */
    private File resolveProfileFile(Uri uri) {
        java.util.List<String> segments = uri.getPathSegments();
        if (segments == null || segments.size() != 3 || !"profile".equals(segments.get(0))) {
            return null;
        }
        String pkg = segments.get(1);
        String kind = segments.get(2);
        if (!isSafePackage(pkg) || !("video".equals(kind) || "photo".equals(kind))) {
            return null;
        }
        File dir = profileDir(getContext());
        if (dir == null) {
            return null;
        }
        return new File(dir, pkg + "-" + kind);
    }

    /** Only plain file names inside Camera1 are addressable. */
    static boolean isSafeName(String name) {
        return name != null
                && !name.isEmpty()
                && name.length() <= 128
                && !name.equals(".")
                && !name.equals("..")
                && !name.contains("/")
                && !name.contains("\\")
                && !name.contains("\0");
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        File profile = resolveProfileFile(uri);
        if (profile != null) {
            String segments = uri.getLastPathSegment();
            return "video".equals(segments) ? "video/mp4" : "image/jpeg";
        }
        String name = uri.getLastPathSegment();
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return "*/*";
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return mime != null ? mime : "*/*";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("FG Cam provider is read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("FG Cam provider is read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("FG Cam provider is read-only");
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !mode.equals("r")) {
            throw new FileNotFoundException("FG Cam provider is read-only");
        }
        File profile = resolveProfileFile(uri);
        if (profile != null) {
            if (!profile.isFile()) {
                throw new FileNotFoundException("Profile not found");
            }
            return ParcelFileDescriptor.open(profile, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        if (!canAccessStorage()) {
            throw new FileNotFoundException("No storage access");
        }
        String name = uri.getLastPathSegment();
        if (!isSafeName(name)) {
            throw new FileNotFoundException("Invalid path");
        }
        File file = new File(cameraDir(), name);
        if (!file.isFile()) {
            throw new FileNotFoundException("Not found: " + name);
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle result = new Bundle();
        if (METHOD_CAN_ACCESS.equals(method)) {
            result.putBoolean(KEY_RESULT, canAccessStorage());
        } else if (METHOD_HAS_FILE.equals(method) && isSafeName(arg)) {
            result.putBoolean(KEY_EXISTS, canAccessStorage() && new File(cameraDir(), arg).isFile());
        } else {
            result.putBoolean(KEY_EXISTS, false);
            result.putBoolean(KEY_RESULT, false);
        }
        return result;
    }
}
