# Jarvis

A personal Android home screen (Android 12 and later) that will take typed and spoken commands, with Claude as the brain.

Working now: home screen, app list, app search, and commands, typed or spoken, that are understood offline: "call [name]", "text [name] saying ...", "WhatsApp [name] saying ...", "open [app]", "alarm at 6:30" and "navigate to [place]". Calls always ask first. Messages open in your messages app or WhatsApp already filled in, and you tap send. Commands never open bank, payment or password apps, and that blocked list can be edited. It uses the phone's offline speech service, and asks before using an online one. Contacts, phone and microphone access are asked for the first time each is needed.

## Parts

- `app`: the interface, meaning the screens you see.
- `phone-control`: everything that touches the phone, behind the `PhoneControl` interface.
- `brain`: works out what a command means. It has no access to the phone.

## Build

Needs JDK 21 and the Android SDK.

    ./gradlew :brain:test testDebugUnitTest lintDebug assembleDebug

For an installable release, pass a signing file kept outside this repository:

    ./gradlew assembleRelease -PsigningProperties=/path/to/signing.properties
