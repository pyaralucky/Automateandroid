package com.automateandroid.phone

import java.text.Normalizer

private val accents = Regex("\\p{InCombiningDiacriticalMarks}+")

/** Lower case and without accents, for comparing names. */
fun String.simplified(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(accents, "").lowercase()
