# ScreenScope

> **Disclaimer:** ScreenScope is a vibe-coded personal project I built around my own needs and workflow. It uses a hybrid approach to privacy: I keep sensitive work on-device and offline, and use online tools like Google Lens only for content I consider safe to share. ScreenScope does not decide what is sensitive or redact it for you.

ScreenScope is an Android assistant that lets you work with what's already on your screen. Invoke it with the Android assistant gesture, then select text or circle an area to copy, listen, translate, search, or scan a QR code without leaving the app you're looking at. It does not require Google Play Services, root, or an accessibility service.

## Features

- **Text:** Recognize text on-device and display it over the original screenshot with adaptive contrast. Long-press and drag to select words, or circle an area to narrow the selection. **Find on screen** highlights matches. ScreenScope detects email addresses, phone numbers, one-time codes, and web links so you can copy a value or preview a link before opening it.
- **Read aloud:** Listen to the selected text, the text in the crop, or the whole screenshot using an offline Android text-to-speech voice. The player has play/pause, a seek bar, and adjustable speed.
- **Translate:** Overlay translations on the original text, choose or detect the source language, and swap languages. The default engine runs on-device after its language models are downloaded. A LibreTranslate server is optional.
- **Search:** Search recognized text with your preferred search engine, or search a selected image crop with Google Lens. Results appear in a sheet inside ScreenScope. External result links open in your default browser. You can also share the crop through the Android Sharesheet.
- **QR:** Scan locally from the screenshot, camera, or gallery. Preview URLs and Wi-Fi network details before opening or connecting, or inspect the raw QR data.

## What stays on the device

OCR, recognition of email addresses, phone numbers, OTPs, and links, QR decoding, and offline read-aloud run locally. The default translation engine processes text locally once its models are installed.

Online features use the data needed for the action you choose:

| Action | What leaves the device |
| --- | --- |
| Google Lens | The crop you choose to search is sent to Google. |
| Web text search | The recognized text from the current screenshot or crop is sent to your selected search engine. |
| LibreTranslate | If you select this engine, recognized text is sent to your configured server. The screenshot is not sent. |
| Share a crop | The crop goes to the app you select in the Android Sharesheet. |

Use the offline features for private content. Before searching or sharing, check the selection, especially if the screen contains a verification code, private message, or account details.

## Privacy roadmap

I plan to replace Google Lens with a more privacy-preserving image search option, ideally one that runs on-device where practical. If online image search is still needed, I want to explore ways to minimize or anonymize what leaves the device. Neither change is implemented yet. I'm open to suggestions for alternative providers, local tools, or other approaches.

## Build the APK

Install JDK 21, Gradle 9.3.1, and the Android SDK Command-line Tools. Set `JAVA_HOME` and `ANDROID_HOME` to your JDK and SDK directories, and make `gradle` and `sdkmanager` available on your `PATH`.

From the repository root:

```sh
sdkmanager "platforms;android-37" "build-tools;37.0.0" "platform-tools"
sdkmanager --licenses
gradle :app:assembleDebug
```

The build produces an ARM64 debug APK at `app/build/outputs/apk/debug/app-debug.apk`. To install it on a connected device with USB debugging enabled:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open ScreenScope, tap **Default assistant**, and select **ScreenScope** in Android settings. Enable **Use screen and app data** so Android can provide the screenshot. Protected screens cannot be captured.

## License

ScreenScope's original code is available under the [PolyForm Noncommercial License 1.0.0](LICENSE). Commercial use is not licensed. Third-party dependencies retain their own licenses.
