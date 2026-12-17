package com.fgcam;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ImageSurfaceRendererTest {

    // Layout of each vertex in buildQuad(): x, y, u, v (4 floats per vertex, 4 vertices).
    @Test
    public void squareBitmapInTallSurfaceLetterboxesVertically() {
        float[] q = ImageSurfaceRenderer.buildQuad(1080, 1920, 1000, 1000);
        // sx = 1 (full width), sy = surfaceAspect / bitmapAspect = 0.5625
        assertEquals(-1f, q[0], 0.0001f);
        assertEquals(-0.5625f, q[1], 0.0001f);
        assertEquals(1f, q[4], 0.0001f);
        assertEquals(-0.5625f, q[5], 0.0001f);
        assertEquals(-1f, q[8], 0.0001f);
        assertEquals(0.5625f, q[9], 0.0001f);
        assertEquals(1f, q[12], 0.0001f);
        assertEquals(0.5625f, q[13], 0.0001f);
    }

    @Test
    public void wideBitmapInTallSurfaceLetterboxesVertically() {
        float[] q = ImageSurfaceRenderer.buildQuad(1080, 1920, 1920, 1080);
        float expectedSy = (1080f / 1920f) / (1920f / 1080f);
        assertEquals(-1f, q[0], 0.0001f);
        assertEquals(-expectedSy, q[1], 0.0001f);
        assertEquals(expectedSy, q[9], 0.0001f);
    }

    @Test
    public void tallBitmapInWideSurfacePillarboxesHorizontally() {
        float[] q = ImageSurfaceRenderer.buildQuad(1920, 1080, 1080, 1920);
        // bitmapAspect = 0.5625 < surfaceAspect = 1.777..., sx = bitmapAspect / surfaceAspect
        float expectedSx = (1080f / 1920f) / (1920f / 1080f);
        assertEquals(-expectedSx, q[0], 0.0001f);
        assertEquals(-1f, q[1], 0.0001f);
        assertEquals(-expectedSx, q[8], 0.0001f);
        assertEquals(1f, q[9], 0.0001f);
    }

    @Test
    public void textureCoordinatesCoverWholeImageAndUpright() {
        float[] q = ImageSurfaceRenderer.buildQuad(1000, 1000, 1000, 1000);
        // bottom-left: (0,1), bottom-right: (1,1), top-left: (0,0), top-right: (1,0)
        assertEquals(0f, q[2], 0.0001f);
        assertEquals(1f, q[3], 0.0001f);
        assertEquals(1f, q[6], 0.0001f);
        assertEquals(1f, q[7], 0.0001f);
        assertEquals(0f, q[10], 0.0001f);
        assertEquals(0f, q[11], 0.0001f);
        assertEquals(1f, q[14], 0.0001f);
        assertEquals(0f, q[15], 0.0001f);
    }
}
