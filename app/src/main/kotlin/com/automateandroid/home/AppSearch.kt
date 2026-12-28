package com.automateandroid.home

import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.simplified

/** Apps whose name contains [query]. Names with a word starting with it come first. */
fun searchApps(apps: List<InstalledApp>, query: String): List<InstalledApp> {
    val wanted = query.trim().simplified()
    if (wanted.isEmpty()) return apps
    val (wordStart, elsewhere) = apps
        .filter { wanted in it.label.simplified() }
        .partition { " $wanted" in " " + it.label.simplified() }
    return wordStart + elsewhere
}
