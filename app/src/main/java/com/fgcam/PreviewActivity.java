package com.fgcam;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Environment;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;

/**
 * Full-screen preview of the currently selected replacement video or photo.
 * Video is rendered through the same GL pipeline used for camera previews, so the
 * preview reflects the current crop-to-fill setting.
 */
public class PreviewActivity extends Activity {

    public static final String EXTRA_TYPE = "type";
    public static final String TYPE_VIDEO = "video";
    public static final String TYPE_PHOTO = "photo";

    private VideoSurfaceRenderer videoRenderer;

    @SuppressWarnings("deprecation")
    private static File cameraDir() {
        File dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
        return new File(dcim, "Camera1");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_preview);

        ImageView image = findViewById(R.id.preview_image);
        SurfaceView video = findViewById(R.id.preview_video);
        TextView empty = findViewById(R.id.preview_empty);
        ImageButton close = findViewById(R.id.preview_close);
        close.setOnClickListener(v -> finish());

        String type = getIntent().getStringExtra(EXTRA_TYPE);
        if (TYPE_VIDEO.equals(type)) {
            final File file = new File(cameraDir(), "virtual.mp4");
            if (!file.isFile() || file.length() == 0) {
                empty.setVisibility(View.VISIBLE);
                return;
            }
            final boolean cropFill = new File(cameraDir(), "preview_crop.jpg").exists();
            video.setVisibility(View.VISIBLE);
            video.getHolder().addCallback(new SurfaceHolder.Callback() {
                @Override
                public void surfaceCreated(SurfaceHolder holder) {
                    stopRenderer();
                    videoRenderer = new VideoSurfaceRenderer(holder.getSurface(), file.getAbsolutePath(),
                            null, PreviewActivity.this, false, cropFill, true);
                    videoRenderer.start();
                }

                @Override
                public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                }

                @Override
                public void surfaceDestroyed(SurfaceHolder holder) {
                    stopRenderer();
                }
            });
        } else {
            File file = new File(cameraDir(), "1000.bmp");
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap == null) {
                empty.setVisibility(View.VISIBLE);
                return;
            }
            image.setVisibility(View.VISIBLE);
            image.setImageBitmap(bitmap);
        }
    }

    private void stopRenderer() {
        if (videoRenderer != null) {
            videoRenderer.stop();
            videoRenderer = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isFinishing()) {
            stopRenderer();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopRenderer();
    }
}
