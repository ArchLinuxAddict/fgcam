package com.fgcam;

import android.graphics.Bitmap;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Draws a still bitmap onto any Surface (SurfaceView or SurfaceTexture backed) using
 * EGL/OpenGL ES 2.0. Used for the FG Cam image-preview mode so that camera previews can
 * show the replacement photo instead of the looping video.
 */
class ImageSurfaceRenderer {
    private static final String VERTEX_SHADER =
            "attribute vec4 aPos;\n" +
            "attribute vec2 aTex;\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "    gl_Position = aPos;\n" +
            "    vTex = aTex;\n" +
            "}";

    private static final String FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "    gl_FragColor = texture2D(uTex, vTex);\n" +
            "}";

    private final Surface surface;
    private final Bitmap bitmap;
    private final boolean mirror;
    private volatile boolean running;
    private Thread thread;

    ImageSurfaceRenderer(Surface surface, Bitmap bitmap) {
        this(surface, bitmap, false);
    }

    ImageSurfaceRenderer(Surface surface, Bitmap bitmap, boolean mirror) {
        this.surface = surface;
        this.bitmap = bitmap;
        this.mirror = mirror;
    }

    void start() {
        if (running || surface == null || !surface.isValid() || bitmap == null) {
            return;
        }
        running = true;
        thread = new Thread(this::renderLoop, "fgcam-image-preview");
        thread.setDaemon(true);
        thread.start();
    }

    void stop() {
        running = false;
        Thread t = thread;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(1500);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        thread = null;
    }

    private void renderLoop() {
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext context = EGL14.EGL_NO_CONTEXT;
        EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
        int program = 0;
        int[] textures = new int[1];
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
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            if (context == null || context == EGL14.EGL_NO_CONTEXT) {
                return;
            }
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface,
                    new int[]{EGL14.EGL_NONE}, 0);
            if (eglSurface == null || eglSurface == EGL14.EGL_NO_SURFACE) {
                return;
            }
            if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
                return;
            }

            program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
            if (program == 0) {
                return;
            }
            int aPos = GLES20.glGetAttribLocation(program, "aPos");
            int aTex = GLES20.glGetAttribLocation(program, "aTex");
            int uTex = GLES20.glGetUniformLocation(program, "uTex");

            GLES20.glGenTextures(1, textures, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);

            int[] sw = new int[1];
            int[] sh = new int[1];
            while (running) {
                EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_WIDTH, sw, 0);
                EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_HEIGHT, sh, 0);
                int width = sw[0];
                int height = sh[0];
                if (width <= 0 || height <= 0) {
                    sleepQuietly(100);
                    continue;
                }
                GLES20.glViewport(0, 0, width, height);
                GLES20.glClearColor(0f, 0f, 0f, 1f);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                GLES20.glUseProgram(program);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
                GLES20.glUniform1i(uTex, 0);

                float[] quad = buildQuad(width, height, bitmap.getWidth(), bitmap.getHeight(), mirror);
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
                sleepQuietly(200);
            }
        } catch (Throwable ignored) {
        } finally {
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
                    if (context != null && context != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(display, context);
                    }
                    EGL14.eglTerminate(display);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static float[] buildQuad(int surfaceWidth, int surfaceHeight, int bitmapWidth, int bitmapHeight) {
        return buildQuad(surfaceWidth, surfaceHeight, bitmapWidth, bitmapHeight, false);
    }

    /** Aspect-fit the bitmap into the surface (centered, black letterbox), optional horizontal mirror. */
    static float[] buildQuad(int surfaceWidth, int surfaceHeight, int bitmapWidth, int bitmapHeight, boolean mirror) {
        float surfaceAspect = surfaceWidth / (float) surfaceHeight;
        float bitmapAspect = bitmapWidth / (float) bitmapHeight;
        float sx = 1f;
        float sy = 1f;
        if (bitmapAspect > surfaceAspect) {
            sy = surfaceAspect / bitmapAspect;
        } else {
            sx = bitmapAspect / surfaceAspect;
        }
        // x, y, u, v — triangle strip: bottom-left, bottom-right, top-left, top-right.
        // GLUtils.texImage2D stores the first bitmap row at v=0 (top of image).
        float u0 = mirror ? 1f : 0f;
        float u1 = mirror ? 0f : 1f;
        return new float[]{
                -sx, -sy, u0, 1f,
                sx, -sy, u1, 1f,
                -sx, sy, u0, 0f,
                sx, sy, u1, 0f
        };
    }

    private static int createProgram(String vertexSource, String fragmentSource) {
        int vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource);
        int fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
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
