# Audio Share helper

The main branch includes an independent audio-only helper in the module APK.

1. Build and install the module from main.
2. Open **Audio Share** in the Android launcher.
3. Pick a recording or music file you are permitted to share.
4. Preview it with **Play audio**.
5. Tap **Share original audio** and choose an application that supports audio attachments.

This passes the original audio URI through Android's standard sharing chooser with a temporary read permission. It performs no transcoding, video creation, background upload or automatic sending.

TikTok's published external sharing interface does not list audio attachments. If TikTok does not appear in the audio chooser, this helper cannot send the file into a TikTok chat. Native imported voice-note delivery is unverified.

## Verification

Build the module using its existing workflow, test local preview with MP3 and M4A files, verify that a supported destination receives the unchanged audio, and verify unrelated module functionality. Device and build testing are pending.

