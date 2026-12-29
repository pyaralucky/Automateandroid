package com.automateandroid.home

import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.simplified
import com.automateandroid.phone.soundDistance

/**
 * The apps meant by "open [name]". One app when the name fits it exactly, however it is spaced, as
 * speech may write "you tube". Otherwise everything a search finds.
 */
fun appsNamed(apps: List<InstalledApp>, name: String): List<InstalledApp> {
    val wanted = name.lettersOnly()
    if (wanted.isEmpty()) return emptyList()
    apps.find { it.label.lettersOnly() == wanted }?.let { return listOf(it) }
    searchApps(apps, name).ifEmpty { null }?.let { return it }
    // "Google Maps" is only called "Maps" on the phone.
    return apps.filter { "google" + it.label.lettersOnly() == wanted }
}

/** Where music plays when the user names no app. Null leaves the choice to the phone. */
fun usualMusicApp(apps: List<InstalledApp>, blocked: BlockedApps): InstalledApp? =
    apps.find { it.packageName == "com.spotify.music" && it !in blocked }

/** The app that sounds most like [name], for when none matches. Only a guess, so do not open it. */
fun similarApp(apps: List<InstalledApp>, name: String): InstalledApp? =
    apps.mapNotNull { app -> soundDistance(name, app.label)?.let { app to it } }.minByOrNull { it.second }?.first

private fun String.lettersOnly() = simplified().filter(Char::isLetterOrDigit)

/** Apps whose name contains [query]. Names with a word starting with it come first. */
fun searchApps(apps: List<InstalledApp>, query: String): List<InstalledApp> {
    val wanted = query.trim().simplified()
    if (wanted.isEmpty()) return apps
    val (wordStart, elsewhere) = apps
        .filter { wanted in it.label.simplified() }
        .partition { " $wanted" in " " + it.label.simplified() }
    return wordStart + elsewhere
}
