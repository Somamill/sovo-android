package dev.sovo.player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;

/** Synthetic MP4 metadata only: no audio, no Android APIs or FFmpeg dependency. */
public final class Mp4ChapterReferenceTest {
    private static final String[] TITLES = {"Opening", "第二章", "Closing"};
    private static int checks;
    private static final java.util.ArrayList<String> failures = new java.util.ArrayList<>();

    private static byte[] ints(int... values) {
        ByteBuffer data = ByteBuffer.allocate(values.length * 4);
        for (int value : values) data.putInt(value);
        return data.array();
    }

    private static byte[] join(byte[]... chunks) throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        for (byte[] chunk : chunks) data.write(chunk);
        return data.toByteArray();
    }

    private static byte[] box(String type, byte[]... children) throws Exception {
        byte[] body = join(children);
        return join(ints(body.length + 8), type.getBytes(StandardCharsets.US_ASCII), body);
    }

    private static byte[] trackHeader(int id) throws Exception {
        return box("tkhd", ints(1, 0, 0, id, 0));
    }

    private static byte[] referringTrack(int id, int... references) throws Exception {
        return box("trak", trackHeader(id), box("tref", box("chap", ints(references))));
    }

    private static byte[] samples(String[] titles) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream stream = new DataOutputStream(bytes);
        for (String title : titles) {
            byte[] utf8 = title.getBytes(StandardCharsets.UTF_8);
            stream.writeShort(utf8.length);
            stream.write(utf8);
        }
        return bytes.toByteArray();
    }

    private static byte[] textTrack(int id, int timescale, String[] titles, int chunkOffset, int step)
            throws Exception {
        int[] sizes = new int[titles.length + 3];
        sizes[2] = titles.length;
        for (int i = 0; i < titles.length; i++) sizes[i + 3] = titles[i].getBytes(StandardCharsets.UTF_8).length + 2;
        return textTrackTables(id, timescale, step * titles.length, sizes, ints(0, 1, chunkOffset),
                ints(0, 1, 1, titles.length, 1), ints(0, 1, titles.length, step));
    }

    private static byte[] textTrackTables(int id, int timescale, int duration, int[] sizes,
            byte[] chunks, byte[] mapping, byte[] timing) throws Exception {
        return textTrackHeader(id, ints(0, 0, 0, timescale, duration), sizes, chunks, mapping, timing);
    }

    private static byte[] textTrackHeader(int id, byte[] header, int[] sizes, byte[] chunks,
            byte[] mapping, byte[] timing) throws Exception {
        return textTrackHeader(id, header, sizes, chunks, mapping, timing, false);
    }

    private static byte[] textTrackHeader(int id, byte[] header, int[] sizes, byte[] chunks,
            byte[] mapping, byte[] timing, boolean wide) throws Exception {
        return box("trak", trackHeader(id), box("mdia",
            box("mdhd", header),
            box("minf", box("stbl",
                box("stsz", ints(sizes)),
                box(wide ? "co64" : "stco", chunks),
                box("stsc", mapping),
                box("stts", timing)))));
    }

    private static byte[] movie(byte[] media, byte[]... tracks) throws Exception {
        return join(box("mdat", media), box("moov", tracks));
    }

    private static byte[] nero(String title) throws Exception {
        byte[] utf8 = title.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream stream = new DataOutputStream(bytes);
        stream.writeInt(0); // version zero and flags
        stream.writeByte(1);
        stream.writeLong(0);
        stream.writeByte(utf8.length);
        stream.write(utf8);
        return box("udta", box("chpl", bytes.toByteArray()));
    }

    private static void expect(String name, byte[] file, int prefix, String[] titles, int step) throws Exception {
        Path temp = Files.createTempFile("sovo-chapters-", ".m4b");
        try {
            byte[] before = new byte[prefix];
            Arrays.fill(before, (byte) 0x5a);
            Files.write(temp, join(before, file));
            try (FileChannel reader = FileChannel.open(temp, StandardOpenOption.READ)) {
                List<Mp4Chapters.Chapter> chapters = Mp4Chapters.read(reader, prefix, file.length, 30_000);
                if (chapters.size() != titles.length) {
                    throw new AssertionError(name + ": expected " + titles.length + " chapters, got " + chapters.size());
                }
                for (int i = 0; i < titles.length; i++) {
                    if (!titles[i].equals(chapters.get(i).title) || chapters.get(i).start != i * step) {
                        throw new AssertionError(name + ": incorrect chapter " + i);
                    }
                }
            }
            checks++;
        } catch (AssertionError failed) {
            failures.add(failed.getMessage());
        } finally {
            Files.delete(temp);
        }
    }

    public static void main(String[] args) throws Exception {
        byte[] media = samples(TITLES);
        byte[] valid = textTrack(20, 1000, TITLES, 8, 10_000);
        byte[] empty = textTrack(10, 0, TITLES, 8, 10_000);
        byte[] broken = box("trak", trackHeader(11), box("mdia"));
        byte[] shortHeader = box("trak", box("tkhd", new byte[1]));
        String[] alternative = {"Other opening", "Other second", "Other closing"};
        byte[] otherMedia = samples(alternative);
        byte[] both = join(media, otherMedia);
        byte[] other = textTrack(30, 1000, alternative, 8 + media.length, 10_000);
        String[] none = {};

        expect("single chapter reference", movie(media, referringTrack(1, 20), valid), 0, TITLES, 10_000);
        expect("missing first ID", movie(media, referringTrack(1, 999, 20), valid), 0, TITLES, 10_000);
        expect("empty first chapter table", movie(media, referringTrack(1, 10, 20), empty, valid), 0, TITLES, 10_000);
        expect("broken first chapter table", movie(media, referringTrack(1, 11, 20), broken, valid), 0, TITLES, 10_000);
        expect("later referring track", movie(media, referringTrack(1, 10), referringTrack(2, 20), empty, valid), 0, TITLES, 10_000);
        expect("later reference with nonzero asset offset", movie(media, referringTrack(1, 11, 11, 20), broken, valid), 31, TITLES, 10_000);
        expect("truncated unrelated header", movie(media, shortHeader, referringTrack(1, 20), valid), 0, TITLES, 10_000);
        int[] oversized = new int[10_001];
        Arrays.fill(oversized, 999);
        expect("oversized references skipped", movie(media, referringTrack(1, oversized), referringTrack(2, 20), valid), 0, TITLES, 10_000);
        byte[] misaligned = box("trak", trackHeader(1), box("tref", box("chap", join(ints(11), new byte[1]))));
        expect("misaligned references skipped", movie(media, misaligned, referringTrack(2, 20), broken, valid), 0, TITLES, 10_000);
        expect("first usable list wins", movie(both, referringTrack(1, 30, 20), valid, other), 0, alternative, 10_000);
        int[] otherSizes = new int[alternative.length + 3];
        otherSizes[2] = alternative.length;
        for (int i = 0; i < alternative.length; i++)
            otherSizes[i + 3] = alternative[i].getBytes(StandardCharsets.UTF_8).length + 2;
        int otherOffset = 8 + media.length;
        byte[] chunks = ints(0, 1, otherOffset);
        byte[] mapping = ints(0, 1, 1, alternative.length, 1);
        byte[] timing = ints(0, 1, alternative.length, 10_000);
        byte[] truncatedMapping = textTrackTables(30, 1000, 30_000, otherSizes, chunks,
                ints(0, 2, 1, alternative.length, 1), timing);
        byte[] truncatedTiming = textTrackTables(30, 1000, 30_000, otherSizes, chunks,
                mapping, ints(0, 2, alternative.length, 10_000));
        byte[] truncatedChunks = textTrackTables(30, 1000, 30_000, otherSizes,
                ints(0, 2, otherOffset), mapping, timing);
        expect("declared mapping table truncated", movie(both, referringTrack(1, 30, 20),
                truncatedMapping, valid), 0, TITLES, 10_000);
        expect("declared timing table truncated", movie(both, referringTrack(1, 30, 20),
                truncatedTiming, valid), 0, TITLES, 10_000);
        expect("declared chunk table truncated", movie(both, referringTrack(1, 30, 20),
                truncatedChunks, valid), 0, TITLES, 10_000);
        byte[] unsupportedHeader = textTrackHeader(30, ints(2 << 24, 0, 0, 1000, 30_000),
                otherSizes, chunks, mapping, timing);
        // The old timescale read extends outside this 12-byte mdhd payload into the sibling minf
        // size; that nonzero word can look like a timescale and mask a later valid reference.
        byte[] truncatedHeader = textTrackHeader(30, ints(0, 0, 0),
                otherSizes, chunks, mapping, timing);
        expect("unsupported media header version falls back", movie(both, referringTrack(1, 30, 20),
                unsupportedHeader, valid), 0, TITLES, 10_000);
        expect("truncated media header cannot read sibling bytes", movie(both, referringTrack(1, 30, 20),
                truncatedHeader, valid), 0, TITLES, 10_000);
        byte[] wideHeader = textTrackHeader(30, ints(1 << 24, 0, 0, 0, 0, 1000, 0, 30_000),
                otherSizes, chunks, mapping, timing);
        expect("valid version-one media header", movie(both, referringTrack(1, 30, 20),
                wideHeader, valid), 0, alternative, 10_000);
        byte[] header = ints(0, 0, 0, 1000, 30_000);
        byte[] wideChunks = ByteBuffer.allocate(16).putInt(0).putInt(1).putLong(otherOffset).array();
        byte[] wideTrack = textTrackHeader(30, header, otherSizes, wideChunks, mapping, timing, true);
        expect("valid co64 chunk offset with nonzero asset offset", movie(both, referringTrack(1, 30, 20),
                wideTrack, valid), 31, alternative, 10_000);
        byte[] badWideChunks = ByteBuffer.allocate(16).putInt(0).putInt(2).putLong(otherOffset).array();
        byte[] badWideTrack = textTrackHeader(30, header, otherSizes, badWideChunks, mapping, timing, true);
        expect("declared co64 chunk table truncated", movie(both, referringTrack(1, 30, 20),
                badWideTrack, valid), 31, TITLES, 10_000);
        // A complete two-chunk track with two timing runs remains supported.
        int firstSampleSize = otherSizes[3];
        byte[] split = textTrackTables(30, 1000, 30_000, otherSizes,
                ints(0, 2, otherOffset, otherOffset + firstSampleSize),
                ints(0, 2, 1, 1, 1, 2, 2, 1), ints(0, 2, 1, 10_000, 2, 10_000));
        expect("complete multi-chunk and timing table", movie(both, referringTrack(1, 30, 20),
                split, valid), 0, alternative, 10_000);
        expect("Nero takes priority", movie(media, nero("Nero list"), referringTrack(1, 20), valid), 0, new String[]{"Nero list"}, 0);
        expect("no usable chapter list", movie(media, referringTrack(1, 10, 11, 999), empty, broken), 0, none, 0);
        expect("no chapter reference", movie(media, valid), 0, none, 0);
        expect("truncated file", Arrays.copyOf(movie(media, referringTrack(1, 20), valid), 20), 0, none, 0);
        if (!failures.isEmpty()) throw new AssertionError(checks + " passed; " + failures.size() + " failed: " + failures);
        System.out.println("PASS: " + checks + " QuickTime chapter reference cases");
    }
}
