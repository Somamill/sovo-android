package dev.sovo.player;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public final class PortableProgressTest {
    private static final String FIXTURE = "{\"format\":\"sovo.progress\",\"version\":1,\"title\":\"Écoute · 聴く\"," +
        "\"durationMs\":30000,\"positionMs\":12500,\"bookmarks\":[{\"positionMs\":10000,\"note\":\"Café · 本\"}," +
        "{\"positionMs\":10000,\"note\":\"Café · 本\"},{\"positionMs\":28000,\"note\":\"\"}]}";

    private static PortableProgress decode(String value) throws Exception {
        return PortableProgress.read(new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Portable progress validation failed");
    }

    private static void reject(String value) throws Exception {
        try {
            decode(value);
            throw new AssertionError("Invalid file accepted");
        } catch (java.io.IOException | org.json.JSONException expected) { }
    }

    public static void main(String[] args) throws Exception {
        PortableProgress data = decode(FIXTURE);
        PortableProgress.Timeline timeline = new PortableProgress.Timeline(new long[]{10_000, 3_000, 17_000});
        check(data.matches(" E\u0301coute · 聴く ", timeline.duration()));
        check(!data.matches("Other title", timeline.duration()));
        check(!data.matches(data.title, 33_001));
        Books.Bookmark position = timeline.locate(data.position, "");
        check(position.track == 1 && position.position == 2500);
        check(timeline.offset(position.track, position.position) == data.position);
        Books.Bookmark mark = timeline.locate(data.bookmarks.get(0).position, data.bookmarks.get(0).note);
        check(mark.track == 1 && mark.position == 0 && mark.note.equals("Café · 本"));
        check(timeline.locate(31_000, "").position == 17_000);
        byte[] roundTrip = data.encode();
        check(PortableProgress.read(new ByteArrayInputStream(roundTrip)).bookmarks.get(0).note.equals(mark.note));
        reject(FIXTURE.replace("\"version\":1", "\"version\":2"));
        reject(FIXTURE.replace("12500", "-1"));
        reject(FIXTURE.replace("12500", "30001"));
        reject(FIXTURE.replace("12500", "\"12500\""));
        reject(FIXTURE + " trailing");
        reject(FIXTURE + new String(new char[PortableProgress.SIZE_LIMIT]).replace('\0', ' '));
        System.out.println("Portable progress checks passed");
    }
}
