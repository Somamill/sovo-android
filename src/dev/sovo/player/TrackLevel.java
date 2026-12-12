package dev.sovo.player;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Sample one second near the listening position without opening a microphone or delaying playback. */
final class TrackLevel {
    static boolean needsClarity(Context context, Uri uri, int positionMs) {
        MediaExtractor source = new MediaExtractor();
        MediaCodec decoder = null;
        try {
            source.setDataSource(context, uri, null);
            MediaFormat track = null;
            for (int i = 0; i < source.getTrackCount(); i++) {
                MediaFormat candidate = source.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = candidate;
                    source.selectTrack(i);
                    break;
                }
            }
            if (track == null || Thread.currentThread().isInterrupted()) return false;
            source.seekTo(positionMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            decoder = MediaCodec.createDecoderByType(track.getString(MediaFormat.KEY_MIME));
            decoder.configure(track, null, null, 0);
            decoder.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean eof = false;
            float peak = 0;
            long first = -1;
            long deadline = SystemClock.elapsedRealtime() + 2500;
            while (!Thread.currentThread().isInterrupted() && SystemClock.elapsedRealtime() < deadline) {
                int input = eof ? -1 : decoder.dequeueInputBuffer(5000);
                if (input >= 0) {
                    int count = source.readSampleData(decoder.getInputBuffer(input), 0);
                    eof = count < 0;
                    decoder.queueInputBuffer(input, 0, Math.max(0, count), eof ? 0 : source.getSampleTime(),
                        eof ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    if (!eof) source.advance();
                }
                int out = decoder.dequeueOutputBuffer(info, 5000);
                if (out < 0) continue;
                if (info.size > 0) {
                    MediaFormat pcm = decoder.getOutputFormat(out);
                    int encoding = pcm.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ? pcm.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
                    if (encoding != AudioFormat.ENCODING_PCM_16BIT && encoding != AudioFormat.ENCODING_PCM_FLOAT) return false;
                    ByteBuffer data = decoder.getOutputBuffer(out).duplicate().order(ByteOrder.nativeOrder());
                    data.position(info.offset).limit(info.offset + info.size);
                    peak = SpeechProfile.peak(data, encoding == AudioFormat.ENCODING_PCM_FLOAT, peak);
                    if (peak >= 0.24f) return false;
                    if (first < 0) first = info.presentationTimeUs;
                    if (info.presentationTimeUs - first >= 1_000_000) return SpeechProfile.quiet(peak);
                }
                decoder.releaseOutputBuffer(out, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return SpeechProfile.quiet(peak);
            }
        } catch (Exception unavailable) {
            // Streams that cannot be sampled continue through the ordinary player.
        } finally {
            try { if (decoder != null) decoder.release(); } finally { source.release(); }
        }
        return false;
    }
    private TrackLevel() {}
}
