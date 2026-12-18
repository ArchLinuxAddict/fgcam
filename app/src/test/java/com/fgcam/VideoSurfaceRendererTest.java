package com.fgcam;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VideoSurfaceRendererTest {

    private static final float EPS = 0.0001f;

    @Test
    public void letterboxLandscapeVideoInPortraitSurface() {
        // surface 1080x2340, video 900x720 (5:4 landscape)
        float sa = 1080f / 2340f;
        float va = 900f / 720f;
        float sy = sa / va;
        float[] q = VideoSurfaceRenderer.buildQuad(1080, 2340, 900, 720, false, false);
        assertEquals(-1f, q[0], EPS);
        assertEquals(-sy, q[1], EPS);
        assertEquals(1f, q[4], EPS);
        assertEquals(-sy, q[5], EPS);
        assertEquals(-1f, q[8], EPS);
        assertEquals(sy, q[9], EPS);
        assertEquals(1f, q[12], EPS);
        assertEquals(sy, q[13], EPS);
        // full texture coordinates, v=0 at bottom vertex
        assertEquals(0f, q[2], EPS);
        assertEquals(0f, q[3], EPS);
        assertEquals(1f, q[6], EPS);
        assertEquals(1f, q[11], EPS);
    }

    @Test
    public void cropFillLandscapeVideoInPortraitSurfaceCropsSides() {
        float sa = 1080f / 2340f;
        float va = 900f / 720f;
        float fraction = sa / va;
        float u0 = (1f - fraction) / 2f;
        float u1 = 1f - u0;
        float[] q = VideoSurfaceRenderer.buildQuad(1080, 2340, 900, 720, false, true);
        // full-screen quad
        assertEquals(-1f, q[0], EPS);
        assertEquals(-1f, q[1], EPS);
        assertEquals(1f, q[4], EPS);
        assertEquals(-1f, q[5], EPS);
        // cropped texture coordinates
        assertEquals(u0, q[2], EPS);
        assertEquals(u1, q[6], EPS);
        assertEquals(0f, q[3], EPS);
        assertEquals(1f, q[11], EPS);
    }

    @Test
    public void cropFillPortraitVideoInLandscapeSurfaceCropsTopBottom() {
        float sa = 1920f / 1080f;
        float va = 720f / 1280f;
        float fraction = va / sa;
        float v0 = (1f - fraction) / 2f;
        float v1 = 1f - v0;
        float[] q = VideoSurfaceRenderer.buildQuad(1920, 1080, 720, 1280, false, true);
        assertEquals(-1f, q[0], EPS);
        assertEquals(1f, q[4], EPS);
        assertEquals(0f, q[2], EPS);
        assertEquals(1f, q[6], EPS);
        assertEquals(v0, q[3], EPS);
        assertEquals(v1, q[11], EPS);
    }

    @Test
    public void mirrorSwapsTextureUCoordinates() {
        float[] normal = VideoSurfaceRenderer.buildQuad(1000, 1000, 1000, 1000, false, false);
        float[] mirrored = VideoSurfaceRenderer.buildQuad(1000, 1000, 1000, 1000, true, false);
        assertEquals(normal[2], mirrored[6], EPS);
        assertEquals(normal[6], mirrored[2], EPS);
        // v coordinates unchanged
        assertEquals(normal[3], mirrored[3], EPS);
        assertEquals(normal[11], mirrored[11], EPS);
    }
}
