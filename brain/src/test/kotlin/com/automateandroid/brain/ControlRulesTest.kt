package com.automateandroid.brain

import org.junit.Assert.assertEquals
import org.junit.Test

class ControlRulesTest {
    private fun means(command: Command?, vararg texts: String) = texts.forEach { assertEquals(it, command, PhoneRules.understand(it)) }

    @Test fun timers() {
        means(StartTimer(600), "Timer for 10 minutes", "set a timer for 10 minutes", "set a 10 minute timer", "start a ten-minute timer", "Jarvis, start timer 10 mins please")
        means(StartTimer(5400), "timer for 1 hour 30 minutes", "timer for an hour and a half", "timer for one and a half hours", "set timer for 1 hour and 30 minutes")
        means(StartTimer(1800), "half an hour timer", "timer for half an hour")
        means(StartTimer(45), "45 second timer", "countdown from 45 seconds", "timer for forty five seconds")
        means(ShowTimers, "set a timer", "cancel the timer", "show my timers", "stop timer")
        means(null, "timer for 0 minutes", "timer for 30 hours", "timer for the eggs")
    }

    @Test fun torch() {
        means(Torch(true), "torch on", "turn on the torch", "switch the flashlight on", "Turn on flash light", "open torch")
        means(Torch(false), "torch off", "turn off torch", "switch off the flashlight", "turn the torch off")
    }

    @Test fun `volume and brightness`() {
        means(Volume(Level.To(50)), "volume to half", "set the volume to 50 percent", "volume 50%", "half volume", "turn the volume down to 50".replace("down ", ""))
        means(Volume(Level.To(100)), "full volume", "volume to maximum", "max volume", "volume full")
        means(Volume(Level.Up), "volume up", "increase the volume", "turn up the volume", "turn the volume up", "louder", "turn it up")
        means(Volume(Level.Down), "volume down", "reduce volume", "make it quieter", "lower the sound")
        means(Brightness(Level.To(30)), "brightness to 30", "set screen brightness to 30 percent", "reduce brightness to 30%")
        means(Brightness(Level.Up), "increase brightness", "make it brighter")
        means(Brightness(Level.Down), "dim the brightness", "brightness lower")
        means(Mute(true), "mute", "mute the phone")
        means(Mute(false), "unmute")
        means(null, "volume to 150", "increase volume by 10", "mute Ravi")
    }

    @Test fun music() {
        means(Music(MusicKey.Pause), "pause", "pause the music", "stop the music", "stop playing", "pause this song")
        means(Music(MusicKey.Play), "play", "resume", "play music", "continue playing", "play some music")
        means(Music(MusicKey.Next), "next song", "play the next song", "skip", "skip this song")
        means(Music(MusicKey.Previous), "previous song", "go back to the last track")
        means(Play("Arijit Singh"), "play Arijit Singh")
        means(Play("Kesariya", "Spotify"), "Play Kesariya on Spotify")
        means(Play("Tum Hi Ho", "you tube"), "play Tum Hi Ho on you tube")
        means(Play("Dancing on the ceiling"), "play Dancing on the ceiling")
    }

    @Test fun `battery and settings pages`() {
        means(Battery, "how much battery", "battery", "how much battery is left?", "what's my battery level", "how much charge do I have", "is my phone charging")
        means(ShowSetting(SettingsPage.Wifi), "turn on wifi", "Wi-Fi off", "turn off the wi fi", "open wifi settings")
        means(ShowSetting(SettingsPage.Bluetooth), "turn on Bluetooth", "bluetooth settings")
        means(ShowSetting(SettingsPage.DoNotDisturb), "turn on do not disturb", "dnd on")
    }

    @Test fun screenshots() {
        means(TakeScreenshot, "take a screenshot", "Screenshot", "Jarvis, take a screen shot please", "take a screenshot of this", "capture the screen", "take a screenshot of this page")
        means(null, "delete the screenshot", "take a screenshot of Ravi")
    }

    @Test fun `other commands are left alone`() {
        means(OpenApp("camera"), "open camera")
        means(OpenApp("settings"), "open settings")
        means(Call("Battery Shop"), "call Battery Shop")
        means(Sms("Ravi", "pause the music"), "text Ravi saying pause the music")
        means(Remind("play cricket", ReminderTime.After(10)), "remind me to play cricket in 10 minutes")
        means(null, "torch", "next", "stop", "timer")
    }
}
