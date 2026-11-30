package dev.sovo.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;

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

    private final SharedPreferences library;
    private final SharedPreferences progress;

    Books(Context context) {
        library = context.getSharedPreferences("library", Context.MODE_PRIVATE);
        progress = context.getSharedPreferences("progress", Context.MODE_PRIVATE);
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

    synchronized void add(Book book) throws JSONException, java.io.IOException {
        JSONArray rows = new JSONArray(library.getString("books", "[]"));
        for (int i = 0; i < rows.length(); i++) {
            if (book.id.equals(rows.getJSONObject(i).getString("id"))) return;
        }
        JSONArray tracks = new JSONArray();
        for (Uri uri : book.tracks) tracks.put(uri.toString());
        rows.put(new JSONObject().put("id", book.id).put("title", book.title).put("tracks", tracks));
        if (!library.edit().putString("books", rows.toString()).commit()) {
            throw new java.io.IOException("Could not save the library");
        }
    }

    int track(String id) { return progress.getInt(id + ".track", 0); }
    int position(String id) { return progress.getInt(id + ".position", 0); }
    long lastPlayed(String id) { return progress.getLong(id + ".last", 0); }
    void save(String id, int track, int position) {
        progress.edit().putInt(id + ".track", track).putInt(id + ".position", position).apply();
    }

    void markPlayed(String id) {
        progress.edit().putLong(id + ".last", System.currentTimeMillis()).apply();
    }
}
