package dev.sovo.player;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Versioned, track-independent listening state. No paths, credentials or audio. */
final class PortableProgress {
    static final int SIZE_LIMIT = 256 * 1024;
    static final long DURATION_LIMIT = 31_536_000_000L;
    static final int TOLERANCE = 3_000;
    static final String FORMAT = "sovo.progress";

    static final class Mark {
        final long position;
        final String note;

        Mark(long position, String note) {
            this.position = position;
            this.note = note;
        }
    }

    final String title;
    final long duration, position;
    final List<Mark> bookmarks;

    PortableProgress(String title, long duration, long position, List<Mark> bookmarks) {
        this.title = title;
        this.duration = duration;
        this.position = position;
        this.bookmarks = bookmarks;
    }

    static PortableProgress read(InputStream stream) throws IOException, JSONException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            if (count > SIZE_LIMIT - bytes.size()) throw new IOException("Progress file too large");
            bytes.write(buffer, 0, count);
        }
        String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        org.json.JSONTokener tokenizer = new org.json.JSONTokener(json);
        Object value = tokenizer.nextValue();
        if (!(value instanceof JSONObject) || tokenizer.nextClean() != '\0') throw new JSONException("Invalid progress file");
        JSONObject payload = (JSONObject) value;
        if (!FORMAT.equals(payload.get("format")) || integer(payload, "version") != 1) {
            throw new JSONException("Unsupported progress format");
        }
        String title = string(payload, "title");
        long duration = integer(payload, "durationMs");
        long position = integer(payload, "positionMs");
        JSONArray items = payload.getJSONArray("bookmarks");
        if (items.length() > 1000) throw new JSONException("Too many bookmarks");
        List<Mark> marks = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            marks.add(new Mark(integer(item, "positionMs"), string(item, "note")));
        }
        PortableProgress result = new PortableProgress(title, duration, position, marks);
        result.validate();
        return result;
    }

    byte[] encode() throws JSONException {
        validate();
        JSONArray marks = new JSONArray();
        for (Mark mark : bookmarks) marks.put(new JSONObject().put("positionMs", mark.position).put("note", mark.note));
        byte[] bytes = new JSONObject().put("format", FORMAT).put("version", 1).put("title", title)
            .put("durationMs", duration).put("positionMs", position).put("bookmarks", marks)
            .toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > SIZE_LIMIT) throw new JSONException("Progress file too large");
        return bytes;
    }

    private void validate() throws JSONException {
        if (normalize(title).isEmpty() || title.getBytes(StandardCharsets.UTF_8).length > 2048 ||
            duration < 1 || duration > DURATION_LIMIT || position < 0 || position > duration || bookmarks.size() > 1000) {
            throw new JSONException("Invalid listening progress");
        }
        for (Mark mark : bookmarks) {
            if (mark.position < 0 || mark.position > duration || mark.note.getBytes(StandardCharsets.UTF_8).length > 4096) {
                throw new JSONException("Invalid bookmark");
            }
        }
    }

    boolean matches(String otherTitle, long otherDuration) {
        return normalize(title).equals(normalize(otherTitle)) && Math.abs(duration - otherDuration) <= TOLERANCE;
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }

    private static String string(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof String)) throw new JSONException("Expected text");
        return (String) value;
    }

    private static long integer(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof Integer) && !(value instanceof Long)) throw new JSONException("Expected integer");
        return ((Number) value).longValue();
    }

    static final class Timeline {
        private final long[] endpoints;

        Timeline(long[] durations) throws IOException {
            if (durations.length == 0) throw new IOException("No audio tracks");
            endpoints = new long[durations.length + 1];
            for (int i = 0; i < durations.length; i++) {
                long length = durations[i];
                if (length <= 0 || length > Integer.MAX_VALUE || length > DURATION_LIMIT - endpoints[i]) {
                    throw new IOException("Invalid track duration");
                }
                endpoints[i + 1] = endpoints[i] + length;
            }
        }

        long duration() { return endpoints[endpoints.length - 1]; }

        long offset(int track, int position) throws IOException {
            if (track < 0 || track >= endpoints.length - 1 || position < 0) throw new IOException("Invalid track position");
            return Math.min(endpoints[track] + position, endpoints[track + 1]);
        }

        Books.Bookmark locate(long position, String note) {
            long clamped = Math.max(0, Math.min(position, duration()));
            // Find the last track whose start does not exceed the requested time.
            // Keep the final endpoint on the final track; exact internal boundaries
            // continue to identify the beginning of the next track.
            int low = 0, high = endpoints.length - 2;
            while (low < high) {
                int mid = low + (high - low + 1) / 2;
                if (endpoints[mid] <= clamped) low = mid;
                else high = mid - 1;
            }
            int track = low;
            return new Books.Bookmark(track, (int) (clamped - endpoints[track]), note);
        }
    }
}
