package com.automateandroid.brain

/**
 * Stops a command from going online when it seems to hold banking, UPI, password or patient details.
 * It works on words and numbers only, so it cannot recognise every private detail.
 */
object SensitiveCheck {
    private val words = Regex(
        """\b(?:otps?|one[\s-]?time\s+(?:pass\w*|codes?|pins?)|verification\s+codes?|pass\s?(?:words?|codes?|phrases?)|m?pins?|cvv|cvc|""" +
            """upi|bhim|g\s?pay|google\s+pay|phone\s?pe|paytm|net\s?banking|bank\w*|ifsc|atm|aadhaa?r|pan\s+(?:card|number|no)|""" +
            """(?:credit|debit)\s+cards?|(?:card|account|a/c)\s+(?:numbers?|no)|cards?\s+details?|""" +
            """patients?|diagnos\w+|prescriptions?|medical\s+records?)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val upiAddress = Regex("""\S@\S""")

    // Four digits can already be a PIN. Years are common in ordinary commands, so they may pass.
    private val digits = Regex("""\p{Nd}+(?:[\s-]\p{Nd}+)*""")
    private val year = Regex("""(?:19|20)\d\d""")
    private val spokenDigits =
        Regex("""\b(?:(?:zero|oh|one|two|three|four|five|six|seven|eight|nine|double|triple)\b[\s,-]*){4,}""", RegexOption.IGNORE_CASE)

    /** For what stays on the phone: only words that name a secret, since a room or a shelf can have a number. */
    fun namesSecret(text: String): Boolean = words.containsMatchIn(text) || upiAddress.containsMatchIn(text)

    fun isSensitive(text: String): Boolean =
        words.containsMatchIn(text) || upiAddress.containsMatchIn(text) || spokenDigits.containsMatchIn(text) ||
            digits.findAll(text).any { isLongNumber(it.value) }

    private fun isLongNumber(run: String): Boolean {
        val groups = run.split(Regex("""[\s-]""")).filterNot(year::matches)
        return groups.any { it.length >= 4 } || groups.sumOf { it.length } >= 6
    }
}
