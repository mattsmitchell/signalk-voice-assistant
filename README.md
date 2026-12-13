# Signal K Voice Assistant

Boaty 0.2.0 is an Android ARM64 listening experiment. Vosk runs continuously on the tablet. It compares the final English transcript with a configurable prefix. This costs more power than a dedicated wake detector. No cloud transcription, audio uploads or recordings. Recent speech including unrelated conversations appears in memory on screen until process exit.

## Install and test

Open Actions → Android → latest successful run → Artifacts. Extract the ZIP and install the debug APK. A new runner may sign with a different debug key, requiring uninstall before reinstall. To build locally use JDK 17, Android SDK 35 and Gradle 8.9. Follow the model download and build commands in .github/workflows/android.yml. The bundled [Vosk small US English model](https://alphacephei.com/vosk/models) is Apache 2.0 licensed.

1. Allow the microphone, leave the URL blank and tap Listen / save. Wait for Listening. Try in airplane mode.
2. Say “Okay Sugar Shack skip this song” in one breath. If Heard shows “okay sugar shack” or similar, enter that exact prefix and tap Listen / save. Try “hey sailor” as a control.
3. Say only the wake phrase. When Speak now appears, finish a short question within six seconds. Talk once bypasses the prefix for one utterance within 15 seconds while leaving normal listening enabled.
4. Test from across the room and with music. Lock the screen and try again, then check history. Tap Stop to release the mic. Restart listening manually after reboot.

## Signal K voice commands

The upgrade APK keeps the original package ID. In-place upgrades require the same signing key. Hosted debug builds can have different keys. Keep your working app and use the trial APK alongside it if necessary. Stop the other listener. Trial requires its own pairing. Keep the same signing key for later updates. Never commit a keystore to the repository.

On a trusted boat network, set the server origin and tap Request / Check. Approve the device for read/write in Signal K and check again. HTTP exposes tokens and speech in transit. The token is held using Android Keystore. An existing paired installation keeps its grant and gets a persistent local history label if it lacks the original client ID.

Enable Signal K Voice Commands, tap Probe, and expect Probe received. Enter comma-separated wake phrases, then Listen / save. Say a command in one breath or pause for the six-second follow-up window. History shows Heard, Command and Response. All commands use voice.command with a transaction UUID, reported device ID, text and UTC timestamp. Keep clocks synchronized. Pending results use GET polling only. Never repeat a PUT automatically. A timeout can mean the action already happened.
