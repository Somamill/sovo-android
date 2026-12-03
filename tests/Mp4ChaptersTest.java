package dev.sovo.player;

import java.io.FileInputStream;
import java.nio.channels.FileChannel;
import java.util.List;

public final class Mp4ChaptersTest {
    public static void main(String[] args) throws Exception {
        for (String path : args) {
            try (FileInputStream input = new FileInputStream(path)) {
                FileChannel reader = input.getChannel();
                List<Mp4Chapters.Chapter> chapters = Mp4Chapters.read(reader, 0, reader.size(), 30_000);
                if (path.endsWith(".broken")) {
                    if (!chapters.isEmpty()) throw new AssertionError("Truncated M4B exposed chapters");
                    continue;
                }
                if (chapters.size() != 3 ||
                    !chapters.get(0).title.equals("Opening") || chapters.get(0).start != 0 ||
                    !chapters.get(1).title.equals("Second chapter") || chapters.get(1).start != 10_000 ||
                    !chapters.get(2).title.equals("Closing") || chapters.get(2).start != 20_000) {
                    throw new AssertionError("Unexpected chapter table: " + path + " (" + chapters.size() + " entries)");
                }
            }
        }
        System.out.println("PASS: chapter titles, millisecond offsets and invalid-file fallback.");
    }
}
