# Audio Share helper

The main branch includes an independent audio-only helper in the module APK.

1. Build and install the module from main.
2. Open **Audio Share** in the Android launcher.
3. Pick a recording or music file you are permitted to share.
4. Preview it with **Play audio**.
5. Tap **Share original audio** and choose an application that supports audio attachments.

This passes the original audio URI through Android's standard sharing chooser with a temporary read permission. It performs no transcoding, video creation, background upload or automatic sending.

The **Share to TikTok** button checks Android's declared sharing activities for the selected audio MIME type at runtime. It is enabled only when an installed TikTok variant advertises an exported matching activity. Opening that interface does not establish that a private chat recipient can be selected. TikTok's published external sharing interface does not list audio attachments, and native imported voice-note delivery remains unverified. The original file is shared only when the user taps a sharing button.

## TikTok 48.1.4 compatibility

Android on the test device resolved no TikTok activity for `ACTION_SEND` with `audio/*`, `audio/mpeg`, `audio/mp4`, `audio/wav`, `audio/ogg`, or `audio/aac`. The same check resolved TikTok's share activity for `video/mp4`, which is outside this feature's audio-only scope. None of the 70 split manifests declared an audio-specific MIME type. The base manifest's wildcard declarations cover package visibility or a link-sharing action and did not resolve an audio share destination.

Recipient playback remains blocked until TikTok offers a supported way to import a local audio file into the chat composer. See [TikTok Share Kit for Android](https://developers.tiktok.com/docs/en/share-kit-android-quickstart-v2).

## Verification

Build the module using its existing workflow, test local preview with MP3 and M4A files, verify that a supported destination receives the unchanged audio, and verify unrelated module functionality. Use the Android CI workflow on GitHub for build verification. Preview and original-audio sharing still need functional testing.

