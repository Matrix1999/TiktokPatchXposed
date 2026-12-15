package com.golda.patchertiktok;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Select and share the original user-selected audio file using Android's public sharing API. */
public final class AudioShareActivity extends Activity {
    private static final int PICK_AUDIO = 4201;
    private Uri selected;
    private String selectedType;
    private TextView details, status, compatibility;
    private Button preview, share, shareTikTok;
    private MediaPlayer player;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(32), dp(24), dp(24));
        scroll.addView(root);
        setContentView(scroll);

        TextView heading = text(root, "Audio Share", 26);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        text(root, "Choose a music file or a recording to share in its original audio format.", 15);
        button(root, "Choose audio", v -> pick());
        details = text(root, "No audio selected", 16);
        preview = button(root, "Play audio", v -> play());
        share = button(root, "Share original audio", v -> shareAudio());
        shareTikTok = button(root, "Share to TikTok", v -> shareToTikTok());
        compatibility = text(root, "Choose an audio file to check TikTok compatibility.", 14);
        status = text(root, "The Android share menu lists applications that accept the chosen audio type.", 14);
        updateButtons();
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private TextView text(LinearLayout root, String label, int size) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setPadding(0, dp(8), 0, dp(8));
        root.addView(view);
        return view;
    }

    private Button button(LinearLayout root, String label, android.view.View.OnClickListener click) {
        Button view = new Button(this);
        view.setText(label);
        view.setOnClickListener(click);
        root.addView(view);
        return view;
    }

    private void pick() {
        stopPreview();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, PICK_AUDIO);
        } catch (Exception e) {
            status.setText("No audio file picker available.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_AUDIO || result != RESULT_OK || data == null || data.getData() == null) return;
        stopPreview();
        Uri candidate = data.getData();
        String type;
        try {
            type = getContentResolver().getType(candidate);
        } catch (Exception e) {
            status.setText("Could not access the selected file.");
            return;
        }
        if (type != null && !type.startsWith("audio/") && !"application/octet-stream".equals(type)) {
            status.setText("Choose an audio file.");
            return;
        }
        selected = candidate;
        selectedType = type != null && type.startsWith("audio/") ? type : "audio/*";
        String name = "Selected audio";
        try (Cursor cursor = getContentResolver().query(candidate,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String value = cursor.getString(0);
                if (value != null && !value.isEmpty()) name = value;
            }
        } catch (Exception ignored) {}
        details.setText(name + "\n" + selectedType);
        status.setText("Ready to preview or share the original file.");
        updateButtons();
    }

    private void updateButtons() {
        preview.setEnabled(selected != null);
        share.setEnabled(selected != null);
        boolean supported = selected != null && tikTokShareIntent() != null;
        shareTikTok.setEnabled(supported);
        compatibility.setText(selected == null ? "Choose an audio file to check TikTok compatibility."
            : supported ? "TikTok advertises a sharing interface for this audio type. Chat delivery depends on TikTok."
            : "This installed TikTok version does not advertise a sharing interface for this audio type.");
    }

    private void stopPreview() {
        if (player != null) {
            MediaPlayer old = player;
            player = null;
            old.release();
        }
        if (preview != null) preview.setText("Play audio");
    }

    private void play() {
        if (player != null) {
            stopPreview();
            return;
        }
        if (selected == null) return;
        try {
            MediaPlayer p = new MediaPlayer();
            player = p;
            p.setDataSource(this, selected);
            p.setOnPreparedListener(mp -> {
                if (player != mp) return;
                mp.start();
                preview.setText("Stop audio");
            });
            p.setOnCompletionListener(mp -> stopPreview());
            p.setOnErrorListener((mp, what, extra) -> {
                if (player == mp) {
                    stopPreview();
                    status.setText("Cannot play this file on your device.");
                }
                return true;
            });
            preview.setText("Cancel preview");
            p.prepareAsync();
        } catch (Exception e) {
            stopPreview();
            status.setText("Audio preview failed.");
        }
    }

    private Intent audioIntent() {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(selectedType);
        intent.putExtra(Intent.EXTRA_STREAM, selected);
        intent.setClipData(ClipData.newUri(getContentResolver(), "Audio", selected));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    private Intent tikTokShareIntent() {
        if (selected == null) return null;
        for (String pkg : new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"}) {
            Intent intent = audioIntent().setPackage(pkg);
            for (ResolveInfo target : getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
                if (target.activityInfo != null && target.activityInfo.exported && target.activityInfo.enabled) {
                    return intent;
                }
            }
        }
        return null;
    }

    private void shareToTikTok() {
        Intent intent = tikTokShareIntent();
        if (intent == null) { updateButtons(); return; }
        stopPreview();
        try {
            startActivity(intent);
        } catch (Exception e) {
            status.setText("TikTok could not open this audio file.");
            updateButtons();
        }
    }

    private void shareAudio() {
        if (selected == null) return;
        stopPreview();
        try {
            startActivity(Intent.createChooser(audioIntent(), "Share audio"));
        } catch (Exception e) {
            status.setText("No compatible sharing application found.");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (shareTikTok != null) updateButtons();
    }

    @Override protected void onPause() {
        stopPreview();
        super.onPause();
    }

    @Override protected void onDestroy() {
        stopPreview();
        super.onDestroy();
    }
}
