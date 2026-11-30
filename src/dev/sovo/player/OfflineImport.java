package dev.sovo.player;

import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class OfflineImport {
    private OfflineImport() {}

    static synchronized int copy(Context context, Books books, List<Uri> sources, Map<Uri, String> names)
        throws Exception {
        List<String> identities = new ArrayList<>();
        for (Uri source : sources) identities.add(source.toString());
        Collections.sort(identities);
        String id = "offline:" + UUID.nameUUIDFromBytes(String.join("\n", identities).getBytes(StandardCharsets.UTF_8));
        if (books.get(id) != null) return R.string.import_exists;

        File root = new File(context.getFilesDir(), "offline-books");
        if (!root.isDirectory() && !root.mkdir()) throw new IOException("Cannot create offline storage");
        File folder = new File(root, UUID.randomUUID().toString());
        if (!folder.mkdir()) throw new IOException("Cannot create import folder");
        List<Uri> tracks = new ArrayList<>();
        try {
            byte[] buffer = new byte[64 * 1024];
            for (Uri source : sources) {
                String name = names.get(source);
                String extension = name.substring(name.lastIndexOf('.'));
                File file = new File(folder, tracks.size() + extension);
                try (InputStream input = context.getContentResolver().openInputStream(source);
                     FileOutputStream output = new FileOutputStream(file)) {
                    if (input == null) throw new IOException("Provider returned no data");
                    for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
                    if (file.length() == 0) throw new IOException("Audio file is empty");
                    output.getFD().sync();
                }
                tracks.add(Uri.fromFile(file));
            }
            String first = names.get(sources.get(0));
            String title = first.substring(0, first.lastIndexOf('.')).trim();
            books.add(new Books.Book(id, title.isEmpty() ? first : title, tracks));
            return R.string.import_ready;
        } catch (Exception error) {
            File[] partial = folder.listFiles();
            if (partial != null) for (File file : partial) file.delete();
            folder.delete();
            throw error;
        }
    }
}
