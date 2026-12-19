package com.bossxor.lottegiants.ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

final class ShareImageCache {
    static final long RETAIN_MILLIS = 7L * 24 * 60 * 60 * 1000;
    static final int MAX_FILES = 64;
    private static final String PREFIX = "sajik-score-";

    interface Encoder {
        void write(OutputStream stream) throws IOException;
    }

    static synchronized File write(File folder, Encoder encoder) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Share folder unavailable");
        File[] files = folder.listFiles((parent, name) -> name.startsWith(PREFIX) && name.endsWith(".png"));
        if (files == null) throw new IOException("Share folder unavailable");
        int retained = 0;
        long now = System.currentTimeMillis();
        for (File file : files) {
            long time = file.lastModified();
            if (time <= 0 || now - time < RETAIN_MILLIS || !file.delete()) retained++;
        }
        // Do not evict a recently shared attachment just to make another PNG.
        if (retained >= MAX_FILES) throw new IOException("Share cache full");
        File file = File.createTempFile(PREFIX, ".png", folder);
        boolean complete = false;
        try {
            try (FileOutputStream stream = new FileOutputStream(file)) {
                encoder.write(stream);
            }
            complete = true;
            return file;
        } finally {
            if (!complete) file.delete();
        }
    }
}
