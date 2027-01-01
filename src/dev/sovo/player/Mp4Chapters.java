package dev.sovo.player;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads Nero chapter lists and QuickTime chapter tracks without reading audio payloads. */
final class Mp4Chapters {
    private static final int MAX_CHAPTERS = 10_000;
    private static final long MAX_TABLE_BYTES = 512_000;

    static final class Chapter {
        final int start;
        final String title;

        Chapter(int start, String title) {
            this.start = start;
            this.title = title;
        }
    }

    private static final class Box {
        final String type;
        final long data, end;

        Box(String type, long data, long end) {
            this.type = type;
            this.data = data;
            this.end = end;
        }
    }

    private final FileChannel file;
    private final long offset, length;

    private Mp4Chapters(FileChannel file, long offset, long length) {
        this.file = file;
        this.offset = offset;
        this.length = length;
    }

    static List<Chapter> read(FileChannel file, long offset, long length, int duration) {
        try {
            if (offset < 0 || length <= 0 || duration <= 0) return Collections.emptyList();
            return new Mp4Chapters(file, offset, length).chapters(duration);
        } catch (IOException | RuntimeException invalid) {
            return Collections.emptyList();
        }
    }

    private List<Chapter> chapters(int duration) throws IOException {
        Box movie = child(new Box("", 0, length), "moov");
        List<Chapter> chapters = Collections.emptyList();
        try {
            chapters = nero(child(child(movie, "udta"), "chpl"), duration);
        } catch (IOException | RuntimeException invalidNeroList) {
            // Some files have a usable QuickTime chapter track alongside an invalid Nero list.
        }
        if (!chapters.isEmpty()) return chapters;
        List<Box> tracks = children(movie, "trak");
        Map<Integer, Box> byId = new HashMap<>();
        for (Box track : tracks) {
            if (Thread.currentThread().isInterrupted()) return chapters;
            try {
                Box header = child(track, "tkhd");
                if (header == null || header.end == header.data) continue;
                int version = bytes(header.data, 1).get() & 255;
                if (version != 0 && version != 1) continue;
                int idOffset = version == 1 ? 20 : 12;
                if (header.end - header.data < idOffset + 4) continue;
                int id = bytes(header.data + idOffset, 4).getInt();
                if (id != 0) byId.putIfAbsent(id, track);
            } catch (IOException | RuntimeException invalidTrack) {
                // A damaged unrelated track must not hide an intact chapter list.
            }
        }
        Set<Integer> attempted = new HashSet<>();
        int referenceBudget = MAX_CHAPTERS;
        for (Box track : tracks) {
            if (Thread.currentThread().isInterrupted() || referenceBudget == 0) return chapters;
            ByteBuffer references;
            try {
                Box reference = child(child(track, "tref"), "chap");
                if (reference == null || reference.end - reference.data > MAX_CHAPTERS * 4L) continue;
                references = table(reference);
                if (references.remaining() % 4 != 0) continue;
            } catch (IOException | RuntimeException invalidReference) {
                continue;
            }
            // QuickTime track reference atoms contain a list of 32-bit IDs.
            // Preserve movie/reference order, returning the first usable list.
            while (references.hasRemaining()) {
                if (Thread.currentThread().isInterrupted() || referenceBudget == 0) return chapters;
                referenceBudget--;
                int id = references.getInt();
                Box candidate = byId.get(id);
                if (candidate == null || !attempted.add(id)) continue;
                try {
                    List<Chapter> found = textTrack(child(candidate, "mdia"), duration);
                    if (!found.isEmpty()) return found;
                } catch (IOException | RuntimeException invalidChapterTrack) {
                    // Try later references before falling back to file-level playback.
                }
            }
        }
        return chapters;
    }

    private List<Chapter> nero(Box box, int duration) throws IOException {
        if (box == null) return Collections.emptyList();
        ByteBuffer list = table(box);
        int version = list.get() & 255;
        list.position(version == 0 ? 4 : 8);
        int count = list.get() & 255;
        List<Chapter> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            long millis = list.getLong() / 10_000;
            byte[] title = new byte[list.get() & 255];
            list.get(title);
            add(result, millis, duration, title);
        }
        return result;
    }

    private List<Chapter> textTrack(Box media, int duration) throws IOException {
        Box header = child(media, "mdhd");
        Box samples = child(child(media, "minf"), "stbl");
        Box sizesBox = child(samples, "stsz");
        Box chunksBox = child(samples, "stco");
        boolean wide = chunksBox == null;
        if (wide) chunksBox = child(samples, "co64");
        ByteBuffer sizes = table(sizesBox);
        ByteBuffer chunks = table(chunksBox);
        ByteBuffer mapping = table(child(samples, "stsc"));
        ByteBuffer timing = table(child(samples, "stts"));
        if (header == null || header.end <= header.data) return Collections.emptyList();
        int version = bytes(header.data, 1).get() & 255;
        if (version != 0 && version != 1) return Collections.emptyList();
        int timescaleOffset = version == 1 ? 20 : 12;
        if (header.end - header.data < timescaleOffset + 4) return Collections.emptyList();
        long timescale = unsigned(bytes(header.data + timescaleOffset, 4).getInt());
        if (timescale == 0) return Collections.emptyList();

        sizes.position(4);
        int constantSize = sizes.getInt();
        int chapterCount = count(sizes);
        if (constantSize == 0) limitEntries(sizes, chapterCount, 4);
        chunks.position(4);
        int chunkCount = count(chunks);
        limitEntries(chunks, chunkCount, wide ? 8 : 4);
        mapping.position(4);
        int mappingCount = count(mapping);
        limitEntries(mapping, mappingCount, 12);
        timing.position(4);
        int timingCount = count(timing);
        limitEntries(timing, timingCount, 8);
        if (mappingCount == 0 || timingCount == 0) return Collections.emptyList();

        List<Chapter> result = new ArrayList<>();
        int firstChunk = mapping.getInt();
        int perChunk = mapping.getInt();
        mapping.getInt();
        if (firstChunk != 1) return Collections.emptyList();
        int sample = 0, remainingTimes = 0;
        long elapsed = 0, step = 0;
        for (int chunk = 1; chunk <= chunkCount && sample < chapterCount; chunk++) {
            while (mapping.hasRemaining() && mapping.getInt(mapping.position()) == chunk) {
                mapping.getInt();
                perChunk = mapping.getInt();
                mapping.getInt();
            }
            if (perChunk <= 0 || perChunk > MAX_CHAPTERS) throw new IOException("Invalid chunk");
            long position = wide ? chunks.getLong() : unsigned(chunks.getInt());
            for (int i = 0; i < perChunk && sample < chapterCount; i++, sample++) {
                if (remainingTimes == 0) {
                    remainingTimes = timing.getInt();
                    step = unsigned(timing.getInt());
                    if (remainingTimes <= 0) throw new IOException("Invalid timing");
                }
                int size = constantSize == 0 ? sizes.getInt() : constantSize;
                if (size < 2 || size > 65_536) throw new IOException("Invalid chapter sample");
                int titleLength = bytes(position, 2).getShort() & 65_535;
                if (titleLength > size - 2) throw new IOException("Invalid chapter title");
                add(result, elapsed * 1000 / timescale, duration, bytes(position + 2, titleLength).array());
                position += size;
                remainingTimes--;
                elapsed += step;
            }
        }
        return sample == chapterCount ? result : Collections.emptyList();
    }

    private static void add(List<Chapter> list, long millis, int duration, byte[] title) {
        if (millis < 0 || millis >= duration || (!list.isEmpty() && millis <= list.get(list.size() - 1).start)) return;
        list.add(new Chapter((int) millis, new String(title, StandardCharsets.UTF_8).trim()));
    }

    private Box child(Box parent, String type) throws IOException {
        List<Box> matches = children(parent, type);
        return matches.isEmpty() ? null : matches.get(0);
    }

    private List<Box> children(Box parent, String type) throws IOException {
        List<Box> result = new ArrayList<>();
        if (parent == null) return result;
        long position = parent.data;
        for (int i = 0; position <= parent.end - 8 && i < 20_000; i++) {
            ByteBuffer header = bytes(position, 8);
            long size = unsigned(header.getInt());
            byte[] name = new byte[4];
            header.get(name);
            int headSize = 8;
            if (size == 1) {
                size = bytes(position + 8, 8).getLong();
                headSize = 16;
            } else if (size == 0) {
                size = parent.end - position;
            }
            if (size < headSize || size > parent.end - position) throw new IOException("Invalid box");
            String nameString = new String(name, StandardCharsets.ISO_8859_1);
            if (type.equals(nameString)) {
                result.add(new Box(nameString, position + headSize, position + size));
            }
            position += size;
        }
        return result;
    }

    private ByteBuffer table(Box box) throws IOException {
        if (box == null || box.end - box.data > MAX_TABLE_BYTES) throw new IOException("Invalid table");
        return bytes(box.data, (int) (box.end - box.data));
    }

    private ByteBuffer bytes(long start, int size) throws IOException {
        if (start < 0 || size < 0 || start > length - size || start > Long.MAX_VALUE - offset) {
            throw new IOException("Invalid byte range");
        }
        ByteBuffer data = ByteBuffer.allocate(size);
        while (data.hasRemaining()) {
            if (file.read(data, offset + start + data.position()) <= 0) throw new IOException("Incomplete box");
        }
        data.flip();
        return data;
    }

    private static int count(ByteBuffer table) throws IOException {
        int value = table.getInt();
        if (value < 0 || value > MAX_CHAPTERS) throw new IOException("Invalid chapter table count");
        return value;
    }

    /** Read only declared entries; a truncated table must not win over a usable later track. */
    private static void limitEntries(ByteBuffer table, int entries, int entryBytes) throws IOException {
        int bytes = entries * entryBytes; // count() bounds entries to MAX_CHAPTERS.
        if (bytes > table.remaining()) throw new IOException("Truncated chapter table");
        table.limit(table.position() + bytes);
    }

    private static long unsigned(int value) {
        return Integer.toUnsignedLong(value);
    }
}
