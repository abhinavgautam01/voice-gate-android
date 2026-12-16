# Voice Gate for Android

A separate, foreground-only Android prototype. It does **not** change ChatGPT voice calls, recognize speakers for Dora, or access ChatGPT chats. It defaults to offline verification and does not save audio. Treat this as a filter, not authentication.

## Try it

1. Install the signed arm64 APK on Android 8 or later. If Android asks, allow installs only from the app opening this APK; turn that permission off afterward. Do not disable Play Protect.
2. Open Voice Gate. The phone must have a screen lock; confirm it and record three five-second samples. Speak naturally throughout each sample. The built-in Gate check does not ask for an account or API key.
3. Leave forwarding off. Record a new clip in your voice, then have a consenting second person try. Both the full sample and its two halves must match. The number shown is a similarity score, not a probability.
4. Optionally enable forwarding and enter a trusted HTTPS endpoint and its bearer token. The app sends a matching clip to that endpoint and displays the returned answer. You can also enable spoken replies if an offline English voice is available. The reference relay in this project uses a separately configured OpenAI API account; this is not your Dora session, and OpenAI API billing may apply.

Use Delete enrolled voice to remove the stored template. Android real-device testing and accuracy calibration are still required; background voices and recordings can fool the gate. Never use it to protect private data, payments, accounts, or tool actions.

## Build

The source release omits large, checksum-pinned dependencies and signing material. Use JDK 17 or newer, Android SDK platform 35, build-tools 35.0.0, Kotlin stdlib 2.0.21, and the dependencies fetched by `build-apk.sh`. Set ANDROID_JAR, BUILD_TOOLS, KOTLIN_STDLIB, APK_KEYSTORE and APK_STORE_PASS as documented at the top of the script. Build with `./build-apk.sh`. A newly generated signing key will not update an APK signed by a different key.

Host checks:
```sh
javac -d /tmp/voice-gate-test app/src/main/java/com/abhinav/voicegate/Gate.java tests/GateTest.java
java -cp /tmp/voice-gate-test com.abhinav.voicegate.GateTest
python3 -m unittest discover -s relay -p 'test_*.py'
```

See [SPEC.md](SPEC.md) for acceptance criteria and limitations. See [relay/README.md](relay/README.md) for optional forwarding.
