package dev.sovo.player;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.audiofx.AudioEffect;
import android.media.session.*;
import android.os.*;

public final class PlaybackService extends Service {
    public static final String OPEN = "open", TOGGLE = "toggle", SKIP = "skip", STOP = "stop", SEEK = "seek";
    static final String SPEECH_CLARITY = "speechClarity";
    private static final int NOTICE = 1;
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
    private boolean clarityUnavailable;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private Books.Book book;
    private int track, position;
    private boolean ready, wantsPlay, foreground, end;
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent event) { pause(); }
    };

    static final class State {
        String id, title;
        int chapter, count, position, duration;
        boolean playing, clarityEnabled, clarityUnavailable;
    }
    private static volatile State state = new State();
    private static PlaybackService active;
    static State snapshot() { return state; }
    static int playbackPosition() { return active == null ? 0 : active.current(); }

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
        if (OPEN.equals(action)) {
            Books.Book next = books.get(intent.getStringExtra("id"));
            if (next == null) { stopSelf(); return START_NOT_STICKY; }
            if (book != null && book.id.equals(next.id) && ready && !end) play();
            else {
                save();
                book = next;
                track = Math.min(books.track(next.id), next.tracks.size() - 1);
                load(books.position(next.id), true);
            }
        } else if (SPEECH_CLARITY.equals(action)) {
            if (book != null && ready && book.id.equals(intent.getStringExtra("id"))) {
                boolean enabled = intent.getBooleanExtra("enabled", false);
                setClarity(enabled);
                if (!enabled || clarity != null) books.setSpeechClarity(book.id, enabled);
                publish();
            }
        } else if (TOGGLE.equals(action)) {
            if (playing() || wantsPlay) pause(); else play();
        } else if (STOP.equals(action)) stopSelf();
        else if (SEEK.equals(action)) jump(intent.getIntExtra("position", 0));
        else if (SKIP.equals(action)) skip(intent.getIntExtra("offset", 0));
        return START_NOT_STICKY;
    }

    private void load(int saved, boolean autoplay) {
        releasePlayer();
        position = saved;
        ready = false;
        end = false;
        wantsPlay = autoplay;
        publish();
        if (autoplay) enterForeground();
        player = new MediaPlayer();
        player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        player.setOnPreparedListener(mp -> {
            if (mp != player) return;
            ready = true;
            if (books.speechClarity(book.id)) setClarity(true);
            if (position >= mp.getDuration()) position = 0;
            mp.seekTo(position);
            if (wantsPlay) play();
            else publish();
        });
        player.setOnCompletionListener(mp -> {
            if (mp != player) return;
            if (track + 1 < book.tracks.size()) {
                track++;
                books.save(book.id, track, 0);
                load(0, true);
            } else {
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
        wantsPlay = true;
        if (end) {
            track = 0;
            load(0, true);
            return;
        }
        enterForeground();
        if (ready && audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            player.start();
            clock.removeCallbacks(checkpoint);
            clock.postDelayed(checkpoint, 5000);
            save();
        } else if (ready) {
            pause();
            return;
        }
        publish();
    }

    private void pause() {
        clock.removeCallbacks(checkpoint);
        wantsPlay = false;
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
    private int current() { return ready && player != null ? player.getCurrentPosition() : position; }

    private void skip(int offset) {
        if (!ready || end) return;
        SkipTarget target = SkipTarget.from(track, book.tracks.size(), current(), player.getDuration(), offset);
        if (target.track == track) {
            jump(target.position);
            return;
        }
        boolean autoplay = playing();
        track = target.track;
        books.save(book.id, track, target.position);
        load(target.position, autoplay);
    }

    private void jump(int next) {
        if (!ready || end) return;
        position = Math.max(0, Math.min(next, player.getDuration() - 1));
        player.seekTo(position);
        books.save(book.id, track, position);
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
            next.clarityEnabled = clarity != null;
            next.clarityUnavailable = clarityUnavailable;
            session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, book.title)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, next.duration).build());
            session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE |
                    PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS |
                    PlaybackState.ACTION_STOP | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND)
                .setState(next.playing ? PlaybackState.STATE_PLAYING : wantsPlay ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PAUSED,
                    next.position, next.playing ? 1 : 0).build());
            if (ready || foreground) getSystemService(NotificationManager.class).notify(NOTICE, notification());
        }
        state = next;
    }

    private void setClarity(boolean enabled) {
        if (enabled && clarity == null) {
            clarity = SpeechClarity.attach(player.getAudioSessionId());
            clarityUnavailable = clarity == null;
        } else if (!enabled) {
            SpeechClarity.release(clarity);
            clarity = null;
            clarityUnavailable = false;
        }
    }

    private void releasePlayer() {
        clock.removeCallbacks(checkpoint);
        setClarity(false);
        if (player != null) { player.release(); player = null; }
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        save();
        clock.removeCallbacks(checkpoint);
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
