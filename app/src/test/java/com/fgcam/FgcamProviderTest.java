package com.fgcam;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FgcamProviderTest {

    @Test
    public void acceptsPlainFileNames() {
        assertTrue(FgcamProvider.isSafeName("virtual.mp4"));
        assertTrue(FgcamProvider.isSafeName("1000.bmp"));
        assertTrue(FgcamProvider.isSafeName("no-silent.jpg"));
        assertTrue(FgcamProvider.isSafeName("private_dir.jpg"));
    }

    @Test
    public void rejectsTraversalAndEmptyNames() {
        assertFalse(FgcamProvider.isSafeName(null));
        assertFalse(FgcamProvider.isSafeName(""));
        assertFalse(FgcamProvider.isSafeName("."));
        assertFalse(FgcamProvider.isSafeName(".."));
        assertFalse(FgcamProvider.isSafeName("../virtual.mp4"));
        assertFalse(FgcamProvider.isSafeName("/etc/passwd"));
        assertFalse(FgcamProvider.isSafeName("sub/dir.mp4"));
        assertFalse(FgcamProvider.isSafeName("a\\b.mp4"));
        assertFalse(FgcamProvider.isSafeName("bad\0name"));
    }

    @Test
    public void validatesPackageNamesForProfiles() {
        assertTrue(FgcamProvider.isSafePackage("com.example.app"));
        assertTrue(FgcamProvider.isSafePackage("io.github.some_user.app"));
        assertFalse(FgcamProvider.isSafePackage(null));
        assertFalse(FgcamProvider.isSafePackage(""));
        assertFalse(FgcamProvider.isSafePackage("."));
        assertFalse(FgcamProvider.isSafePackage(".."));
        assertFalse(FgcamProvider.isSafePackage("com/evil"));
        assertFalse(FgcamProvider.isSafePackage("com\\evil"));
        assertFalse(FgcamProvider.isSafePackage("com evil"));
    }

    @Test
    public void rejectsOverlongNames() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 129; i++) {
            sb.append('a');
        }
        assertFalse(FgcamProvider.isSafeName(sb.toString()));
        assertTrue(FgcamProvider.isSafeName(sb.substring(0, 128)));
    }
}
