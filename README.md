# Automateandroid

A personal Android home screen (Android 12 and later) that will take typed and spoken commands, with Claude as the brain.

Working now: home screen, app list and app search. The app asks for no permissions.

## Parts

- `app`: the interface, meaning the screens you see.
- `phone-control`: everything that touches the phone, behind the `PhoneControl` interface.
- `brain` (next step): works out what a command means.

## Build

Needs JDK 21 and the Android SDK.

    ./gradlew testDebugUnitTest lintDebug assembleDebug

For an installable release, pass a signing file kept outside this repository:

    ./gradlew assembleRelease -PsigningProperties=/path/to/signing.properties
