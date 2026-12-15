# Audio Share helper

This branch adds an independent, user-initiated audio utility to the module APK. It uses Android's file picker, local playback, Media3 Transformer and MediaStore. It does not modify TikTok's chat transport or inject messages.

## How to use

1. Install an APK built from this branch.
2. Open the **Audio Share** launcher entry.
3. Choose an audio file that you have permission to share.
4. Adjust the start position and clip duration, then preview the clip.
5. Choose **Save MP4 to phone gallery** to create an H.264/AAC video locally.
6. Open TikTok, select an eligible conversation, tap Album, and select the saved video from Movies/AudioShare. Review it and send using the standard chat interface.

**Share original audio to supported apps** opens Android's standard share sheet instead. TikTok may not appear as an audio target. The helper does not promise native voice-note sending, direct insertion into the chat menu, or unattended sending.

## Compatibility

Gallery export requires Android 10 or newer and a working device encoder. This includes Android 13 at the API level. Audio decode and export depend on the selected media and device codecs. Each exported clip can be up to 60 seconds. This is a conservative helper limit, not a claim about all TikTok versions or chats.

## Verification checklist

- Build the feature branch with the repository's existing build workflow.
- Open the Audio Share activity on Android 13.
- Choose MP3 and M4A samples and verify preview, trimming, cancellation and error handling.
- Verify an exported MP4 contains valid audio and video tracks and appears in the gallery.
- Confirm that an eligible TikTok conversation offers the exported clip in Album and that a consenting recipient can play it.
- Confirm that existing module settings and unrelated features still function.

The source has been committed but this checklist has not yet been executed. No native TikTok voice-message import path has been verified.
