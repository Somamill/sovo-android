package dev.sovo.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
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
    private static final int IMPORT = 1, IMPORT_FILES = 2, EXPORT_PROGRESS = 3, IMPORT_PROGRESS = 4;
    private String progressBookId;
    private static final String[] CLOUD_NAMES = {"Google Drive", "OneDrive", "Dropbox", "Box", "MEGA", "iCloud Drive"};
    private static final int ICLOUD_DRIVE = CLOUD_NAMES.length - 1;
    private static final String[] CLOUD_URLS = {"https://drive.google.com/", "https://onedrive.live.com/",
        "https://www.dropbox.com/home", "https://app.box.com/", "https://mega.nz/fm", "https://www.icloud.com/iclouddrive/"};
    private TextView importStatus;
    private boolean copying;
    private boolean commerceResumed, commerceHasBooks, commerceSearchActive;
    private int importingFolders, commerceLibraryWork;
    private CommercePilotPanel commercePilot;
    private static final int INK = 0xff17241b, PAPER = 0xfffaf8f4, ACCENT = 0xff304e38;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Books books;
    private LinearLayout playerCard, libraryCard;
    private boolean playerOpen;
    private float dragStart;
    private String lastRender = "";
    private SeekBar playbackSeek;
    private TextView playbackChapter;
    private TextView libraryHeading;
    private Button miniPlayer, playControl;
    private boolean seeking;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            renderPlayer();
            clock.postDelayed(this, 750);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) progressBookId = state.getString("progressBookId");
        books = new Books(this);
        if (CommerceBuild.MOCK && CommercePilot.MOCK_PACKAGE.equals(getPackageName()))
            commercePilot = new CommercePilotPanel(this);
        draw();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("progressBookId", progressBookId);
    }

    @Override public void onStart() {
        super.onStart();
        clock.post(refresh);
    }

    @Override protected void onResume() {
        super.onResume();
        commerceResumed = true;
        refreshCommerce();
    }

    @Override protected void onPause() {
        commerceResumed = false;
        refreshCommerce();
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        refreshCommerce();
    }

    private void refreshCommerce() {
        if (commercePilot == null) return;
        PlaybackService.State state = PlaybackService.snapshot();
        commercePilot.observedPlayback(state.playing);
        commercePilot.updatePlacement(commerceResumed,
            !playerOpen && !copying && importingFolders == 0 && commerceLibraryWork == 0
                && !commerceSearchActive && !state.playing, commerceHasBooks);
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
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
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
        home.setOnClickListener(view -> { setPlayerOpen(false, false); scroll.smoothScrollTo(0, 0); });
        root.addView(home, new LinearLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        libraryCard = column();
        page.addView(libraryCard);
        Button add = button(getString(R.string.import_folder), true);
        add.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents", "primary:Documents"))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), IMPORT));
        libraryCard.addView(add);
        Button cloud = button(getString(R.string.import_cloud), false);
        cloud.setOnClickListener(v -> showCloudSources());
        libraryCard.addView(cloud);
        importStatus = label(getString(R.string.import_copying), 14, false);
        importStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        importStatus.setVisibility(copying ? View.VISIBLE : View.GONE);
        libraryCard.addView(importStatus);
        CheckBox compact = new CheckBox(this);
        compact.setTextColor(INK);
        compact.setText(R.string.compact_library);
        compact.setChecked(getPreferences(MODE_PRIVATE).getBoolean("compact", false));
        compact.setOnCheckedChangeListener((view, checked) -> {
            getPreferences(MODE_PRIVATE).edit().putBoolean("compact", checked).apply();
            draw();
        });
        libraryCard.addView(compact);
        if (commercePilot != null) libraryCard.addView(commercePilot.newView());
        miniPlayer = button("", false);
        miniPlayer.setOnClickListener(v -> setPlayerOpen(true, true));
        miniPlayer.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                dragStart = event.getRawY();
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                v.getParent().requestDisallowInterceptTouchEvent(false);
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP && dragStart - event.getRawY() > dp(40)) {
                v.cancelPendingInputEvents();
                setPlayerOpen(true, true);
                return true;
            }
            return false;
        });
        libraryCard.addView(miniPlayer);

        playerCard = column();
        page.addView(playerCard);
        lastRender = "";
        TextView library = label(getString(R.string.library), 22, true);
        if (Build.VERSION.SDK_INT >= 28) library.setAccessibilityHeading(true);
        EditText search = new EditText(this);
        search.setSingleLine();
        search.setHint(R.string.search_books);
        search.setTextColor(INK);
        commerceSearchActive = false;
        search.setOnFocusChangeListener((view, focused) -> {
            commerceSearchActive = focused || search.length() > 0;
            refreshCommerce();
        });
        libraryCard.addView(search);
        libraryHeading = library;
        libraryCard.addView(library);
        List<Books.Book> rows = books.all();
        commerceHasBooks = !rows.isEmpty();
        if (rows.isEmpty()) libraryCard.addView(label(getString(R.string.empty), 17, false));
        for (Books.Book book : rows) {
            Button row = button(book.author.isEmpty() ? book.title : book.title + "\n" + book.author, false);
            android.graphics.Bitmap cover = Books.cover(this, book.id);
            if (cover != null) {
                android.graphics.drawable.BitmapDrawable thumbnail =
                    new android.graphics.drawable.BitmapDrawable(getResources(), cover);
                thumbnail.setBounds(0, 0, dp(38), dp(48));
                row.setCompoundDrawablesRelative(thumbnail, null, null, null);
                row.setCompoundDrawablePadding(dp(8));
            }
            row.setMinHeight(dp(compact.isChecked() ? 48 : 72));
            row.setMinimumHeight(dp(compact.isChecked() ? 48 : 72));
            if (compact.isChecked()) {
                row.setPadding(dp(12), 0, dp(12), 0);
                row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            }
            row.setOnClickListener(v -> {
                startForegroundService(new Intent(this, PlaybackService.class)
                    .setAction(PlaybackService.OPEN).putExtra("id", book.id));
                setPlayerOpen(true, true);
            });
            row.setOnLongClickListener(view -> {
                showBookActions(book);
                return true;
            });
            row.setTag(book.id);
            libraryCard.addView(row);
        }
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void afterTextChanged(android.text.Editable value) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                String query = fold(value.toString()).trim();
                commerceSearchActive = search.hasFocus() || value.length() > 0;
                refreshCommerce();
                for (int i = 0; i < libraryCard.getChildCount(); i++) {
                    View child = libraryCard.getChildAt(i);
                    if (child.getTag() instanceof String && child instanceof Button) {
                        child.setVisibility(fold(((Button) child).getText().toString()).contains(query)
                            ? View.VISIBLE : View.GONE);
                    }
                }
            }
        });
        page.setFocusableInTouchMode(true);
        setContentView(root);
        page.requestFocus();
        setPlayerOpen(playerOpen, false);
        renderPlayer();
    }

    private static String fold(String value) {
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private void setPlayerOpen(boolean open, boolean animate) {
        playerOpen = open;
        LinearLayout entering = open ? playerCard : libraryCard;
        LinearLayout leaving = open ? libraryCard : playerCard;
        leaving.animate().cancel();
        leaving.setVisibility(View.GONE);
        leaving.setTranslationY(0);
        entering.animate().cancel();
        entering.setVisibility(View.VISIBLE);
        if (animate && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            entering.setTranslationY(dp(open ? 32 : -16));
            entering.setAlpha(0.8f);
            entering.animate().translationY(0).alpha(1).setDuration(190).start();
        } else {
            entering.setTranslationY(0);
            entering.setAlpha(1);
        }
        if (!open) drawLibraryOrder();
        refreshCommerce();
    }

    private void drawLibraryOrder() {
        int offset = libraryCard.indexOfChild(libraryHeading) + 1;
        Map<String, View> rows = new HashMap<>();
        for (int i = offset; i < libraryCard.getChildCount(); i++) {
            View row = libraryCard.getChildAt(i);
            if (row.getTag() instanceof String) rows.put((String) row.getTag(), row);
        }
        int index = offset;
        for (Books.Book book : books.all()) {
            View row = rows.get(book.id);
            if (row == null) continue;
            if (libraryCard.indexOfChild(row) != index) {
                libraryCard.removeView(row);
                libraryCard.addView(row, index);
            }
            index++;
        }
    }

    @Override public void onBackPressed() {
        if (playerOpen) setPlayerOpen(false, true);
        else super.onBackPressed();
    }

    private void renderPlayer() {
        PlaybackService.State now = PlaybackService.snapshot();
        refreshCommerce();
        miniPlayer.setVisibility(now.id == null ? View.GONE : View.VISIBLE);
        if (now.title != null && !now.title.contentEquals(miniPlayer.getText())) miniPlayer.setText(now.title);
        String key = now.id + ":" + now.chapter + ":" + now.duration + ":" + now.speed
            + ":" + now.chapters.size() + ":" + now.sleepActive;
        int position = PlaybackService.playbackPosition();
        if (key.equals(lastRender)) {
            if (playControl != null) {
                String action = getString(now.playing ? R.string.pause : R.string.play);
                if (!action.contentEquals(playControl.getText())) playControl.setText(action);
            }
            if (playbackSeek != null && !seeking) {
                int shown = playbackSeek.getProgress();
                if (now.playing ? position / 5000 != shown / 5000 : position != shown) {
                    playbackSeek.setProgress(position);
                }
            }
            if (playbackChapter != null) {
                String title = chapterLabel(now, position);
                if (!title.contentEquals(playbackChapter.getText())) playbackChapter.setText(title);
            }
            return;
        }
        playControl = null;
        playbackSeek = null;
        playbackChapter = null;
        seeking = false;
        lastRender = key;
        if (!playerOpen && now.playing) drawLibraryOrder();
        playerCard.removeAllViews();
        Button handle = button("⌄", false);
        handle.setContentDescription(getString(R.string.close_player));
        handle.setOnClickListener(v -> setPlayerOpen(false, true));
        handle.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragStart = event.getRawY();
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (android.animation.ValueAnimator.areAnimatorsEnabled())
                        playerCard.setTranslationY(Math.max(0, event.getRawY() - dragStart));
                    break;
                case MotionEvent.ACTION_UP:
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    float distance = event.getRawY() - dragStart;
                    if (distance > dp(55)) setPlayerOpen(false, true);
                    else if (Math.abs(distance) <= ViewConfiguration.get(this).getScaledTouchSlop()) v.performClick();
                    else playerCard.setTranslationY(0);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    playerCard.setTranslationY(0);
                    break;
                default: break;
            }
            return true;
        });
        playerCard.addView(handle);
        if (now.id == null) return;
        playerCard.addView(label(getString(R.string.player), 22, true));
        TextView title = label(now.title, 18, false);
        title.setMinHeight(dp(48));
        enableTitleSwipe(title);
        playerCard.addView(title);
        playbackChapter = label(chapterLabel(now, position), 15, false);
        playerCard.addView(playbackChapter);
        LinearLayout controls = new LinearLayout(this);
        addControl(controls, R.string.back, PlaybackService.SKIP, SkipTarget.BACK);
        playControl = addControl(controls, now.playing ? R.string.pause : R.string.play, PlaybackService.TOGGLE, 0);
        addControl(controls, R.string.forward, PlaybackService.SKIP, SkipTarget.FORWARD);
        playerCard.addView(controls);
        if (now.duration > 0) {
            SeekBar seek = new SeekBar(this);
            playbackSeek = seek;
            seek.setMinHeight(dp(48));
            seek.setMax(now.duration);
            seek.setProgress(PlaybackService.playbackPosition());
            seek.setContentDescription(getString(R.string.position));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean user) { if (user && !seeking) seekTo(value); }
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
            LinearLayout tools = new LinearLayout(this);
            if (!now.chapters.isEmpty()) {
                Button chapters = button(getString(R.string.chapters), false);
                chapters.setOnClickListener(v -> showChapters(now));
                tools.addView(chapters, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            Button sleep = button(getString(now.sleepActive ? R.string.sleep_active : R.string.sleep_timer), false);
            sleep.setOnClickListener(v -> showSleep(now));
            tools.addView(sleep, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            playerCard.addView(tools);
        }
    }

    private String chapterLabel(PlaybackService.State now, int position) {
        int chapter = PlaybackService.embeddedChapter(now.chapters, position);
        if (chapter < 0) return getString(R.string.chapter, now.chapter, now.count);
        String title = now.chapters.get(chapter).title;
        return title.isEmpty() ? getString(R.string.chapter, chapter + 1, now.chapters.size()) : title;
    }

    private void showChapters(PlaybackService.State now) {
        CharSequence[] labels = new CharSequence[now.chapters.size()];
        for (int i = 0; i < labels.length; i++) {
            String title = now.chapters.get(i).title;
            labels[i] = title.isEmpty() ? getString(R.string.chapter, i + 1, labels.length) : title;
        }
        int selected = PlaybackService.embeddedChapter(now.chapters, PlaybackService.playbackPosition());
        new AlertDialog.Builder(this).setTitle(R.string.chapters)
            .setSingleChoiceItems(labels, selected, (dialog, index) -> {
                startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.OPEN_BOOKMARK)
                    .putExtra("id", now.id).putExtra("track", now.chapter - 1)
                    .putExtra("position", now.chapters.get(index).start));
                dialog.dismiss();
            }).show();
    }

    private void showSleep(PlaybackService.State now) {
        int[] times = {15, 30, 45, 60, PlaybackService.CHAPTER_END, 0};
        CharSequence[] choices = new CharSequence[times.length];
        for (int i = 0; i < times.length - 2; i++) choices[i] = getString(R.string.sleep_minutes, times[i]);
        choices[times.length - 2] = getString(R.string.sleep_chapter_end);
        choices[times.length - 1] = getString(R.string.sleep_off);
        CheckBox fade = new CheckBox(this);
        fade.setText(R.string.sleep_fade);
        fade.setChecked(getPreferences(MODE_PRIVATE).getBoolean("sleepFade", true));
        LinearLayout layout = column();
        layout.setPadding(dp(20), 0, dp(20), 0);
        layout.addView(fade);
        RadioGroup options = new RadioGroup(this);
        for (int i = 0; i < choices.length; i++) {
            RadioButton option = new RadioButton(this);
            option.setId(i + 1);
            option.setText(choices[i]);
            option.setMinHeight(dp(44));
            options.addView(option);
        }
        options.check(1);
        layout.addView(options);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        new AlertDialog.Builder(this).setTitle(R.string.sleep_timer).setView(scroll)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                getPreferences(MODE_PRIVATE).edit().putBoolean("sleepFade", fade.isChecked()).apply();
                startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.SLEEP)
                    .putExtra("id", now.id).putExtra("minutes", times[options.getCheckedRadioButtonId() - 1])
                    .putExtra("fade", fade.isChecked()));
            }).show();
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
        String location = getString(R.string.bookmark_location, mark.track + 1, time);
        return mark.note.isEmpty() ? location : location + "\n" + mark.note;
    }

    private void bookmarkActions(String id, Books.Bookmark mark) {
        new AlertDialog.Builder(this).setTitle(bookmarkLabel(mark))
            .setPositiveButton(R.string.go_to_bookmark, (dialog, which) ->
                startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.OPEN_BOOKMARK)
                    .putExtra("id", id).putExtra("track", mark.track).putExtra("position", mark.position)))
            .setNeutralButton(R.string.remove_bookmark, (dialog, which) -> books.removeBookmark(id, mark))
            .setNegativeButton(android.R.string.cancel, null).show();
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

    private void showCloudSources() {
        new AlertDialog.Builder(this).setTitle(R.string.import_cloud)
            .setItems(CLOUD_NAMES, (dialog, index) -> showCloudSource(index))
            .setNeutralButton(R.string.choose_audio, (dialog, which) -> chooseAudio())
            .show();
    }

    private void showCloudSource(int index) {
        new AlertDialog.Builder(this).setTitle(CLOUD_NAMES[index])
            .setMessage(index == ICLOUD_DRIVE ? getString(R.string.icloud_import_instructions)
                : getString(R.string.cloud_instructions, CLOUD_NAMES[index]))
            .setPositiveButton(R.string.choose_audio, (dialog, which) -> chooseAudio())
            .setNeutralButton(R.string.open_provider, (dialog, which) ->
                launchImportIntent(new Intent(Intent.ACTION_VIEW, Uri.parse(CLOUD_URLS[index])), 0))
            .show();
    }

    private void chooseAudio() {
        if (copying) return;
        launchImportIntent(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), IMPORT_FILES);
    }

    private void launchImportIntent(Intent intent, int request) {
        try {
            if (request == 0) startActivity(intent);
            else startActivityForResult(intent, request);
        } catch (ActivityNotFoundException unavailable) {
            message(R.string.import_error);
        }
    }

    private void showBookActions(Books.Book book) {
        String[] actions = {getString(R.string.export_progress), getString(R.string.import_progress),
            getString(R.string.remove_library)};
        new AlertDialog.Builder(this).setTitle(book.title).setItems(actions, (dialog, choice) -> {
            if (choice == 2) confirmRemoval(book);
            else chooseProgressDocument(book, choice == 0);
        }).show();
    }

    private void confirmRemoval(Books.Book book) {
        new AlertDialog.Builder(this).setTitle(book.title).setMessage(R.string.remove_library_body)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.remove_library, (dialog, which) -> {
                PlaybackService.stopIfPlaying(book.id);
                beginCommerceLibraryWork();
                io.execute(() -> {
                    try {
                        books.remove(book);
                        OfflineImport.discardCopies(this, book);
                        runOnUiThread(() -> { if (!isDestroyed()) draw(); });
                    } catch (Exception failure) {
                        runOnUiThread(() -> message(R.string.remove_library_failed));
                    } finally {
                        runOnUiThread(this::endCommerceLibraryWork);
                    }
                });
            }).show();
    }

    private void beginCommerceLibraryWork() {
        if (commercePilot != null) {
            commerceLibraryWork++;
            refreshCommerce();
        }
    }

    private void endCommerceLibraryWork() {
        if (commercePilot != null && !isDestroyed()) {
            commerceLibraryWork = Math.max(0, commerceLibraryWork - 1);
            refreshCommerce();
        }
    }

    private void chooseProgressDocument(Books.Book book, boolean export) {
        Intent picker = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
            .setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
        if (export) picker.putExtra(Intent.EXTRA_TITLE, "sovo-progress.json");
        progressBookId = book.id;
        try {
            startActivityForResult(picker, export ? EXPORT_PROGRESS : IMPORT_PROGRESS);
        } catch (ActivityNotFoundException failure) {
            progressBookId = null;
            message(R.string.progress_transfer_failed);
        }
    }

    private void transferProgress(int request, Uri uri, Books.Book book) {
        PlaybackService.State active = PlaybackService.snapshot();
        boolean current = book.id.equals(active.id);
        int track = current ? active.chapter - 1 : books.track(book.id);
        int position = current ? PlaybackService.playbackPosition() : books.position(book.id);
        List<Books.Bookmark> bookmarks = books.bookmarks(book.id);
        beginCommerceLibraryWork();
        io.execute(() -> {
            try {
                PortableProgress incoming = null;
                if (request == IMPORT_PROGRESS) {
                    try (InputStream input = getContentResolver().openInputStream(uri)) {
                        if (input == null) throw new IOException("File unavailable");
                        incoming = PortableProgress.read(input);
                    }
                }
                PortableProgress.Timeline timeline = progressTimeline(book);
                if (request == EXPORT_PROGRESS) {
                    List<PortableProgress.Mark> marks = new ArrayList<>();
                    for (Books.Bookmark mark : bookmarks) {
                        marks.add(new PortableProgress.Mark(timeline.offset(mark.track, mark.position), mark.note));
                    }
                    PortableProgress payload = new PortableProgress(book.title, timeline.duration(),
                        timeline.offset(track, position), marks);
                    byte[] bytes = payload.encode();
                    try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                        if (output == null) throw new IOException("File unavailable");
                        output.write(bytes);
                    }
                } else {
                    PortableProgress payload = incoming;
                    runOnUiThread(() -> reviewProgress(book, timeline, payload));
                }
            } catch (Exception failure) {
                runOnUiThread(() -> { if (!isDestroyed()) message(R.string.progress_transfer_failed); });
            } finally {
                runOnUiThread(this::endCommerceLibraryWork);
            }
        });
    }

    private PortableProgress.Timeline progressTimeline(Books.Book book) throws IOException {
        long[] durations = new long[book.tracks.size()];
        for (int i = 0; i < durations.length; i++) {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, book.tracks.get(i));
                durations[i] = Long.parseLong(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            } finally {
                retriever.release();
            }
        }
        return new PortableProgress.Timeline(durations);
    }

    private void reviewProgress(Books.Book book, PortableProgress.Timeline timeline, PortableProgress payload) {
        if (isDestroyed() || isFinishing()) return;
        if (!payload.matches(book.title, timeline.duration())) {
            message(R.string.progress_wrong_edition);
            return;
        }
        new AlertDialog.Builder(this).setTitle(R.string.replace_progress)
            .setMessage(R.string.replace_progress_body)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.import_progress, (dialog, which) -> {
                boolean stillExists = books.all().stream().anyMatch(item ->
                    item.id.equals(book.id) && item.title.equals(book.title) && item.tracks.equals(book.tracks));
                if (!stillExists) {
                    message(R.string.progress_transfer_failed);
                    return;
                }
                PlaybackService.stopIfPlaying(book.id);
                List<Books.Bookmark> marks = new ArrayList<>();
                for (PortableProgress.Mark mark : payload.bookmarks) marks.add(timeline.locate(mark.position, mark.note));
                Books.Bookmark position = timeline.locate(payload.position, "");
                books.mergeBookmarks(book.id, marks);
                books.save(book.id, position.track, position.position);
                draw();
            }).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == IMPORT_PROGRESS || request == EXPORT_PROGRESS) {
            String id = progressBookId;
            progressBookId = null;
            if (result == RESULT_OK && data != null && data.getData() != null && id != null) {
                Books.Book book = books.all().stream().filter(item -> item.id.equals(id)).findFirst().orElse(null);
                if (book != null) transferProgress(request, data.getData(), book);
                else message(R.string.progress_transfer_failed);
            }
            return;
        }
        if (result != RESULT_OK || data == null) return;
        if (request == IMPORT_FILES) {
            importAudioFiles(data);
            return;
        }
        if (request != IMPORT || data.getData() == null) return;
        Uri tree = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException denied) {
            message(R.string.import_error);
            return;
        }
        importingFolders++;
        refreshCommerce();
        io.execute(() -> {
            try {
                String root = DocumentsContract.getTreeDocumentId(tree);
                List<Uri> files = new ArrayList<>();
                String title = filename(DocumentsContract.buildDocumentUriUsingTree(tree, root), root);
                scan(tree, root, files, 0, new int[]{0});
                if (files.isEmpty()) {
                    runOnUiThread(() -> finishFolderImport(R.string.no_audio)); return;
                }
                books.add(new Books.Book(tree.toString(), title, files));
                runOnUiThread(() -> finishFolderImport(0));
            } catch (Exception error) {
                runOnUiThread(() -> finishFolderImport(R.string.import_error));
            }
        });
    }

    private void finishFolderImport(int error) {
        if (isDestroyed()) return;
        importingFolders = Math.max(0, importingFolders - 1);
        if (error == 0) {
            if (commercePilot != null) commercePilot.imported();
            draw();
        } else {
            message(error);
            refreshCommerce();
        }
    }

    private void importAudioFiles(Intent data) {
        if (copying) return;
        Set<Uri> selected = new LinkedHashSet<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri uri = data.getClipData().getItemAt(i).getUri();
                if (uri != null) selected.add(uri);
            }
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        if (selected.isEmpty()) return;
        copying = true;
        importStatus.setVisibility(View.VISIBLE);
        refreshCommerce();
        io.execute(() -> {
            int result;
            try {
                result = copyAudioFiles(selected);
            } catch (Exception error) {
                result = R.string.import_error;
            }
            int feedback = result;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                copying = false;
                if (commercePilot != null && feedback == R.string.import_ready) commercePilot.imported();
                message(feedback);
                draw();
            });
        });
    }

    private int copyAudioFiles(Set<Uri> selected) throws Exception {
        if (selected.size() > 5000) return R.string.import_error;
        List<Uri> ordered = new ArrayList<>(selected);
        Map<Uri, String> names = new HashMap<>();
        for (Uri uri : ordered) {
            if (!"content".equals(uri.getScheme())) return R.string.import_error;
            String name = filename(uri, "");
            if (!AUDIO.matcher(name).matches()) return R.string.no_audio;
            names.put(uri, name);
        }
        Map<Uri, ChapterOrder> order = new HashMap<>();
        for (Uri uri : ordered) order.put(uri, new ChapterOrder(names.get(uri)));
        ordered.sort((a, b) -> {
            int byName = order.get(a).compareTo(order.get(b));
            return byName != 0 ? byName : a.compareTo(b);
        });
        return OfflineImport.copy(this, books, ordered, names);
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
