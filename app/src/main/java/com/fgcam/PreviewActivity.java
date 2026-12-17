package com.fgcam;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;

/**
 * Full-screen preview of the currently selected replacement video or photo.
 */
public class PreviewActivity extends Activity {

    public static final String EXTRA_TYPE = "type";
    public static final String TYPE_VIDEO = "video";
    public static final String TYPE_PHOTO = "photo";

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
        VideoView video = findViewById(R.id.preview_video);
        TextView empty = findViewById(R.id.preview_empty);
        ImageButton close = findViewById(R.id.preview_close);
        close.setOnClickListener(v -> finish());

        String type = getIntent().getStringExtra(EXTRA_TYPE);
        if (TYPE_VIDEO.equals(type)) {
            File file = new File(cameraDir(), "virtual.mp4");
            if (!file.isFile() || file.length() == 0) {
                empty.setVisibility(View.VISIBLE);
                return;
            }
            video.setVisibility(View.VISIBLE);
            video.setVideoPath(file.getAbsolutePath());
            video.setOnPreparedListener(mp -> {
                mp.setLooping(true);
                video.start();
            });
            video.setOnErrorListener((mp, what, extra) -> {
                video.setVisibility(View.GONE);
                empty.setVisibility(View.VISIBLE);
                return true;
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

    @Override
    protected void onPause() {
        super.onPause();
        VideoView video = findViewById(R.id.preview_video);
        if (video != null && video.isPlaying()) {
            video.pause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        VideoView video = findViewById(R.id.preview_video);
        if (video != null) {
            try {
                video.stopPlayback();
            } catch (Throwable ignored) {
            }
        }
    }
}
