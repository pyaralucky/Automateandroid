# Jarvis

A personal Android home screen (Android 12 and later) that will take typed and spoken commands, with Claude as the brain.

Working now: home screen, app list, app search, and typed "call [name]", which works offline and always asks before calling. It asks for contacts and phone access the first time you use a call command.

## Parts

- `app`: the interface, meaning the screens you see.
- `phone-control`: everything that touches the phone, behind the `PhoneControl` interface.
- `brain`: works out what a command means. It has no access to the phone.

## Build

Needs JDK 21 and the Android SDK.

    ./gradlew :brain:test testDebugUnitTest lintDebug assembleDebug

For an installable release, pass a signing file kept outside this repository:

    ./gradlew assembleRelease -PsigningProperties=/path/to/signing.properties
