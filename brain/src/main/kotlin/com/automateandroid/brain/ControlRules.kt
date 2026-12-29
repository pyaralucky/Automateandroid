package com.automateandroid.brain

/** Understands "timer for 10 minutes", "torch on", "volume to half", "pause the music" and the like. */
internal object ControlRules {
    private val numbers = listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    ).withIndex().associate { (index, word) -> word to index + 1 } +
        mapOf("fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty five" to 45, "fifty" to 50, "sixty" to 60, "ninety" to 90)
    private val number = """\d{1,4}|${numbers.keys.sortedByDescending { it.length }.joinToString("|") { it.replace(" ", "[\\s-]") }}"""

    private const val SWITCH = """(?:turn|switch|put)"""

    private val timerFirst = rule("""(?:(?:set|start|create|put|begin)\s+)?(?:an?\s+|the\s+)?(?:timer|count\s?down)\s+(?:for\s+|of\s+|from\s+)?(.+)""")
    private val timerLast = rule("""(?:(?:set|start|create|put|begin)\s+)?(.+?)[\s-]+timer""")
    private val timers = rule("""(?:set|start|create|show|open|check|cancel|stop|delete)(?:\s+me)?(?:\s+(?:an?|the|my))?\s+timers?""")
    private val duration = rule("""(half\s+an|an?|$number)(\s+and\s+a\s+half)?[\s-]*(hour|hr|minute|min|second|sec)s?\b(\s+and\s+a\s+half\b)?""")
    private val article = rule("""^an?\s+(?=(?:half|$number)\b)""")
    private val between = rule("""[\s,]*(?:and\s+)?""")

    private const val LIGHT = """(?:the\s+|my\s+)?(?:torch(?:\s?light)?|flash\s?light|flash)"""
    private val torchLast = rule("""(?:$SWITCH\s+)?(on|off)\s+$LIGHT|(open|start|enable|close|stop|disable)\s+$LIGHT""")
    private val torchFirst = rule("""(?:$SWITCH\s+)?$LIGHT\s+(on|off)""")

    private const val NOUN = """(?:the\s+|my\s+)?(?:screen\s+|phone\s+|media\s+|music\s+)?(volume|sound|brightness)"""
    private const val UP = """up|higher|louder|brighter"""
    private const val DOWN = """down|lower|quieter|softer|dimmer"""
    private const val MORE = """increase|raise|boost|$SWITCH\s+up"""
    private const val LESS = """decrease|reduce|lower|dim|$SWITCH\s+down"""
    private const val FULL = """full|max|maximum|highest"""
    private const val NONE = """zero|min|minimum|lowest"""
    private val levelLast = rule(
        """(?:(?:set|make|change|$MORE|$LESS|$SWITCH)\s+)?$NOUN\s+(?:(?:to|at)\s+)?(?:the\s+)?(\d{1,3}|half|quarter|$FULL|$NONE|$UP|$DOWN)\s*(?:%|percent|per\s+cent)?""",
    )
    private val levelFirst = rule("""(?:set\s+)?($FULL|half|$MORE|$LESS)\s+$NOUN""")
    private val levelAlone = rule("""(?:(?:turn|make)\s+it\s+)?(louder|quieter|softer|brighter|dimmer)|turn\s+it\s+(up|down)""")
    private val mute = rule("""(un)?mute(?:\s+(?:it|(?:the\s+|my\s+)?(?:phone|sound|volume|music|media)))?""")

    private const val SONG = """(?:(?:the|this|my|some)\s+)?(?:music|songs?|videos?|tracks?|audio|playback|podcast)"""
    private const val ONE = """(?:song|track|video|one|episode)"""
    private val pause = rule("""pause(?:\s+(?:it|$SONG))?|stop\s+(?:playing|$SONG)(?:\s+$SONG)?""")
    private val resume = rule("""(?:resume|unpause)(?:\s+(?:it|playing|$SONG))?|continue\s+(?:playing|$SONG)|play(?:\s+(?:it|$SONG))?""")
    private val next = rule("""(?:(?:play|go\s+to)\s+)?(?:the\s+)?next\s+$ONE|skip(?:\s+(?:it|this|$SONG|(?:this|the)\s+$ONE))?""")
    private val previous = rule("""(?:(?:play|go(?:\s+back)?\s+to)\s+)?(?:the\s+)?(?:previous|last)\s+$ONE|go\s+back\s+(?:a|one)\s+$ONE""")
    private val play = rule(
        """play\s+(.+?)(?:\s+(?:on|in|using|from)\s+(spotify|you\s?tube(?:\s+music)?|gaana|jio\s?saavn|saavn|wynk(?:\s+music)?|amazon\s+music|apple\s+music|vlc))?""",
    )

    private val battery = rule(
        """(?:(?:how\s+much|what['’]?s|what\s+is|check|show|tell\s+me)\s+)?(?:the\s+|my\s+)?(?:phone['’]?s?\s+)?(?:battery|charge)""" +
            """(?:\s+(?:level|percentage|percent|status|life))?(?:\s+(?:is\s+left|is\s+there|left|remaining|do\s+i\s+have(?:\s+left)?|does\s+(?:my|the)\s+phone\s+have))?""" +
            """|is\s+(?:my|the)\s+phone\s+charging""",
    )

    private val screenshot = rule(
        """(?:(?:take|get|grab|capture|make|save)\s+)?(?:an?\s+|the\s+)?screen\s?shot(?:\s+(?:of\s+)?(?:this|it|(?:the|this|my)\s+(?:screen|page|app)))?|(?:capture|save)\s+(?:the|this|my)\s+screen""",
    )

    private const val PAGE = """(?:the\s+|my\s+)?(wi[\s-]?fi|blue\s?tooth|do\s+not\s+disturb|dnd)"""
    private val page = rule("""(?:$SWITCH\s+)?(?:on|off)\s+$PAGE|(?:$SWITCH\s+)?$PAGE\s+(?:on|off)|(?:open|show|enable|disable)\s+$PAGE(?:\s+settings)?|$PAGE\s+settings""")

    fun understand(words: String): Control? {
        val text = words.trim().replace(Regex("""\s+"""), " ")
        return timer(text) ?: torch(text) ?: level(text) ?: music(text) ?: when {
            battery.matches(text) -> Battery
            screenshot.matches(text) -> TakeScreenshot
            else -> page.matchEntire(text)?.let { ShowSetting(pageNamed(it.firstGroup())) }
        }
    }

    private fun timer(text: String): Control? {
        if (timers.matches(text)) return ShowTimers
        val length = (timerFirst.matchEntire(text) ?: timerLast.matchEntire(text) ?: return null).groupValues[1]
        return seconds(length.replace(article, ""))?.takeIf { it in 1..24 * 60 * 60 }?.let(::StartTimer)
    }

    /** "1 hour 30 minutes", "an hour and a half". Null unless all of [text] is a length of time. */
    private fun seconds(text: String): Int? {
        var total = 0.0
        var at = 0
        while (at < text.length) {
            val part = duration.matchAt(text, at) ?: return null
            val (amount, halfBefore, unit, halfAfter) = part.destructured
            val count = when {
                amount.startsWith("half", ignoreCase = true) -> 0.5
                amount.equals("a", ignoreCase = true) || amount.equals("an", ignoreCase = true) -> 1.0
                else -> (amount.toIntOrNull() ?: numbers.getValue(amount.lowercase().replace('-', ' '))).toDouble()
            } + if (halfBefore.isEmpty() && halfAfter.isEmpty()) 0.0 else 0.5
            total += count * when (unit.lowercase().first()) {
                'h' -> 60 * 60
                'm' -> 60
                else -> 1
            }
            at = part.range.last + 1
            if (at < text.length) at = between.matchAt(text, at)!!.range.last + 1
        }
        return total.toInt()
    }

    private fun torch(text: String): Torch? {
        val word = (torchLast.matchEntire(text) ?: torchFirst.matchEntire(text) ?: return null).firstGroup()
        return Torch(word in listOf("on", "open", "start", "enable"))
    }

    private fun level(text: String): Control? {
        mute.matchEntire(text)?.let { return Mute(on = it.groupValues[1].isEmpty()) }
        levelAlone.matchEntire(text)?.let {
            val word = it.firstGroup()
            val level = if (word in listOf("up", "louder", "brighter")) Level.Up else Level.Down
            return if (word == "brighter" || word == "dimmer") Brightness(level) else Volume(level)
        }
        val (noun, word) = levelLast.matchEntire(text)?.run { groupValues[1] to groupValues[2] }
            ?: levelFirst.matchEntire(text)?.run { groupValues[2] to groupValues[1] }
            ?: return null
        val level = levelNamed(word.lowercase()) ?: return null
        return if (noun.equals("brightness", ignoreCase = true)) Brightness(level) else Volume(level)
    }

    private fun levelNamed(word: String): Level? = when {
        word.first().isDigit() -> word.toInt().takeIf { it <= 100 }?.let(Level::To)
        word == "half" -> Level.To(50)
        word == "quarter" -> Level.To(25)
        rule(FULL).matches(word) -> Level.To(100)
        rule(NONE).matches(word) -> Level.To(0)
        rule("$UP|$MORE").matches(word) -> Level.Up
        else -> Level.Down
    }

    private fun music(text: String): Control? = when {
        pause.matches(text) -> Music(MusicKey.Pause)
        resume.matches(text) -> Music(MusicKey.Play)
        next.matches(text) -> Music(MusicKey.Next)
        previous.matches(text) -> Music(MusicKey.Previous)
        else -> play.matchEntire(text)?.let { Play(it.groupValues[1], it.groupValues[2]) }
    }

    private fun pageNamed(word: String) = when (word.first()) {
        'w' -> SettingsPage.Wifi
        'b' -> SettingsPage.Bluetooth
        else -> SettingsPage.DoNotDisturb
    }

    private fun MatchResult.firstGroup() = groupValues.drop(1).first { it.isNotEmpty() }.lowercase()

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
