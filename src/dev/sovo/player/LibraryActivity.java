package dev.sovo.player;

import android.app.Activity;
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
    private PlaybackService.State lastLayout;
    private Button playControl;
    private Switch clarityControl;
    private TextView clarityStatus;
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
        LinearLayout root = column();
        root.setBackgroundColor(PAPER);
        ScrollView scroll = new ScrollView(this);
        scroll.setId(android.R.id.list);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(8), dp(24), dp(24));
        page.setBackgroundColor(PAPER);
        if (Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets system = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(system.left, system.top, system.right, system.bottom);
            return insets;
        });
        scroll.addView(page);
        Button home = button("sovo.", false);
        home.setTextSize(26);
        home.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        home.setContentDescription(getString(R.string.library));
        home.setOnClickListener(view -> scroll.smoothScrollTo(0, 0));
        root.addView(home, new LinearLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        Button add = button(getString(R.string.import_folder), true);
        add.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents", "primary:Documents"))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), IMPORT));
        page.addView(add);

        playerCard = column();
        page.addView(playerCard);
        lastLayout = null;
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
        setContentView(root);
    }

    private void renderPlayer() {
        PlaybackService.State now = PlaybackService.snapshot();
        if (lastLayout != null && Objects.equals(lastLayout.id, now.id)
                && lastLayout.chapter == now.chapter && lastLayout.duration == now.duration) {
            if (playControl != null && now.playing != lastLayout.playing)
                playControl.setText(now.playing ? R.string.pause : R.string.play);
            if (clarityControl != null && clarityControl.isChecked() != now.clarityEnabled)
                clarityControl.setChecked(now.clarityEnabled);
            if (clarityStatus != null && lastLayout.clarityUnavailable != now.clarityUnavailable)
                clarityStatus.setVisibility(now.clarityUnavailable ? View.VISIBLE : View.GONE);
            lastLayout = now;
            if (playbackSeek != null && !seeking) {
                int position = PlaybackService.playbackPosition();
                int step = now.playing ? 5000 : 1;
                if (position / step != playbackSeek.getProgress() / step) playbackSeek.setProgress(position);
            }
            return;
        }
        playbackSeek = null;
        seeking = false;
        lastLayout = now;
        playControl = null;
        clarityControl = null;
        clarityStatus = null;
        playerCard.removeAllViews();
        if (now.id == null) return;
        playerCard.addView(label(getString(R.string.player), 22, true));
        TextView title = label(now.title, 18, false);
        title.setMinHeight(dp(48));
        enableTitleSwipe(title);
        playerCard.addView(title);
        playerCard.addView(label(getString(R.string.chapter, now.chapter, now.count), 15, false));
        LinearLayout controls = new LinearLayout(this);
        addControl(controls, R.string.back, PlaybackService.SKIP, SkipTarget.BACK);
        playControl = addControl(controls, now.playing ? R.string.pause : R.string.play, PlaybackService.TOGGLE, 0);
        addControl(controls, R.string.forward, PlaybackService.SKIP, SkipTarget.FORWARD);
        playerCard.addView(controls);
        if (now.duration > 0) {
            SeekBar seek = new SeekBar(this);
            playbackSeek = seek;
            seek.setMax(now.duration);
            seek.setProgress(PlaybackService.playbackPosition());
            seek.setContentDescription(getString(R.string.position));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                    if (user && !seeking) seekTo(value);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) { seeking = true; }
                @Override public void onStopTrackingTouch(SeekBar bar) {
                    seeking = false;
                    seekTo(bar.getProgress());
                }
            });
            playerCard.addView(seek, new LinearLayout.LayoutParams(-1, dp(48)));
            clarityControl = new Switch(this);
            clarityControl.setText(R.string.speech_clarity);
            clarityControl.setMinHeight(dp(48));
            clarityControl.setChecked(now.clarityEnabled);
            clarityControl.setOnClickListener(view -> startService(new Intent(this, PlaybackService.class)
                .setAction(PlaybackService.SPEECH_CLARITY).putExtra("id", now.id)
                .putExtra("enabled", ((Switch) view).isChecked())));
            playerCard.addView(clarityControl);
            clarityStatus = label(getString(R.string.clarity_unavailable), 15, false);
            clarityStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            clarityStatus.setVisibility(now.clarityUnavailable ? View.VISIBLE : View.GONE);
            playerCard.addView(clarityStatus);
        }
    }

    private void seekTo(int position) {
        startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.SEEK)
            .putExtra("position", position));
    }

    private void enableTitleSwipe(TextView title) {
        title.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private boolean tracking;

            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = event.getX();
                        startY = event.getY();
                        tracking = true;
                        return true;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL:
                        tracking = false;
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (tracking) {
                            float dx = event.getX() - startX;
                            float dy = event.getY() - startY;
                            if (Math.abs(dx) >= dp(56) && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                                boolean forward = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? dx > 0 : dx < 0;
                                startService(new Intent(LibraryActivity.this, PlaybackService.class)
                                    .setAction(PlaybackService.SKIP).putExtra("offset", forward ? SkipTarget.FORWARD : SkipTarget.BACK));
                            }
                        }
                        tracking = false;
                        return true;
                    default:
                        return true;
                }
            }
        });
    }

    private Button addControl(LinearLayout row, int label, String action, int offset) {
        Button control = button(getString(label), action.equals(PlaybackService.TOGGLE));
        control.setOnClickListener(v -> startService(new Intent(this, PlaybackService.class)
            .setAction(action).putExtra("offset", offset)));
        row.addView(control, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return control;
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
    private static final class Entry {
        final String id, name, mimeType;
        final ChapterOrder order;

        Entry(String id, String name, String mimeType) {
            this.id = id;
            this.name = name;
            this.mimeType = mimeType;
            this.order = new ChapterOrder(name);
        }
    }

    private void scan(Uri tree, String id, List<Uri> tracks, int depth, int[] count) {
        if (depth > 12) throw new IllegalArgumentException();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        List<Entry> entries = new ArrayList<>();
        try (Cursor cursor = getContentResolver().query(children, new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (cursor == null) throw new IllegalArgumentException();
            while (cursor.moveToNext()) {
                if (++count[0] > 5000) throw new IllegalArgumentException();
                String name = cursor.getString(1);
                if (name != null && !name.startsWith(".")) entries.add(new Entry(cursor.getString(0), name, cursor.getString(2)));
            }
        }
        entries.sort((a, b) -> a.order.compareTo(b.order));
        for (Entry entry : entries) {
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(entry.mimeType)) scan(tree, entry.id, tracks, depth + 1, count);
            else if (AUDIO.matcher(entry.name).matches()) tracks.add(DocumentsContract.buildDocumentUriUsingTree(tree, entry.id));
        }
    }
}
