package com.automateandroid.home

import com.automateandroid.phone.InstalledApp
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSearchTest {
    private val apps = listOf("Calendar", "Google Maps", "Pokémon", "Snapseed", "WhatsApp").map(::app)

    private fun search(query: String) = searchApps(apps, query).map { it.label }

    @Test fun `a blank search shows every app`() = assertEquals(apps.map { it.label }, search("  "))

    @Test fun `capital letters and outer spaces do not matter`() = assertEquals(listOf("WhatsApp"), search(" whats "))

    @Test fun `any word in the name matches`() = assertEquals(listOf("Google Maps"), search("maps"))

    @Test fun `accents do not matter`() = assertEquals(listOf("Pokémon"), search("pokemon"))

    @Test fun `word starts come before matches inside a word`() {
        val list = listOf("Snapchat", "Naps").map(::app)
        assertEquals(listOf("Naps", "Snapchat"), searchApps(list, "nap").map { it.label })
    }

    @Test fun `no match gives an empty list`() = assertEquals(emptyList<String>(), search("zzz"))
}

internal fun app(label: String) = InstalledApp(label, "test.$label", "Main", 0)
