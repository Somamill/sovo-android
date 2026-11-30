package dev.sovo.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import java.text.NumberFormat;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.regex.Pattern;

public final class LibraryActivity extends Activity {
    private static final int IMPORT = 1;
    private static final int INK = 0xff17241b, PAPER = 0xfffaf8f4, ACCENT = 0xff304e38;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Books books;
    private LinearLayout playerCard;
    private String lastRender = "";
    private SeekBar playbackSeek;
    private boolean seeking;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            renderPlayer();
            clock.postDelayed(this, 750);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        books = new Books(this);
        draw();
    }

    @Override public void onStart() {
        super.onStart();
        clock.post(refresh);
    }

    @Override public void onStop() {
        clock.removeCallbacks(refresh);
        super.onStop();
    }

    @Override public void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView label(CharSequence text, int sp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(INK);
        view.setPadding(0, dp(6), 0, dp(6));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(CharSequence title, boolean primary) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(title);
        view.setTextColor(primary ? Color.WHITE : INK);
        view.setBackgroundTintList(ColorStateList.valueOf(primary ? ACCENT : 0xffe2e9e1));
        view.setMinHeight(dp(48));
        return view;
    }

    private LinearLayout column() {
        LinearLayout stack = new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);
        return stack;
    }

    private void draw() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        page.setBackgroundColor(PAPER);
        if (Build.VERSION.SDK_INT >= 30) scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets system = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(system.left, system.top, system.right, system.bottom);
            return insets;
        });
        scroll.addView(page);
        TextView title = label("sovo.", 34, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        page.addView(title);
        Button add = button(getString(R.string.import_folder), true);
        add.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents", "primary:Documents"))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), IMPORT));
        page.addView(add);

        playerCard = column();
        page.addView(playerCard);
        lastRender = "";
        renderPlayer();
        TextView library = label(getString(R.string.library), 22, true);
        if (Build.VERSION.SDK_INT >= 28) library.setAccessibilityHeading(true);
        page.addView(library);
        List<Books.Book> rows = books.all();
        if (rows.isEmpty()) page.addView(label(getString(R.string.empty), 17, false));
        for (Books.Book book : rows) {
            Button row = button(book.title, false);
            row.setOnClickListener(v -> startForegroundService(new Intent(this, PlaybackService.class)
                .setAction(PlaybackService.OPEN).putExtra("id", book.id)));
            page.addView(row);
        }
        setContentView(scroll);
    }

    private void renderPlayer() {
        PlaybackService.State now = PlaybackService.snapshot();
        String key = now.id + ":" + now.chapter + ":" + now.playing + ":" + now.duration + ":" + now.speed;
        if (key.equals(lastRender)) {
            if (playbackSeek != null && !seeking && now.playing) {
                int position = PlaybackService.playbackPosition();
                if (position / 5000 != playbackSeek.getProgress() / 5000) playbackSeek.setProgress(position);
            }
            return;
        }
        playbackSeek = null;
        seeking = false;
        lastRender = key;
        playerCard.removeAllViews();
        if (now.id == null) return;
        playerCard.addView(label(getString(R.string.player), 22, true));
        playerCard.addView(label(now.title, 18, false));
        playerCard.addView(label(getString(R.string.chapter, now.chapter, now.count), 15, false));
        LinearLayout controls = new LinearLayout(this);
        addControl(controls, R.string.back, PlaybackService.SKIP, -15000);
        addControl(controls, now.playing ? R.string.pause : R.string.play, PlaybackService.TOGGLE, 0);
        addControl(controls, R.string.forward, PlaybackService.SKIP, 30000);
        playerCard.addView(controls);
        if (now.duration > 0) {
            SeekBar seek = new SeekBar(this);
            playbackSeek = seek;
            seek.setMax(now.duration);
            seek.setProgress(PlaybackService.playbackPosition());
            seek.setContentDescription(getString(R.string.position));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {}
                @Override public void onStartTrackingTouch(SeekBar bar) { seeking = true; }
                @Override public void onStopTrackingTouch(SeekBar bar) {
                    seeking = false;
                    startService(new Intent(LibraryActivity.this, PlaybackService.class).setAction(PlaybackService.SEEK)
                        .putExtra("position", bar.getProgress()));
                }
            });
            playerCard.addView(seek);
            LinearLayout listening = new LinearLayout(this);
            Button speed = button(getString(R.string.playback_speed_value, formatSpeed(now.speed)), false);
            speed.setOnClickListener(v -> chooseSpeed(now));
            listening.addView(speed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button bookmarks = button(getString(R.string.bookmarks), false);
            bookmarks.setOnClickListener(v -> showBookmarks(now));
            listening.addView(bookmarks, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            playerCard.addView(listening);
        }
    }

    private String formatSpeed(float speed) {
        NumberFormat number = NumberFormat.getNumberInstance(getResources().getConfiguration().getLocales().get(0));
        number.setMaximumFractionDigits(2);
        return getString(R.string.speed_multiplier, number.format(speed));
    }

    private void chooseSpeed(PlaybackService.State now) {
        float[] speeds = {0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
        String[] labels = new String[speeds.length];
        int selected = -1;
        for (int i = 0; i < labels.length; i++) {
            labels[i] = formatSpeed(speeds[i]);
            if (speeds[i] == now.speed) selected = i;
        }
        new AlertDialog.Builder(this).setTitle(R.string.playback_speed)
            .setSingleChoiceItems(labels, selected, (dialog, index) -> {
                startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.SPEED)
                    .putExtra("id", now.id).putExtra("speed", speeds[index]));
                dialog.dismiss();
            }).show();
    }

    private void showBookmarks(PlaybackService.State now) {
        List<Books.Bookmark> marks = books.bookmarks(now.id);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(R.string.bookmarks)
            .setPositiveButton(R.string.add_bookmark, (window, which) -> {
                PlaybackService.State current = PlaybackService.snapshot();
                if (!now.id.equals(current.id) || current.duration <= 0) return;
                books.addBookmark(current.id, new Books.Bookmark(current.chapter - 1, PlaybackService.playbackPosition()));
                message(R.string.bookmark_saved);
            });
        if (marks.isEmpty()) dialog.setMessage(R.string.no_bookmarks);
        else {
            CharSequence[] rows = new CharSequence[marks.size()];
            for (int i = 0; i < rows.length; i++) rows[i] = bookmarkLabel(marks.get(i));
            dialog.setItems(rows, (window, index) -> bookmarkActions(now.id, marks.get(index)));
        }
        dialog.show();
    }

    private String bookmarkLabel(Books.Bookmark mark) {
        int seconds = mark.position / 1000;
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        String time = seconds >= 3600
            ? String.format(locale, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
            : String.format(locale, "%d:%02d", seconds / 60, seconds % 60);
        return getString(R.string.bookmark_location, mark.track + 1, time);
    }

    private void bookmarkActions(String id, Books.Bookmark mark) {
        new AlertDialog.Builder(this).setTitle(bookmarkLabel(mark))
            .setPositiveButton(R.string.go_to_bookmark, (dialog, which) ->
                startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.OPEN_BOOKMARK)
                    .putExtra("id", id).putExtra("track", mark.track).putExtra("position", mark.position)))
            .setNeutralButton(R.string.remove_bookmark, (dialog, which) -> books.removeBookmark(id, mark))
            .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void addControl(LinearLayout row, int label, String action, int offset) {
        Button control = button(getString(label), action.equals(PlaybackService.TOGGLE));
        control.setOnClickListener(v -> startService(new Intent(this, PlaybackService.class)
            .setAction(action).putExtra("offset", offset)));
        row.addView(control, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != IMPORT || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri tree = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException denied) {
            message(R.string.import_error);
            return;
        }
        io.execute(() -> {
            try {
                String root = DocumentsContract.getTreeDocumentId(tree);
                List<Uri> files = new ArrayList<>();
                String title = filename(DocumentsContract.buildDocumentUriUsingTree(tree, root), root);
                scan(tree, root, files, 0, new int[]{0});
                if (files.isEmpty()) { runOnUiThread(() -> message(R.string.no_audio)); return; }
                books.add(new Books.Book(tree.toString(), title, files));
                runOnUiThread(() -> { if (!isDestroyed()) draw(); });
            } catch (Exception error) {
                runOnUiThread(() -> message(R.string.import_error));
            }
        });
    }

    private void message(int resource) { if (!isDestroyed()) Toast.makeText(this, resource, Toast.LENGTH_LONG).show(); }

    private String filename(Uri uri, String fallback) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            return cursor != null && cursor.moveToFirst() && cursor.getString(0) != null ? cursor.getString(0) : fallback;
        }
    }

    private static final Pattern AUDIO = Pattern.compile(".*\\.(mp3|m4b|m4a|aac|ogg|opus|flac|wav)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOKENS = Pattern.compile("[0-9]+|[^0-9]+");

    private static int natural(String left, String right) {
        java.util.regex.Matcher a = TOKENS.matcher(left), b = TOKENS.matcher(right);
        while (a.find() && b.find()) {
            String x = a.group(), y = b.group();
            int order;
            if (Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0))) {
                x = x.replaceFirst("^0+(?!$)", "");
                y = y.replaceFirst("^0+(?!$)", "");
                order = Integer.compare(x.length(), y.length());
                if (order == 0) order = x.compareTo(y);
            } else order = x.compareToIgnoreCase(y);
            if (order != 0) return order;
        }
        return left.compareToIgnoreCase(right);
    }

    private void scan(Uri tree, String id, List<Uri> tracks, int depth, int[] count) {
        if (depth > 12) throw new IllegalArgumentException();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        List<String[]> entries = new ArrayList<>();
        try (Cursor cursor = getContentResolver().query(children, new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (cursor == null) throw new IllegalArgumentException();
            while (cursor.moveToNext()) {
                if (++count[0] > 5000) throw new IllegalArgumentException();
                String name = cursor.getString(1);
                if (name != null && !name.startsWith(".")) entries.add(new String[]{cursor.getString(0), name, cursor.getString(2)});
            }
        }
        entries.sort((a, b) -> natural(a[1], b[1]));
        for (String[] entry : entries) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry[2])) scan(tree, entry[0], tracks, depth + 1, count);
            else if (AUDIO.matcher(entry[1]).matches()) tracks.add(DocumentsContract.buildDocumentUriUsingTree(tree, entry[0]));
        }
    }
}
