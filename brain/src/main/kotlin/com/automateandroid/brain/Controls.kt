package com.automateandroid.brain

/** Something the phone does by itself, at once. Nothing here reaches another person. */
sealed interface Control : Command

data class StartTimer(val seconds: Int) : Control

/** The clock app's own list, where a timer can be set or stopped. */
data object ShowTimers : Control

data class Torch(val on: Boolean) : Control

data class Volume(val level: Level) : Control

data class Mute(val on: Boolean) : Control

data class Brightness(val level: Level) : Control

data class Music(val key: MusicKey) : Control

/** [app] is empty when the user did not name one. */
data class Play(val what: String, val app: String = "") : Control

data object Battery : Control

/** Of the app that was open when the user called up the assistant. */
data object TakeScreenshot : Control

/** For what Android lets only the user switch. */
data class ShowSetting(val page: SettingsPage) : Control

sealed interface Level {
    /** From 0 to 100. */
    data class To(val percent: Int) : Level
    data object Up : Level
    data object Down : Level
}

enum class MusicKey { Play, Pause, Next, Previous }

enum class SettingsPage { Wifi, Bluetooth, DoNotDisturb }
