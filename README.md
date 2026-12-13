# Signal K Voice Assistant

Boaty 0.1.0 is an Android ARM64 listening experiment. Vosk runs continuously on the tablet. It compares the final English transcript with a configurable prefix. This costs more power than a dedicated wake detector. No cloud transcription, audio uploads or recordings. Recent speech including unrelated conversations appears in memory on screen until process exit.

## Install and test

Open Actions → Android → latest successful run → Artifacts. Extract the ZIP and install the debug APK. A new runner may sign with a different debug key, requiring uninstall before reinstall. To build locally use JDK 17, Android SDK 35 and Gradle 8.9. Follow the model download and build commands in .github/workflows/android.yml. The bundled [Vosk small US English model](https://alphacephei.com/vosk/models) is Apache 2.0 licensed.

1. Allow the microphone, leave the URL blank and tap Listen / save. Wait for Listening. Try in airplane mode.
2. Say “Hey Boaty skip this song” in one breath. If Heard shows “hey boat he” or similar, enter that exact prefix and tap Listen / save. Try “hey sailor” as a control.
3. Say only the wake phrase. When Speak now appears, finish a short question within six seconds. Talk once bypasses the prefix for one utterance within 15 seconds while leaving normal listening enabled.
4. Test from across the room and with music. Lock the screen and try again, then check history. Tap Stop to release the mic. Restart listening manually after reboot.

## Optional test receiver

Use only a trusted, isolated test endpoint. The optional URL gets a JSON POST such as `{"text":"skip this song"}`. HTTP is cleartext and this prototype has no authentication. Do not enter credentials or connect to live controls. In Node-RED use HTTP In (POST) → Debug (msg.payload) with a parallel HTTP Response (200). Leave blank for local tests. No music, Emma or Signal K actions are wired yet.

Planned work includes dedicated wake detection, threshold tuning, authenticated commands, playback suppression and selectable navigation dashboards.
