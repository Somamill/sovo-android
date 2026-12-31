package dev.sovo.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

final class Books {
    static final class Book {
        final String id, title, author;
        final List<Uri> tracks;
        Book(String id, String title, List<Uri> tracks) {
            this(id, title, "", tracks);
        }

        Book(String id, String title, String author, List<Uri> tracks) {
            this.id = id;
            this.title = title;
            this.author = author;
            this.tracks = tracks;
        }
    }

    static final class Bookmark {
        final int track, position;
        final String note;
        Bookmark(int track, int position) {
            this(track, position, "");
        }

        Bookmark(int track, int position, String note) {
            this.track = track;
            this.position = position;
            this.note = note;
        }

        boolean matches(Bookmark other) {
            return track == other.track && position == other.position && note.equals(other.note);
        }
    }

    private final Context context;
    private final SharedPreferences library;
    private final SharedPreferences progress;
    private final SharedPreferences savedBookmarks;

    Books(Context context) {
        this.context = context.getApplicationContext();
        library = context.getSharedPreferences("library", Context.MODE_PRIVATE);
        progress = context.getSharedPreferences("progress", Context.MODE_PRIVATE);
        savedBookmarks = context.getSharedPreferences("bookmarks", Context.MODE_PRIVATE);
    }

    List<Book> all() {
        ArrayList<Book> result = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(library.getString("books", "[]"));
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                ArrayList<Uri> tracks = new ArrayList<>();
                JSONArray uris = row.getJSONArray("tracks");
                for (int j = 0; j < uris.length(); j++) tracks.add(Uri.parse(uris.getString(j)));
                if (!tracks.isEmpty()) result.add(new Book(row.getString("id"), row.getString("title"), row.optString("author"), tracks));
            }
        } catch (JSONException ignored) {
            // Preserve the stored file if it cannot be read.
        }
        result.sort((a, b) -> Long.compare(lastPlayed(b.id), lastPlayed(a.id)));
        return result;
    }

    Book latestPlayed() {
        return ResumeSelection.latest(all(), book -> lastPlayed(book.id));
    }

    Book get(String id) {
        for (Book book : all()) if (book.id.equals(id)) return book;
        return null;
    }

    void add(Book book) throws JSONException, java.io.IOException {
        JSONArray rows = new JSONArray(library.getString("books", "[]"));
        for (int i = 0; i < rows.length(); i++) {
            if (book.id.equals(rows.getJSONObject(i).getString("id"))) return;
        }
        Book enriched = readMetadata(book);
        saveBook(enriched);
    }

    private synchronized void saveBook(Book book) throws JSONException, java.io.IOException {
        JSONArray rows = new JSONArray(library.getString("books", "[]"));
        for (int i = 0; i < rows.length(); i++) {
            if (book.id.equals(rows.getJSONObject(i).getString("id"))) return;
        }
        JSONArray tracks = new JSONArray();
        for (Uri uri : book.tracks) tracks.put(uri.toString());
        rows.put(new JSONObject().put("id", book.id).put("title", book.title)
            .put("author", book.author).put("tracks", tracks));
        if (!library.edit().putString("books", rows.toString()).commit()) {
            throw new java.io.IOException("Could not save the library");
        }
    }

    synchronized void remove(Book book) throws JSONException, java.io.IOException {
        JSONArray rows = new JSONArray(library.getString("books", "[]"));
        for (int i = 0; i < rows.length(); i++) {
            if (!book.id.equals(rows.getJSONObject(i).getString("id"))) continue;
            rows.remove(i);
            if (!library.edit().putString("books", rows.toString()).commit()) {
                throw new java.io.IOException("Could not save the library");
            }
            coverFile(context, book.id).delete();
            savedBookmarks.edit().remove(book.id).apply();
            progress.edit().remove(book.id + ".speed").remove(book.id + ".track")
                .remove(book.id + ".position").remove(book.id + ".last").apply();
            ResumeWidget.refresh(context);
            return;
        }
    }

    private Book readMetadata(Book book) {
        MediaMetadataRetriever tags = new MediaMetadataRetriever();
        try {
            tags.setDataSource(context, book.tracks.get(0));
            String title = clean(tags.extractMetadata(book.tracks.size() == 1
                ? MediaMetadataRetriever.METADATA_KEY_TITLE : MediaMetadataRetriever.METADATA_KEY_ALBUM));
            String author = clean(tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST));
            if (author.isEmpty()) author = clean(tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR));
            if (author.isEmpty()) author = clean(tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
            writeCover(book.id, tags.getEmbeddedPicture());
            return new Book(book.id, title.isEmpty() ? book.title : title, author, book.tracks);
        } catch (RuntimeException inaccessible) {
            return book;
        } finally {
            try { tags.release(); } catch (Exception ignored) {}
        }
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.substring(0, Math.min(value.length(), 256)).trim();
    }

    private static File coverFile(Context context, String id) {
        String name = UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)).toString();
        return new File(new File(context.getFilesDir(), "covers"), name + ".jpg");
    }

    static Bitmap cover(Context context, String id) {
        File file = coverFile(context, id);
        return file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    private void writeCover(String id, byte[] bytes) {
        if (bytes == null || bytes.length > 8 * 1024 * 1024) return;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 192) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (bitmap == null) return;
        File file = coverFile(context, id);
        if (file.getParentFile().isDirectory() || file.getParentFile().mkdirs()) {
            try (FileOutputStream stream = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream);
            } catch (java.io.IOException ignored) {
                file.delete();
            }
        }
        bitmap.recycle();
    }

    float speed(String id) { return progress.getFloat(id + ".speed", 1f); }

    void setSpeed(String id, float speed) {
        progress.edit().putFloat(id + ".speed", speed).apply();
    }

    List<Bookmark> bookmarks(String id) {
        List<Bookmark> marks = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(savedBookmarks.getString(id, "[]"));
            for (int i = 0; i < rows.length(); i++) {
                JSONArray mark = rows.optJSONArray(i);
                if (mark != null && mark.optInt(0, -1) >= 0 && mark.optInt(1, -1) >= 0) {
                    marks.add(new Bookmark(mark.getInt(0), mark.getInt(1), mark.optString(2, "")));
                }
            }
        } catch (JSONException ignored) {
            // Keep unreadable preferences untouched until the user acts.
        }
        marks.sort(Comparator.comparingInt((Bookmark mark) -> mark.track).thenComparingInt(mark -> mark.position));
        return marks;
    }

    void addBookmark(String id, Bookmark bookmark) {
        mergeBookmarks(id, java.util.Collections.singletonList(bookmark));
    }

    void mergeBookmarks(String id, List<Bookmark> incoming) {
        List<Bookmark> marks = bookmarks(id);
        boolean changed = false;
        for (Bookmark candidate : incoming) {
            if (marks.stream().noneMatch(candidate::matches)) {
                marks.add(candidate);
                changed = true;
            }
        }
        if (changed) saveBookmarks(id, marks);
    }

    void removeBookmark(String id, Bookmark bookmark) {
        List<Bookmark> marks = bookmarks(id);
        marks.removeIf(bookmark::matches);
        saveBookmarks(id, marks);
    }

    private void saveBookmarks(String id, List<Bookmark> marks) {
        JSONArray rows = new JSONArray();
        for (Bookmark mark : marks) rows.put(new JSONArray().put(mark.track).put(mark.position).put(mark.note));
        savedBookmarks.edit().putString(id, rows.toString()).apply();
    }

    int track(String id) { return progress.getInt(id + ".track", 0); }
    int position(String id) { return progress.getInt(id + ".position", 0); }
    long lastPlayed(String id) { return progress.getLong(id + ".last", 0); }
    void save(String id, int track, int position) {
        progress.edit().putInt(id + ".track", track).putInt(id + ".position", position).apply();
    }

    void markPlayed(String id) {
        boolean firstListen = lastPlayed(id) <= 0;
        progress.edit().putLong(id + ".last", System.currentTimeMillis()).apply();
        // Generic widget changes only when a book first becomes resumable.
        if (firstListen) ResumeWidget.refresh(context);
    }
}
