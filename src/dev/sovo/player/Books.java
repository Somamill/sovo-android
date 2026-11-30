package dev.sovo.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

final class Books {
    static final class Book {
        final String id, title;
        final List<Uri> tracks;
        Book(String id, String title, List<Uri> tracks) {
            this.id = id;
            this.title = title;
            this.tracks = tracks;
        }
    }

    static final class Bookmark {
        final int track, position;
        Bookmark(int track, int position) {
            this.track = track;
            this.position = position;
        }
    }

    private final SharedPreferences library;
    private final SharedPreferences progress;
    private final SharedPreferences savedBookmarks;

    Books(Context context) {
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
                if (!tracks.isEmpty()) result.add(new Book(row.getString("id"), row.getString("title"), tracks));
            }
        } catch (JSONException ignored) {
            // Preserve the stored file if it cannot be read.
        }
        result.sort((a, b) -> Long.compare(lastPlayed(b.id), lastPlayed(a.id)));
        return result;
    }

    Book get(String id) {
        for (Book book : all()) if (book.id.equals(id)) return book;
        return null;
    }

    void add(Book book) throws JSONException {
        JSONArray rows = new JSONArray(library.getString("books", "[]"));
        for (int i = 0; i < rows.length(); i++) {
            if (book.id.equals(rows.getJSONObject(i).getString("id"))) return;
        }
        JSONArray tracks = new JSONArray();
        for (Uri uri : book.tracks) tracks.put(uri.toString());
        rows.put(new JSONObject().put("id", book.id).put("title", book.title).put("tracks", tracks));
        library.edit().putString("books", rows.toString()).apply();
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
                    marks.add(new Bookmark(mark.getInt(0), mark.getInt(1)));
                }
            }
        } catch (JSONException ignored) {
            // Keep unreadable preferences untouched until the user acts.
        }
        marks.sort(Comparator.comparingInt((Bookmark mark) -> mark.track).thenComparingInt(mark -> mark.position));
        return marks;
    }

    void addBookmark(String id, Bookmark bookmark) {
        List<Bookmark> marks = bookmarks(id);
        for (Bookmark mark : marks) {
            if (mark.track == bookmark.track && mark.position == bookmark.position) return;
        }
        marks.add(bookmark);
        saveBookmarks(id, marks);
    }

    void removeBookmark(String id, Bookmark bookmark) {
        List<Bookmark> marks = bookmarks(id);
        marks.removeIf(mark -> mark.track == bookmark.track && mark.position == bookmark.position);
        saveBookmarks(id, marks);
    }

    private void saveBookmarks(String id, List<Bookmark> marks) {
        JSONArray rows = new JSONArray();
        for (Bookmark mark : marks) rows.put(new JSONArray().put(mark.track).put(mark.position));
        savedBookmarks.edit().putString(id, rows.toString()).apply();
    }

    int track(String id) { return progress.getInt(id + ".track", 0); }
    int position(String id) { return progress.getInt(id + ".position", 0); }
    long lastPlayed(String id) { return progress.getLong(id + ".last", 0); }
    void save(String id, int track, int position) {
        progress.edit().putInt(id + ".track", track).putInt(id + ".position", position)
            .putLong(id + ".last", System.currentTimeMillis()).apply();
    }
}
