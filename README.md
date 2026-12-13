# AI KINETIC ASSISTANT

Android voice assistant starter project.

## Features
- Gemini API key field and text requests.
- Hindi and English speech recognition and text-to-speech.
- User-controlled microphone start and Assistant ON/OFF switch.
- Quick launch for YouTube, Instagram, Chrome and Android Settings.
- Google web search and YouTube search shortcuts.
- GitHub Actions workflow to build a debug APK.

## Build an APK
1. Open the repository Actions tab.
2. Select Build AI KINETIC ASSISTANT APK.
3. Press Run workflow (or push a commit to main).
4. Download the AI-KINETIC-ASSISTANT-debug-apk artifact when the run completes.

## Requirements
- Android 8.0 (API 26) or newer.
- Microphone permission for voice input.
- A Gemini API key for AI answers.

## Important notes
- Microphone recognition starts only after the user taps the microphone button and grants permission.
- This initial version does not run a hidden or always-on background microphone service and does not implement Gemini Live streaming.
- The API key is entered at runtime and is not hardcoded in source. This starter version does not persist it between launches.
- The generated debug APK is for testing; production distribution should use a properly signed release build.
