# Signal K Voice Assistant

Boaty 0.1.1 is an Android ARM64 listening experiment. Vosk runs continuously on the tablet. It compares the final English transcript with a configurable prefix. This costs more power than a dedicated wake detector. No cloud transcription, audio uploads or recordings. Recent speech including unrelated conversations appears in memory on screen until process exit.

## Install and test

Open Actions → Android → latest successful run → Artifacts. Extract the ZIP and install the debug APK. A new runner may sign with a different debug key, requiring uninstall before reinstall. To build locally use JDK 17, Android SDK 35 and Gradle 8.9. Follow the model download and build commands in .github/workflows/android.yml. The bundled [Vosk small US English model](https://alphacephei.com/vosk/models) is Apache 2.0 licensed.

1. Allow the microphone, leave the URL blank and tap Listen / save. Wait for Listening. Try in airplane mode.
2. Say “Okay Sugar Shack skip this song” in one breath. If Heard shows “okay sugar shack” or similar, enter that exact prefix and tap Listen / save. Try “hey sailor” as a control.
3. Say only the wake phrase. When Speak now appears, finish a short question within six seconds. Talk once bypasses the prefix for one utterance within 15 seconds while leaving normal listening enabled.
4. Test from across the room and with music. Lock the screen and try again, then check history. Tap Stop to release the mic. Restart listening manually after reboot.

## Signal K PUT test

This ARM64 test package installs as Boaty PUT alongside the old app. Stop the old listener first. The default wake phrase is “okay sugar shack”. Use a server origin only, without a path. For offline tests clear the address and tap Listen / save.

1. On a trusted network enter the server origin. Prefer HTTPS. HTTP exposes the device token and speech transcripts in transit.
2. Tap Request / Check once. Approve the matching Boaty Android device with read/write access under Signal K Security → Access Requests. This grants general device write access. Tap Request / Check again to retrieve the grant. The token is encrypted locally with Android Keystore and bound to the server origin. Forget clears local access. Revoke the device on Signal K separately.
3. Deploy a Signal K PUT handler for commands.voiceAssistant.command in embedded Node-RED. Probe sends {"value":"probe"} to /signalk/v1/api/vessels/self/commands/voiceAssistant/command. Verify receipt in Node-RED Debug. COMPLETED indicates handler receipt only.
4. Tap Listen / save. Arm the Boaty PUT test flow for one command and try “okay sugar shack skip this song”. Any permitted writer can submit while armed. Keep the test flow disarmed outside tests. No automatic command retries. This version replaces the earlier HTTP POST transport.
