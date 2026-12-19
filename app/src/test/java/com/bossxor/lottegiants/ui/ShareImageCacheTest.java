package com.bossxor.lottegiants.ui;

import static org.junit.Assert.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ShareImageCacheTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void delayedFirstReaderGetsFirstShareBytes() throws IOException {
        File folder = tmp.newFolder();
        File first = ShareImageCache.write(folder, out -> out.write(1));
        File second = ShareImageCache.write(folder, out -> out.write(2));
        assertNotEquals(first, second);
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(first.toPath()));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(second.toPath()));
    }

    @Test public void capPreservesRecentAttachmentsAndReclaimsExpiredOnes() throws IOException {
        File folder = tmp.newFolder();
        File oldest = ShareImageCache.write(folder, out -> out.write(1));
        for (int i = 1; i < ShareImageCache.MAX_FILES; i++) {
            ShareImageCache.write(folder, out -> out.write(2));
        }
        assertThrows(IOException.class, () -> ShareImageCache.write(folder, out -> out.write(3)));
        assertTrue(oldest.exists());
        assertTrue(oldest.setLastModified(System.currentTimeMillis() - ShareImageCache.RETAIN_MILLIS - 60_000));
        File recent = ShareImageCache.write(folder, out -> out.write(4));
        assertFalse(oldest.exists());
        assertTrue(recent.exists());
        assertEquals(ShareImageCache.MAX_FILES, folder.listFiles().length);
    }

    @Test public void failedEncoderDoesNotRetainPartialAttachment() throws IOException {
        File folder = tmp.newFolder();
        assertThrows(IOException.class, () -> ShareImageCache.write(folder, out -> {
            out.write(7);
            throw new IOException("synthetic encoder failure");
        }));
        assertEquals(0, folder.listFiles().length);
    }
}
