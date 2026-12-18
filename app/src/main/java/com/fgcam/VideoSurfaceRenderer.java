package com.fgcam;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Renders the replacement video into any target Surface through
 * MediaPlayer -> SurfaceTexture -> OpenGL ES, supporting horizontal mirroring
 * and centre-crop ("fill") scaling.
 */
class VideoSurfaceRenderer {
    private static final String TAG = "FGCam";

    private static final String VERTEX_SHADER =
            "uniform mat4 uTexMatrix;\n" +
            "attribute vec4 aPos;\n" +
            "attribute vec2 aTex;\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "    gl_Position = aPos;\n" +
            "    vTex = (uTexMatrix * vec4(aTex, 0.0, 1.0)).xy;\n" +
            "}";

    private static final String FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "uniform samplerExternalOES uTex;\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "    gl_FragColor = texture2D(uTex, vTex);\n" +
            "}";

    private final Surface targetSurface;
    private final String path;
    private final Uri uri;
    private final Context context;
    private final boolean mirror;
    private final boolean cropFill;
    private final boolean playSound;

    private volatile boolean running;
    private Thread glThread;
    private HandlerThread mediaThread;
    private Handler mediaHandler;
    private volatile MediaPlayer player;
    private SurfaceTexture videoTexture;
    private Surface videoSurface;
    private final Object frameLock = new Object();
    private volatile boolean frameAvailable;
    private volatile int videoWidth;
    private volatile int videoHeight;

    VideoSurfaceRenderer(Surface targetSurface, String path, Uri uri, Context context,
                         boolean mirror, boolean cropFill, boolean playSound) {
        this.targetSurface = targetSurface;
        this.path = path;
        this.uri = uri;
        this.context = context;
        this.mirror = mirror;
        this.cropFill = cropFill;
        this.playSound = playSound;
    }

    void start() {
        if (running || targetSurface == null || !targetSurface.isValid()) {
            return;
        }
        running = true;
        glThread = new Thread(this::glLoop, "fgcam-video-gl");
        glThread.setDaemon(true);
        glThread.start();
    }

    void stop() {
        running = false;
        synchronized (frameLock) {
            frameLock.notifyAll();
        }
        Thread t = glThread;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(2000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        glThread = null;
    }

    static float[] buildQuad(int surfaceWidth, int surfaceHeight, int videoWidth, int videoHeight,
                             boolean mirror, boolean cropFill) {
        float sa = surfaceWidth / (float) surfaceHeight;
        float va = videoWidth / (float) videoHeight;
        float sx = 1f;
        float sy = 1f;
        float u0 = 0f;
        float u1 = 1f;
        float v0 = 0f;
        float v1 = 1f;
        if (cropFill) {
            if (va > sa) {
                float fraction = sa / va;
                u0 = (1f - fraction) / 2f;
                u1 = 1f - u0;
            } else if (va < sa) {
                float fraction = va / sa;
                v0 = (1f - fraction) / 2f;
                v1 = 1f - v0;
            }
        } else {
            if (va > sa) {
                sy = sa / va;
            } else {
                sx = va / sa;
            }
        }
        if (mirror) {
            float t = u0;
            u0 = u1;
            u1 = t;
        }
        // Triangle strip: bottom-left, bottom-right, top-left, top-right.
        // Texture coordinates follow SurfaceTexture's convention (v=0 at bottom, transform matrix flips).
        return new float[]{
                -sx, -sy, u0, v0,
                sx, -sy, u1, v0,
                -sx, sy, u0, v1,
                sx, sy, u1, v1
        };
    }

    private void glLoop() {
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext contextEgl = EGL14.EGL_NO_CONTEXT;
        EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
        int program = 0;
        int[] textures = new int[1];
        float[] texMatrix = new float[16];
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] version = new int[2];
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return;
            }
            int[] configAttribs = {
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
                    || numConfigs[0] <= 0) {
                return;
            }
            contextEgl = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            if (contextEgl == null || contextEgl == EGL14.EGL_NO_CONTEXT) {
                return;
            }
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], targetSurface,
                    new int[]{EGL14.EGL_NONE}, 0);
            if (eglSurface == null || eglSurface == EGL14.EGL_NO_SURFACE) {
                return;
            }
            if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, contextEgl)) {
                return;
            }

            program = createProgram();
            if (program == 0) {
                return;
            }
            int aPos = GLES20.glGetAttribLocation(program, "aPos");
            int aTex = GLES20.glGetAttribLocation(program, "aTex");
            int uTex = GLES20.glGetUniformLocation(program, "uTex");
            int uTexMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix");

            GLES20.glGenTextures(1, textures, 0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textures[0]);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

            videoTexture = new SurfaceTexture(textures[0]);
            videoSurface = new Surface(videoTexture);

            mediaThread = new HandlerThread("fgcam-video-media");
            mediaThread.start();
            mediaHandler = new Handler(mediaThread.getLooper());
            videoTexture.setOnFrameAvailableListener(st -> {
                synchronized (frameLock) {
                    frameAvailable = true;
                    frameLock.notifyAll();
                }
            }, mediaHandler);

            mediaHandler.post(() -> {
                try {
                    MediaPlayer mp = new MediaPlayer();
                    player = mp;
                    mp.setSurface(videoSurface);
                    if (!playSound) {
                        mp.setVolume(0f, 0f);
                    }
                    mp.setLooping(true);
                    mp.setOnVideoSizeChangedListener((m, w, h) -> {
                        videoWidth = w;
                        videoHeight = h;
                    });
                    mp.setOnPreparedListener(m -> {
                        videoWidth = m.getVideoWidth();
                        videoHeight = m.getVideoHeight();
                        try {
                            m.start();
                        } catch (Throwable ignored) {
                        }
                    });
                    mp.setOnErrorListener((m, what, extra) -> true);
                    if (path != null) {
                        mp.setDataSource(path);
                    } else if (uri != null && context != null) {
                        mp.setDataSource(context, uri);
                    } else {
                        return;
                    }
                    mp.prepareAsync();
                } catch (Throwable t) {
                    Log.w(TAG, "VideoSurfaceRenderer player failed", t);
                }
            });

            int[] sw = new int[1];
            int[] sh = new int[1];
            while (running) {
                boolean draw = false;
                synchronized (frameLock) {
                    if (!frameAvailable) {
                        try {
                            frameLock.wait(200);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                    if (frameAvailable) {
                        frameAvailable = false;
                        draw = true;
                    }
                }
                if (!draw) {
                    continue;
                }
                try {
                    videoTexture.updateTexImage();
                    videoTexture.getTransformMatrix(texMatrix);
                } catch (Throwable t) {
                    continue;
                }
                EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_WIDTH, sw, 0);
                EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_HEIGHT, sh, 0);
                int width = sw[0];
                int height = sh[0];
                int vw = videoWidth;
                int vh = videoHeight;
                if (width <= 0 || height <= 0 || vw <= 0 || vh <= 0) {
                    continue;
                }
                GLES20.glViewport(0, 0, width, height);
                GLES20.glClearColor(0f, 0f, 0f, 1f);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                GLES20.glUseProgram(program);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textures[0]);
                GLES20.glUniform1i(uTex, 0);
                GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0);

                float[] quad = buildQuad(width, height, vw, vh, mirror, cropFill);
                FloatBuffer buffer = ByteBuffer.allocateDirect(quad.length * 4)
                        .order(ByteOrder.nativeOrder()).asFloatBuffer();
                buffer.put(quad).position(0);
                int stride = 4 * 4;
                buffer.position(0);
                GLES20.glEnableVertexAttribArray(aPos);
                GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, stride, buffer);
                buffer.position(2);
                GLES20.glEnableVertexAttribArray(aTex);
                GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, stride, buffer);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                GLES20.glDisableVertexAttribArray(aPos);
                GLES20.glDisableVertexAttribArray(aTex);

                EGL14.eglSwapBuffers(display, eglSurface);
            }
        } catch (Throwable t) {
            Log.w(TAG, "VideoSurfaceRenderer loop failed", t);
        } finally {
            stopMediaPlayer();
            try {
                if (videoSurface != null) {
                    videoSurface.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (videoTexture != null) {
                    videoTexture.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (program != 0) {
                    GLES20.glDeleteProgram(program);
                }
                if (textures[0] != 0) {
                    GLES20.glDeleteTextures(1, textures, 0);
                }
                if (display != null && display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    if (eglSurface != null && eglSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(display, eglSurface);
                    }
                    if (contextEgl != null && contextEgl != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(display, contextEgl);
                    }
                    EGL14.eglTerminate(display);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void stopMediaPlayer() {
        Handler handler = mediaHandler;
        if (handler != null) {
            CountDownLatch latch = new CountDownLatch(1);
            handler.post(() -> {
                MediaPlayer p = player;
                if (p != null) {
                    try {
                        p.stop();
                    } catch (Throwable ignored) {
                    }
                    try {
                        p.release();
                    } catch (Throwable ignored) {
                    }
                    player = null;
                }
                latch.countDown();
            });
            try {
                latch.await(1, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        HandlerThread thread = mediaThread;
        if (thread != null) {
            thread.quitSafely();
        }
    }

    private static int createProgram() {
        int vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        if (vertexShader == 0 || fragmentShader == 0) {
            return 0;
        }
        int program = GLES20.glCreateProgram();
        if (program == 0) {
            return 0;
        }
        GLES20.glAttachShader(program, vertexShader);
        GLES20.glAttachShader(program, fragmentShader);
        GLES20.glLinkProgram(program);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            GLES20.glDeleteProgram(program);
            return 0;
        }
        return program;
    }

    private static int compileShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        if (shader == 0) {
            return 0;
        }
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            GLES20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }
}
