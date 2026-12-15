package com.golda.patchertiktok;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

/** A user-controlled audio utility. No messaging credentials or private chat APIs. */
@UnstableApi
public final class AudioShareActivity extends Activity {
    private static final int PICK_AUDIO = 4201;
    // Conservative clip length for gallery media messages. Users may select any segment.
    private static final int MAX_CLIP_MS = 60000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Uri selected;
    private int durationMs;
    private TextView details, range, status;
    private SeekBar start, length;
    private Button choose, preview, original, export, cancel, openTikTok;
    private MediaPlayer player;
    private Transformer transformer;
    private File coverFile, outputFile;
    private boolean busy;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(32), dp(24), dp(24));
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
        TextView title = text(root, "Audio sharing", 26);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        text(root, "Select music or a recording you are allowed to share.", 15);
        choose = button(root, "Choose audio", v -> pick());
        details = text(root, "No audio selected", 15);
        text(root, "Start position", 14);
        start = new SeekBar(this); root.addView(start);
        text(root, "Clip length (up to 60 seconds)", 14);
        length = new SeekBar(this); root.addView(length);
        range = text(root, "", 15);
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { stopPreview(); }
            public void onStopTrackingTouch(SeekBar bar) {}
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (bar == start) updateLength();
                updateRange();
            }
        };
        start.setOnSeekBarChangeListener(listener);
        length.setOnSeekBarChangeListener(listener);
        preview = button(root, "Preview selected clip", v -> play());
        original = button(root, "Share original audio to supported apps", v -> shareOriginal());
        export = button(root, "Save MP4 to phone gallery", v -> exportClip());
        cancel = button(root, "Cancel export", v -> cancelExport());
        openTikTok = button(root, "Open TikTok", v -> launchTikTok());
        status = text(root, "For TikTok chat, choose the saved video in the chat's Album menu. Native audio-file attachments are not supported by the published sharing interface.", 14);
        refresh();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(LinearLayout root, String message, int size) {
        TextView v = new TextView(this); v.setText(message); v.setTextSize(size);
        v.setPadding(0, dp(8), 0, dp(8)); root.addView(v); return v;
    }
    private Button button(LinearLayout root, String label, android.view.View.OnClickListener click) {
        Button b = new Button(this); b.setText(label); b.setOnClickListener(click); root.addView(b); return b;
    }
    private void pick() {
        stopPreview();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(i, PICK_AUDIO); }
        catch (Exception e) { status.setText("No audio file picker available."); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_AUDIO || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri candidate = data.getData();
        selected = null; durationMs = 0; busy = true; refresh();
        details.setText("Reading selected audio…");
        new Thread(() -> {
            int duration = 0;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, candidate);
                String ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                String hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO);
                if ("yes".equalsIgnoreCase(hasAudio) && ms != null) {
                    long parsed = Long.parseLong(ms);
                    if (parsed > 0 && parsed <= Integer.MAX_VALUE) duration = (int) parsed;
                }
            } catch (Exception ignored) {} finally {
                try { retriever.release(); } catch (Exception ignoredRelease) {}
            }
            final int resultMs = duration;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (resultMs <= 0) {
                    details.setText("Could not read an audio track.");
                    status.setText("Choose a playable, unprotected audio file.");
                } else {
                    selected = candidate;
                    durationMs = resultMs;
                    details.setText("Audio selected · " + format(durationMs));
                    start.setMax(Math.max(0, durationMs - 1)); start.setProgress(0);
                    updateLength(); length.setProgress(length.getMax());
                    updateRange();
                    status.setText("Preview or select a segment to export.");
                }
                refresh();
            });
        }, "audio-metadata").start();
    }
    private static String format(int ms) {
        int seconds = Math.max(0, ms) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
    private void updateLength() {
        int maximum = Math.max(0, Math.min(MAX_CLIP_MS, durationMs - start.getProgress()));
        length.setMax(maximum); if (length.getProgress() == 0 && maximum > 0) length.setProgress(maximum);
    }
    private void updateRange() {
        range.setText(selected == null ? "" : format(start.getProgress()) + " to " +
            format(start.getProgress() + length.getProgress()));
        if (export != null) refresh();
    }
    private void refresh() {
        boolean ready = selected != null && !busy;
        choose.setEnabled(!busy);
        start.setEnabled(ready); length.setEnabled(ready);
        preview.setEnabled(ready && length.getProgress() > 0);
        original.setEnabled(ready);
        export.setEnabled(ready && length.getProgress() > 0 && Build.VERSION.SDK_INT >= 29);
        cancel.setEnabled(transformer != null);
        openTikTok.setEnabled(!busy);
    }
    private void stopPreview() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
        if (preview != null) preview.setText("Preview selected clip");
    }
    private void play() {
        if (player != null) { stopPreview(); return; }
        final int from = start.getProgress(), clipMs = length.getProgress();
        if (selected == null || clipMs <= 0) return;
        try {
            MediaPlayer p = new MediaPlayer(); player = p;
            p.setDataSource(this, selected);
            p.setOnErrorListener((mp, what, extra) -> { stopPreview(); status.setText("Audio preview failed."); return true; });
            p.setOnCompletionListener(mp -> stopPreview());
            p.setOnSeekCompleteListener(mp -> {
                if (player != mp) return;
                mp.start(); handler.postDelayed(this::stopPreview, clipMs);
            });
            p.setOnPreparedListener(mp -> {
                if (player != mp) return;
                if (from == 0) { mp.start(); handler.postDelayed(this::stopPreview, clipMs); }
                else mp.seekTo(from, MediaPlayer.SEEK_CLOSEST);
            });
            preview.setText("Stop preview");
            p.prepareAsync();
        } catch (Exception e) { stopPreview(); status.setText("Audio preview failed."); }
    }
    private void shareOriginal() {
        stopPreview();
        Intent i = new Intent(Intent.ACTION_SEND);
        String type = getContentResolver().getType(selected);
        i.setType(type != null && type.startsWith("audio/") ? type : "audio/*");
        i.putExtra(Intent.EXTRA_STREAM, selected);
        i.setClipData(ClipData.newUri(getContentResolver(), "Audio", selected));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, "Share audio")); }
        catch (Exception e) { status.setText("No compatible sharing app available."); }
    }
    private void exportClip() {
        if (Build.VERSION.SDK_INT < 29 || selected == null || busy) return;
        stopPreview();
        int from = start.getProgress(), clipMs = length.getProgress();
        if (clipMs <= 0) return;
        busy = true; status.setText("Preparing video…"); refresh();
        try {
            coverFile = File.createTempFile("audio-cover-", ".png", getCacheDir());
            Bitmap bitmap = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888);
            try {
                Canvas canvas = new Canvas(bitmap); canvas.drawColor(Color.rgb(22, 25, 34));
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(38);
                canvas.drawText("Audio clip", 240, 230, paint);
                paint.setTextSize(24); paint.setColor(Color.LTGRAY);
                canvas.drawText(format(clipMs), 240, 280, paint);
                try (OutputStream out = new FileOutputStream(coverFile)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new java.io.IOException("Cover encoding failed");
                }
            } finally { bitmap.recycle(); }
            outputFile = File.createTempFile("audio-video-", ".mp4", getCacheDir());
            if (!outputFile.delete()) throw new java.io.IOException("Output unavailable");
            MediaItem audio = new MediaItem.Builder().setUri(selected)
                .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(from).setEndPositionMs((long) from + clipMs).build()).build();
            MediaItem image = new MediaItem.Builder().setUri(Uri.fromFile(coverFile))
                .setImageDurationMs(clipMs).build();
            EditedMediaItem audioEdit = new EditedMediaItem.Builder(audio).build();
            EditedMediaItem imageEdit = new EditedMediaItem.Builder(image).setFrameRate(15).build();
            Composition composition = new Composition.Builder(Arrays.asList(
                EditedMediaItemSequence.withVideoFrom(Collections.singletonList(imageEdit)),
                EditedMediaItemSequence.withAudioFrom(Collections.singletonList(audioEdit)))).build();
            transformer = new Transformer.Builder(this)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(new Transformer.Listener() {
                    @Override public void onCompleted(Composition c, ExportResult result) {
                        transformer = null;
                        File completed = outputFile; outputFile = null;
                        deleteCover(); refresh();
                        status.setText("Saving to gallery…");
                        new Thread(() -> saveVideo(completed), "audio-gallery-save").start();
                    }
                    @Override public void onError(Composition c, ExportResult result, ExportException error) {
                        transformer = null; cleanTemp(); busy = false;
                        status.setText("Video export failed. Try another audio format or a shorter segment.");
                        refresh();
                    }
                }).build();
            transformer.start(composition, outputFile.getAbsolutePath());
            status.setText("Converting audio to an MP4 video locally…");
            refresh();
        } catch (Exception e) {
            cancelExport();
            status.setText("Could not start video export.");
        }
    }
    private void saveVideo(File completed) {
        Uri item = null;
        boolean success = false;
        try {
            ContentValues metadata = new ContentValues();
            metadata.put(MediaStore.Video.Media.DISPLAY_NAME, "AudioClip-" + System.currentTimeMillis() + ".mp4");
            metadata.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            metadata.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AudioShare");
            metadata.put(MediaStore.Video.Media.IS_PENDING, 1);
            item = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, metadata);
            if (item == null) throw new java.io.IOException("MediaStore insert failed");
            try (InputStream in = new java.io.FileInputStream(completed);
                 OutputStream out = getContentResolver().openOutputStream(item)) {
                if (out == null) throw new java.io.IOException("MediaStore output unavailable");
                byte[] buffer = new byte[65536]; int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            ContentValues ready = new ContentValues(); ready.put(MediaStore.Video.Media.IS_PENDING, 0);
            if (getContentResolver().update(item, ready, null, null) <= 0)
                throw new java.io.IOException("Could not publish video");
            success = true;
        } catch (Exception ignored) {
            if (item != null) try { getContentResolver().delete(item, null, null); } catch (Exception ignoredDelete) {}
        } finally { if (completed != null) completed.delete(); }
        final boolean saved = success;
        runOnUiThread(() -> {
            if (isDestroyed()) return;
            busy = false;
            status.setText(saved ? "Saved to Movies/AudioShare. Open the recipient's TikTok chat, tap Album, and select the saved MP4." : "Could not save to the gallery.");
            refresh();
        });
    }
    private void launchTikTok() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.zhiliaoapp.musically");
        if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.ss.android.ugc.trill");
        if (i != null) startActivity(i);
        else status.setText("TikTok is not installed.");
    }
    private void deleteCover() { if (coverFile != null) { coverFile.delete(); coverFile = null; } }
    private void cleanTemp() { deleteCover(); if (outputFile != null) { outputFile.delete(); outputFile = null; } }
    private void cancelExport() {
        if (transformer != null) { transformer.cancel(); transformer = null; }
        cleanTemp(); busy = false; status.setText("Export cancelled."); refresh();
    }
    @Override protected void onPause() { stopPreview(); super.onPause(); }
    @Override protected void onDestroy() {
        stopPreview();
        if (transformer != null) { transformer.cancel(); transformer = null; }
        cleanTemp(); super.onDestroy();
    }
}
