package dev.sovo.player;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.audiofx.AudioEffect;
import android.media.session.*;
import android.os.*;
import android.content.res.AssetFileDescriptor;
import java.io.FileInputStream;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class PlaybackService extends Service {
    public static final String OPEN = "open", TOGGLE = "toggle", SKIP = "skip", STOP = "stop", SEEK = "seek";
    private final java.util.concurrent.ExecutorService analysis = java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> pendingAnalysis;
    static final String RESUME_LATEST = "resume_latest";
    static final String SPEED = "speed", OPEN_BOOKMARK = "open_bookmark";
    static final String SLEEP = "sleep";
    static final int CHAPTER_END = -1;
    private static final int NOTICE = 1;
    private final ExecutorService chapterReader = Executors.newSingleThreadExecutor();
    private Future<?> chapterWork;
    private int chapterRevision;
    private List<Mp4Chapters.Chapter> chapters = Collections.emptyList();
    private long sleepDeadline;
    private int sleepChapterEnd;
    private boolean sleepFade;
    private final Runnable sleepCheck = this::checkSleep;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable checkpoint = new Runnable() {
        @Override public void run() {
            if (!playing()) return;
            save();
            clock.postDelayed(this, 5000);
        }
    };
    private Books books;
    private MediaPlayer player;
    private MediaSession session;
    private AudioEffect clarity;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private Books.Book book;
    private int track, position;
    private int pendingPosition = -1, seekingPosition = -1;
    private float speed = 1f, appliedSpeed = 1f;
    private boolean ready, wantsPlay, foreground, end;
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent event) { pause(); }
    };

    static final class State {
        String id, title;
        int chapter, count, position, duration;
        boolean playing;
        float speed = 1f;
        List<Mp4Chapters.Chapter> chapters = Collections.emptyList();
        boolean sleepActive;
    }
    private static volatile State state = new State();
    private static PlaybackService active;
    static State snapshot() { return state; }
    static int playbackPosition() { return active == null ? 0 : active.current(); }
    static void stopIfPlaying(String id) {
        if (active != null && id.equals(state.id)) {
            active.pause();
            active.book = null;
            active.ready = false;
            active.releasePlayer();
            active.publish();
            active.stopSelf();
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        active = this;
        books = new Books(this);
        audio = getSystemService(AudioManager.class);
        AudioAttributes attrs = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(change -> {
                if (change < 0) pause();
            }, clock).build();
        session = new MediaSession(this, "sovo.");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play(); }
            @Override public void onPause() { pause(); }
            @Override public void onStop() { stopSelf(); }
            @Override public void onFastForward() { skip(SkipTarget.FORWARD); }
            @Override public void onRewind() { skip(SkipTarget.BACK); }
            @Override public void onSkipToNext() { skip(SkipTarget.FORWARD); }
            @Override public void onSkipToPrevious() { skip(SkipTarget.BACK); }
            @Override public void onSeekTo(long position) { jump((int) position); }
        });
        session.setActive(true);
        NotificationManager notices = getSystemService(NotificationManager.class);
        notices.createNotificationChannel(new NotificationChannel("playback", getString(R.string.player), NotificationManager.IMPORTANCE_LOW));
        IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy, filter);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (OPEN.equals(action) || RESUME_LATEST.equals(action)) {
            boolean widgetResume = RESUME_LATEST.equals(action);
            // A repeated widget tap must not restart active playback or seek.
            if (widgetResume && book != null && (playing() || wantsPlay)) return START_NOT_STICKY;
            Books.Book next = widgetResume ? books.latestPlayed() : books.get(intent.getStringExtra("id"));
            if (next == null) {
                if (widgetResume) ResumeWidget.refresh(this);
                stopSelf();
                return START_NOT_STICKY;
            }
            if (book != null && book.id.equals(next.id) && player != null && !end) {
                // Reuse an in-flight player for either foreground-service entry point.
                // Promote before play() can immediately pause for an expired sleep deadline.
                enterForeground();
                play();
            } else {
                save();
                clearSleep();
                book = next;
                speed = books.speed(next.id);
                track = Math.max(0, Math.min(books.track(next.id), next.tracks.size() - 1));
                load(books.position(next.id), true);
            }
        } else if (TOGGLE.equals(action)) {
            if (playing() || wantsPlay) pause(); else play();
        } else if (STOP.equals(action)) stopSelf();
        else if (SEEK.equals(action)) jump(intent.getIntExtra("position", 0));
        else if (SKIP.equals(action)) skip(intent.getIntExtra("offset", 0));
        else if (book != null && book.id.equals(intent.getStringExtra("id"))) {
            if (SPEED.equals(action)) changeSpeed(intent.getFloatExtra("speed", 1f));
            if (SLEEP.equals(action)) setSleep(intent.getIntExtra("minutes", 0), intent.getBooleanExtra("fade", false));
            if (OPEN_BOOKMARK.equals(action)) openBookmark(intent.getIntExtra("track", -1),
                intent.getIntExtra("position", -1));
        }
        return START_NOT_STICKY;
    }

    private void load(int saved, boolean autoplay) {
        releasePlayer();
        if (chapterWork != null) chapterWork.cancel(true);
        chapterRevision++;
        chapters = Collections.emptyList();
        position = Math.max(0, saved);
        pendingPosition = -1;
        seekingPosition = -1;
        appliedSpeed = 1f;
        ready = false;
        end = false;
        wantsPlay = autoplay;
        if (autoplay) enterForeground();
        publish();
        player = new MediaPlayer();
        player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        player.setOnPreparedListener(mp -> {
            if (mp != player) return;
            ready = true;
            android.net.Uri uri = book.tracks.get(track);
            int sampleAt = position < mp.getDuration() ? position : 0;
            pendingAnalysis = analysis.submit(() -> {
                if (TrackLevel.needsClarity(this, uri, sampleAt)) clock.post(() -> {
                    if (player == mp) clarity = SpeechClarity.attach(mp.getAudioSessionId());
                });
            });
            readChapters(book.tracks.get(track), mp.getDuration(), chapterRevision);
            if (position >= mp.getDuration()) position = 0;
            if (position > 0) seek(position);
            else if (wantsPlay) play();
            else publish();
        });
        player.setOnSeekCompleteListener(mp -> {
            if (mp != player || pendingPosition < 0) return;
            if (pendingPosition != seekingPosition) {
                seekingPosition = pendingPosition;
                mp.seekTo(seekingPosition, MediaPlayer.SEEK_CLOSEST);
                return;
            }
            pendingPosition = -1;
            seekingPosition = -1;
            if (wantsPlay && !playing()) play();
            else publish();
        });
        player.setOnCompletionListener(mp -> {
            if (mp != player) return;
            if (track + 1 < book.tracks.size()) {
                boolean stopAtBoundary = sleepChapterEnd > 0 || sleepTimeExpired();
                if (stopAtBoundary) pauseForSleep();
                track++;
                books.save(book.id, track, 0);
                load(0, !stopAtBoundary);
            } else {
                clearSleep();
                end = true;
                position = 0;
                books.save(book.id, 0, 0);
                pause();
            }
        });
        player.setOnErrorListener((mp, what, extra) -> {
            if (mp == player) failed();
            return true;
        });
        try {
            player.setDataSource(this, book.tracks.get(track));
            player.prepareAsync();
        } catch (Exception unavailable) { failed(); }
    }

    private void failed() {
        releasePlayer();
        ready = false;
        wantsPlay = false;
        publish();
        Toasts.playbackError(this);
        stopSelf();
    }

    private void play() {
        if (book == null) return;
        if (sleepTimeExpired()) {
            pauseForSleep();
            return;
        }
        wantsPlay = true;
        if (end) {
            track = 0;
            load(0, true);
            return;
        }
        enterForeground();
        if (!ready || pendingPosition >= 0) {
            publish();
            return;
        }
        if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            player.start();
            clock.removeCallbacks(checkpoint);
            clock.postDelayed(checkpoint, 5000);
            books.markPlayed(book.id);
            applySpeed();
            save();
            checkSleep();
        } else {
            pause();
            return;
        }
        publish();
    }

    private void pause() {
        clock.removeCallbacks(checkpoint);
        wantsPlay = false;
        clock.removeCallbacks(sleepCheck);
        if (player != null && ready) player.setVolume(1f, 1f);
        if (playing()) player.pause();
        save();
        audio.abandonAudioFocusRequest(focus);
        if (foreground) {
            stopForeground(STOP_FOREGROUND_DETACH);
            foreground = false;
        }
        publish();
    }

    private boolean playing() { return ready && player != null && player.isPlaying(); }
    private int current() {
        if (pendingPosition >= 0) return pendingPosition;
        return ready && player != null ? player.getCurrentPosition() : position;
    }

    private void changeSpeed(float requested) {
        if (requested < 0.75f || requested > 2f || Float.isNaN(requested)) return;
        speed = requested;
        if (playing()) applySpeed();
        books.setSpeed(book.id, speed);
        publish();
    }

    private void applySpeed() {
        if (appliedSpeed == speed) return;
        try {
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
            appliedSpeed = speed;
        } catch (IllegalArgumentException | IllegalStateException unsupported) {
            speed = appliedSpeed;
            books.setSpeed(book.id, speed);
        }
    }

    private void openBookmark(int targetTrack, int targetPosition) {
        if (targetTrack < 0 || targetTrack >= book.tracks.size() || targetPosition < 0) return;
        if (targetTrack == track && ready && !end) {
            jump(targetPosition);
            return;
        }
        navigateToTrack(targetTrack, targetPosition);
    }

    // Manual file navigation preserves the user's playback intent even when
    // isPlaying() is briefly false during a seek or buffering. A chapter-end
    // sleep boundary belongs to its original file; a wall-time deadline survives.
    private void navigateToTrack(int targetTrack, int targetPosition) {
        boolean autoplay = wantsPlay;
        if (sleepChapterEnd > 0) clearSleep();
        track = targetTrack;
        books.save(book.id, track, targetPosition);
        load(targetPosition, autoplay);
    }

    private void readChapters(android.net.Uri source, int duration, int revision) {
        chapterWork = chapterReader.submit(() -> {
            List<Mp4Chapters.Chapter> result = Collections.emptyList();
            try (AssetFileDescriptor asset = getContentResolver().openAssetFileDescriptor(source, "r")) {
                if (asset != null) {
                    try (FileInputStream input = asset.createInputStream()) {
                        long length = asset.getLength();
                        if (length < 0) length = input.getChannel().size() - asset.getStartOffset();
                        result = Mp4Chapters.read(input.getChannel(), asset.getStartOffset(), length, duration);
                    }
                }
            } catch (java.io.IOException | RuntimeException inaccessible) {
                // Non-seekable sources can still play as a single chapter.
            }
            List<Mp4Chapters.Chapter> loaded = result;
            clock.post(() -> {
                if (revision == chapterRevision && ready) {
                    chapters = loaded;
                    publish();
                }
            });
        });
    }

    static int embeddedChapter(List<Mp4Chapters.Chapter> entries, int position) {
        int current = -1;
        for (int i = 0; i < entries.size() && entries.get(i).start <= position; i++) current = i;
        return current;
    }

    private void setSleep(int minutes, boolean fade) {
        if (minutes < CHAPTER_END || minutes > 180 || (minutes == CHAPTER_END && (!ready || end))) return;
        clearSleep();
        sleepFade = fade;
        if (minutes == CHAPTER_END) {
            int next = embeddedChapter(chapters, current()) + 1;
            sleepChapterEnd = next < chapters.size() ? chapters.get(next).start : player.getDuration();
        } else if (minutes > 0) {
            sleepDeadline = SystemClock.elapsedRealtime() + minutes * 60_000L;
        }
        checkSleep();
        publish();
    }

    private boolean sleepTimeExpired() {
        return sleepDeadline > 0 && SystemClock.elapsedRealtime() >= sleepDeadline;
    }

    private void checkSleep() {
        clock.removeCallbacks(sleepCheck);
        if (sleepDeadline == 0 && sleepChapterEnd == 0) return;
        if (sleepTimeExpired() || (sleepChapterEnd > 0 && current() >= sleepChapterEnd)) {
            pauseForSleep();
            return;
        }
        if (!playing()) return;
        long remaining = sleepDeadline > 0 ? sleepDeadline - SystemClock.elapsedRealtime()
            : (long) ((sleepChapterEnd - current()) / speed);
        if (sleepFade) {
            float volume = Math.min(1f, Math.max(0f, remaining / 5_000f));
            player.setVolume(volume, volume);
        }
        clock.postDelayed(sleepCheck, Math.max(20, Math.min(remaining, sleepFade ? 250 : 500)));
    }

    private void pauseForSleep() {
        clearSleep();
        pause();
    }

    private void clearSleep() {
        clock.removeCallbacks(sleepCheck);
        sleepDeadline = 0;
        sleepChapterEnd = 0;
        if (ready && player != null) player.setVolume(1f, 1f);
    }

    private void skip(int offset) {
        if (!ready || end) return;
        SkipTarget target = SkipTarget.from(track, book.tracks.size(), current(), player.getDuration(), offset);
        if (target.track == track) {
            jump(target.position);
            return;
        }
        navigateToTrack(target.track, target.position);
    }

    private void jump(int next) {
        if (!ready || end) return;
        position = Math.max(0, Math.min(next, player.getDuration() - 1));
        books.save(book.id, track, position);
        seek(position);
    }

    private void seek(int target) {
        pendingPosition = target;
        if (seekingPosition < 0) {
            seekingPosition = target;
            player.seekTo(target, MediaPlayer.SEEK_CLOSEST);
        }
        publish();
    }

    private void save() {
        if (book != null && ready && !end) {
            position = current();
            books.save(book.id, track, position);
        }
    }

    private PendingIntent serviceAction(String action, int code, int offset) {
        Intent intent = new Intent(this, PlaybackService.class).setAction(action).putExtra("offset", offset);
        return PendingIntent.getService(this, code, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification notification() {
        PendingIntent content = PendingIntent.getActivity(this, 0, new Intent(this, LibraryActivity.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, "playback").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(book.title).setContentIntent(content).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_rew, getString(R.string.back), serviceAction(SKIP, 1, SkipTarget.BACK)).build())
            .addAction(new Notification.Action.Builder(playing() ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                getString(playing() ? R.string.pause : R.string.play), serviceAction(TOGGLE, 2, 0)).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_ff, getString(R.string.forward), serviceAction(SKIP, 3, SkipTarget.FORWARD)).build())
            .setDeleteIntent(serviceAction(STOP, 4, 0))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2))
            .build();
    }

    private void enterForeground() {
        if (!foreground) {
            startForeground(NOTICE, notification());
            foreground = true;
        }
    }

    private void publish() {
        State next = new State();
        if (book != null) {
            next.id = book.id;
            next.title = book.title;
            next.chapter = track + 1;
            next.count = book.tracks.size();
            next.position = current();
            next.duration = ready ? player.getDuration() : 0;
            next.playing = playing();
            next.speed = speed;
            next.chapters = chapters;
            next.sleepActive = sleepDeadline > 0 || sleepChapterEnd > 0;
            session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, book.title)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, next.duration).build());
            session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE |
                    PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS |
                    PlaybackState.ACTION_STOP | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND)
                .setState(next.playing ? PlaybackState.STATE_PLAYING : wantsPlay ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PAUSED,
                    next.position, next.playing ? speed : 0).build());
            if (ready || foreground) getSystemService(NotificationManager.class).notify(NOTICE, notification());
        }
        state = next;
    }

    private void releasePlayer() {
        clock.removeCallbacks(checkpoint);
        if (pendingAnalysis != null) pendingAnalysis.cancel(true);
        pendingAnalysis = null;
        SpeechClarity.release(clarity);
        clarity = null;
        if (player != null) { player.release(); player = null; }
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        analysis.shutdownNow();
        save();
        clock.removeCallbacks(checkpoint);
        clock.removeCallbacks(sleepCheck);
        chapterRevision++;
        chapterReader.shutdownNow();
        unregisterReceiver(noisy);
        audio.abandonAudioFocusRequest(focus);
        releasePlayer();
        session.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        getSystemService(NotificationManager.class).cancel(NOTICE);
        state = new State();
        active = null;
        super.onDestroy();
    }

    private static final class Toasts {
        static void playbackError(Context context) {
            android.widget.Toast.makeText(context, R.string.playback_error, android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
