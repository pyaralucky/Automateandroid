package com.automateandroid.home

import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.automateandroid.R
import com.automateandroid.action.People
import com.automateandroid.action.PeopleCard
import com.automateandroid.action.Places
import com.automateandroid.action.PlacesCard
import com.automateandroid.action.Playlists
import com.automateandroid.action.PlaylistsCard
import com.automateandroid.action.ReadyMessages
import com.automateandroid.action.ReadyMessagesCard
import com.automateandroid.action.SimCard
import com.automateandroid.action.rememberPersonActions
import com.automateandroid.backup.BackupCard
import com.automateandroid.brain.Agenda
import com.automateandroid.brain.Call
import com.automateandroid.brain.CarMode
import com.automateandroid.brain.Command
import com.automateandroid.brain.Control
import com.automateandroid.brain.DailyCommand
import com.automateandroid.brain.Emergency
import com.automateandroid.brain.Forget
import com.automateandroid.brain.ListName
import com.automateandroid.brain.MessageCommand
import com.automateandroid.brain.Navigate
import com.automateandroid.brain.OpenApp
import com.automateandroid.brain.Period
import com.automateandroid.brain.PersonCommand
import com.automateandroid.brain.PhoneRules
import com.automateandroid.brain.Play
import com.automateandroid.brain.Recall
import com.automateandroid.brain.Remember
import com.automateandroid.brain.Remind
import com.automateandroid.brain.ReminderTime
import com.automateandroid.brain.SetAlarm
import com.automateandroid.brain.ShowList
import com.automateandroid.brain.ShowNotes
import com.automateandroid.brain.ShowSpending
import com.automateandroid.brain.Sms
import com.automateandroid.brain.WhatsApp
import com.automateandroid.car.CarCard
import com.automateandroid.car.CarScreen
import com.automateandroid.claude.ClaudeSettings
import com.automateandroid.claude.ClaudeSettingsCard
import com.automateandroid.claude.rememberClaude
import com.automateandroid.control.label
import com.automateandroid.control.rememberControls
import com.automateandroid.daily.label
import com.automateandroid.daily.rememberDaily
import com.automateandroid.emergency.EmergencyScreen
import com.automateandroid.look.Glass
import com.automateandroid.look.ScreenPadding
import com.automateandroid.look.WideButton
import com.automateandroid.look.backdrop
import com.automateandroid.message.rememberBetterMessages
import com.automateandroid.note.FoundNotesCard
import com.automateandroid.note.Notes
import com.automateandroid.note.NotesCard
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.MediaKey
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.Speaker
import com.automateandroid.phone.SpeechInput
import com.automateandroid.phone.isMusicLink
import com.automateandroid.plan.Bills
import com.automateandroid.plan.BillsCard
import com.automateandroid.plan.Birthdays
import com.automateandroid.plan.BirthdaysCard
import com.automateandroid.plan.Routines
import com.automateandroid.plan.RoutinesCard
import com.automateandroid.plan.day
import com.automateandroid.plan.dayAndTime
import com.automateandroid.plan.rememberPlans
import com.automateandroid.plan.repeat
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.StoredVoiceSettings
import com.automateandroid.voice.Lessons
import com.automateandroid.voice.LessonsCard
import com.automateandroid.voice.TeachCard
import com.automateandroid.voice.Teaching
import com.automateandroid.voice.VoiceSettingsCard
import com.automateandroid.voice.rememberListener
import com.automateandroid.voice.rememberTalk
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date

private const val MOST_CHOICES = 5

/** A tap on a button of the reminder [id]. Each tap is a new one, also for the same command. */
class ReminderRequest(val id: Long, val command: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    phone: PhoneControl,
    speech: SpeechInput,
    claude: ClaudeSettings,
    homePresses: Int,
    listenRequests: Int = 0,
    speaker: Speaker = Speaker.Silent,
    fromReminder: ReminderRequest? = null,
    onRestored: () -> Unit = {},
    carRequests: Int = 0,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val list = rememberLazyListState()
    // Null until the first list has loaded, so "no app matches" never flashes up.
    val apps by remember(phone) { phone.installedApps() }.collectAsStateWithLifecycle(initialValue = null)
    var query by rememberSaveable { mutableStateOf("") }
    var isHome by remember { mutableStateOf(phone.isDefaultHome()) }
    val command = remember(query) { PhoneRules.understand(query) }
    val blocked = remember { BlockedApps(context) }
    val recent = remember { RecentCommands(context) }
    val use = remember { AppUse(context) }
    val heardApps = remember { HeardApps(context) }
    var choosingApp by remember { mutableStateOf<AppChoice?>(null) }
    var showingApps by rememberSaveable { mutableStateOf(false) }
    var showingSettings by remember { mutableStateOf(false) }
    var plansChanged by remember { mutableIntStateOf(0) }
    var showingShortcuts by remember { mutableStateOf(false) }
    var showingRecent by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<InstalledApp?>(null) }
    var editingBlocked by remember { mutableStateOf(false) }
    val voice = remember { StoredVoiceSettings(context) }
    var settingUpVoice by remember { mutableStateOf(false) }
    var settingUpClaude by remember { mutableStateOf(false) }
    // What to ask Claude if no contact matches. Null when the command came from Claude.
    var spokenWords by remember { mutableStateOf<String?>(null) }
    var wordBetter by remember { mutableStateOf<((PhoneEntry, MessageCommand) -> Unit)?>(null) }
    var askAgain by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val lessons = remember { Lessons(context) }
    var teaching by remember { mutableStateOf<Teaching?>(null) }
    var backingUp by remember { mutableStateOf(false) }
    var showingLessons by remember { mutableStateOf(false) }
    val talk = rememberTalk(speech, speaker, voice, lessons::correct)
    val people = remember { People(context) }
    var editingPeople by remember { mutableStateOf(false) }
    val places = remember { Places(context) }
    var editingPlaces by remember { mutableStateOf(false) }
    val birthdays = remember { Birthdays(context) }
    var editingBirthdays by remember { mutableStateOf(false) }
    val routines = remember { Routines(context) }
    var editingRoutines by remember { mutableStateOf(false) }
    val bills = remember { Bills(context) }
    var editingBills by remember { mutableStateOf(false) }
    val playlists = remember { Playlists(context) }
    var editingPlaylists by remember { mutableStateOf(false) }
    val notes = remember { Notes(context) }
    var editingNotes by remember { mutableStateOf(false) }
    var foundNotes by remember { mutableStateOf(emptyList<String>()) }
    var inEmergency by remember { mutableStateOf(false) }
    var choosingSim by remember { mutableStateOf(false) }
    var settingUpCar by remember { mutableStateOf(false) }
    var inCar by rememberSaveable { mutableStateOf(false) }
    // Car mode that the car started ends with it.
    var startedByCar by rememberSaveable { mutableStateOf(false) }
    val ready = remember { ReadyMessages(context) }
    var editingReady by remember { mutableStateOf(false) }
    val act = rememberPersonActions(
        phone,
        people,
        ready,
        talk,
        homePresses,
        onAskClaude = spokenWords?.takeIf { claude.hasKey }?.let { words -> { askAgain?.invoke(words) } },
        onPolish = { entry, command -> wordBetter?.invoke(entry, command) },
        onGuessPicked = { heard, name -> if (talk.wasSpoken) lessons.add(heard, name) },
    )
    val plans = rememberPlans(
        phone,
        talk,
        homePresses,
        onAskClaude = spokenWords?.takeIf { claude.hasKey }?.let { words -> { askAgain?.invoke(words) } },
        onChanged = { plansChanged++ },
    )
    /** Shows [message], and says it after a spoken command. */
    fun tell(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        talk.say(message)
    }

    val daily = rememberDaily(
        phone,
        people,
        talk,
        homePresses,
        onCall = act.confirmCall,
        onWater = {
            routines.setWater(it, context.getString(R.string.water))
            plans.setRoutines(routines.all)
            tell(it.label(context))
        },
        onBill = {
            if (bills.add(it.name, it.day)) {
                plans.setBills(bills.all)
                tell(it.label(context))
            } else {
                tell(context.getString(R.string.note_refused))
            }
        },
    )
    val shown = remember(apps, query) { apps?.let { searchApps(it, query) } }

    fun clearSearch() {
        query = ""
        showingApps = false
        focus.clearFocus()
    }

    fun open(app: InstalledApp) {
        if (phone.open(app)) {
            use.opened(app)
            clearSearch()
        } else {
            Toast.makeText(context, context.getString(R.string.cannot_open, app.label), Toast.LENGTH_SHORT).show()
        }
    }

    fun openUnlessBlocked(app: InstalledApp) {
        if (app in blocked) refused = app else open(app)
    }

    /** [names] are ways the app's name could have been heard, best first. */
    fun openByCommand(names: List<String>) {
        val found = names.firstNotNullOfOrNull { appsNamed(apps.orEmpty(), it).ifEmpty { null } }
        // Typed names are what the user meant, but speech mixes up names that sound the same.
        val heardAs = if (talk.wasSpoken) appsHeardAs(apps.orEmpty(), names) else emptyList()
        val fitting = if (heardAs.isEmpty()) emptyList() else (found.orEmpty() + heardAs).distinct()
        val chosenBefore = if (talk.wasSpoken) heardApps.find(names.first(), apps.orEmpty()) else null
        when {
            chosenBefore != null -> openUnlessBlocked(chosenBefore)
            fitting.size > 1 && (found == null || found.size == 1 || !found.containsAll(heardAs)) -> {
                choosingApp = AppChoice(names.first(), fitting.take(MOST_CHOICES))
                talk.say(context.getString(R.string.which_app_spoken, fitting.take(MOST_CHOICES).joinToString(context.getString(R.string.spoken_or)) { it.label }))
            }
            found == null && fitting.size == 1 -> openUnlessBlocked(fitting.single())
            // The search then shows the apps to pick from, or says that there are none.
            found == null -> {
                val similar = names.firstNotNullOfOrNull { similarApp(apps.orEmpty(), it) }
                query = similar?.label ?: names.first()
                if (similar == null) talk.say(context.getString(R.string.no_apps_found, names.first()))
            }
            found.size > 1 -> query = names.first()
            else -> openUnlessBlocked(found.single())
        }
    }

    fun setAlarm(alarm: SetAlarm) {
        val time = alarm.next(LocalTime.now())
        when {
            time == null -> tell(context.getString(R.string.alarm_too_far))
            phone.setAlarm(time.hour, time.minute) -> {
                val clock = DateFormat.getTimeFormat(context).format(Date.from(LocalDate.now().atTime(time).atZone(ZoneId.systemDefault()).toInstant()))
                tell(context.getString(R.string.setting_alarm, clock))
            }
            else -> tell(context.getString(R.string.cannot_set_alarm))
        }
    }

    fun play(spoken: Play) {
        val saved = if (spoken.app.isEmpty()) playlists.find(spoken.what) else null
        if (saved != null && isMusicLink(saved)) {
            if (!phone.openMusicLink(saved)) tell(context.getString(R.string.cannot_play))
            return
        }
        val command = if (saved == null) spoken else Play(saved)
        // "Play Store" and "Play Games" are apps.
        val namesake = apps.orEmpty().find { it.label.equals("play ${command.what}", ignoreCase = true) }
        val app = if (command.app.isEmpty()) usualMusicApp(apps.orEmpty(), blocked) else appsNamed(apps.orEmpty(), command.app).firstOrNull()
        when {
            namesake != null -> openByCommand(listOf(namesake.label))
            app == null && command.app.isNotEmpty() -> tell(context.getString(R.string.no_apps_found, command.app))
            app != null && app in blocked -> refused = app
            !phone.play(command.what, app?.packageName) -> tell(context.getString(R.string.cannot_play))
        }
    }

    val control = rememberControls(
        phone,
        talk,
        homePresses,
        onNoTimers = {
            val end = LocalDateTime.now().plusSeconds(it.toLong())
            plans.remind(Remind(context.getString(R.string.timer_reminder), ReminderTime.Exactly(end)))
        },
        onPlay = ::play,
        onSetUpAssistant = { showingShortcuts = true },
    )

    /** A question no note answers goes to Claude, as any other question would. */
    fun recall(command: Recall, words: String?) {
        val found = notes.find(command.about)
        when {
            found.isNotEmpty() -> {
                foundNotes = found
                talk.say(context.getString(R.string.your_note, found.first()))
            }
            claude.hasKey && words != null -> askAgain?.invoke(words)
            else -> tell(context.getString(R.string.no_note, command.about))
        }
    }

    fun forget(command: Forget) {
        val found = notes.find(command.about)
        when (found.size) {
            0 -> tell(context.getString(R.string.no_note, command.about))
            1 -> {
                notes.forget(found.single())
                tell(context.getString(R.string.note_forgotten, found.single()))
            }
            // The user picks which ones to take out.
            else -> editingNotes = true
        }
    }

    /** [options] are ways one command could have been heard, best first. [words] are the user's own. */
    fun run(options: List<Command>, words: String?) {
        clearSearch()
        spokenWords = words
        when (val best = options.first()) {
            is PersonCommand -> act.start(options.filterIsInstance<PersonCommand>())
            is OpenApp -> openByCommand(options.filterIsInstance<OpenApp>().map { it.name })
            is SetAlarm -> setAlarm(best)
            // A way of hearing it that has a time is better than one without.
            is Remind -> plans.remind(options.filterIsInstance<Remind>().run { firstOrNull { it.at != null } ?: first() })
            is Agenda -> plans.show(best)
            is Control -> control(best)
            is DailyCommand -> daily(best)
            Emergency -> {
                inEmergency = true
                talk.say(context.getString(R.string.emergency_spoken))
            }
            CarMode -> {
                startedByCar = false
                inCar = true
            }
            is Remember -> tell(if (notes.add(best.text)) context.getString(R.string.note_saved, best.text) else context.getString(R.string.note_refused))
            is Recall -> recall(best, words)
            is Forget -> forget(best)
            ShowNotes -> editingNotes = true
            is Navigate -> if (!phone.navigate(places.address(best.place))) tell(context.getString(R.string.cannot_navigate))
        }
    }

    val askClaude = rememberClaude(claude, talk, homePresses, onOpenSettings = { settingUpClaude = true }) {
        recent.changeNewestResult(context.getString(R.string.result_from_claude, it.suggestion(context)))
        run(listOf(it), words = null)
    }
    askAgain = askClaude
    wordBetter = rememberBetterMessages(claude, talk, homePresses, onOpenSettings = { settingUpClaude = true }, onSend = act.message)

    fun runSpoken(options: List<String>, commands: List<Command>) {
        recent.add(RecentCommand(options.first(), spoken = true, options.drop(1).take(3), commands.first().suggestion(context)))
        run(commands, options.first())
    }

    talk.commandIn = { options ->
        options.mapNotNull(PhoneRules::understand).takeIf { it.isNotEmpty() }?.let { { runSpoken(options, it) } }
    }

    val startListening = rememberListener(
        speech,
        voice,
        homePresses,
        onOpenAppInfo = { phone.openOwnAppInfo() },
        onOpenVoiceSettings = { settingUpVoice = true },
        // While practising, what counts is how the phone hears the user by itself.
        correct = { if (teaching == null) lessons.correct(it) else it },
        sentence = teaching?.sentence,
    ) { options ->
        teaching?.let {
            it.heard = options
            return@rememberListener
        }
        talk.commandWasSpoken()
        val commands = options.mapNotNull(PhoneRules::understand)
        val best = options.first()
        // Saying only an app's name shows it, also when the phone wrote another word that sounds the same.
        val name = heardApps.find(best, apps.orEmpty())?.label
            ?: best.takeIf { searchApps(apps.orEmpty(), it).isNotEmpty() }
            ?: appsHeardAs(apps.orEmpty(), options).firstOrNull()?.label
        fun remember(result: String) = recent.add(RecentCommand(best, spoken = true, options.drop(1).take(3), result))
        when {
            commands.isNotEmpty() -> runSpoken(options, commands)
            // Only what the phone cannot place goes to Claude.
            claude.hasKey && name == null -> {
                remember(context.getString(R.string.result_claude))
                query = best
                askClaude(best)
            }
            else -> {
                remember(context.getString(R.string.result_search, name ?: best))
                query = name ?: best
                if (name == null) talk.say(context.getString(R.string.no_apps_found, best))
            }
        }
    }

    fun changeHome() {
        if (!phone.openHomeAppSettings()) Toast.makeText(context, R.string.cannot_open_settings, Toast.LENGTH_SHORT).show()
    }

    fun listen() {
        // Otherwise the microphone would hear Jarvis itself.
        talk.quiet()
        startListening()
    }

    fun runTyped(command: Command) {
        talk.commandWasTyped()
        recent.add(RecentCommand(query.trim(), spoken = false, emptyList(), command.suggestion(context)))
        run(listOf(command), query)
    }

    fun askClaudeTyped() {
        talk.commandWasTyped()
        recent.add(RecentCommand(query.trim(), spoken = false, emptyList(), context.getString(R.string.result_claude)))
        askClaude(query.trim())
    }

    LifecycleResumeEffect(phone) {
        isHome = phone.isDefaultHome()
        if (startedByCar && phone.car()?.connected != true) inCar = false
        onPauseOrDispose {}
    }
    SpokenCard(talk, refused) { talk.say(context.getString(R.string.app_blocked, it.label)) }
    LaunchedEffect(homePresses) {
        refused = null
        editingBlocked = false
        editingPeople = false
        editingPlaces = false
        editingReady = false
        editingBirthdays = false
        editingRoutines = false
        editingBills = false
        editingPlaylists = false
        editingNotes = false
        foundNotes = emptyList()
        inEmergency = false
        settingUpCar = false
        choosingSim = false
        settingUpClaude = false
        settingUpVoice = false
        showingRecent = false
        choosingApp = null
        teaching = null
        showingLessons = false
        backingUp = false
        showingShortcuts = false
        showingSettings = false
        if (homePresses > 0) {
            talk.quiet()
            clearSearch()
        }
    }
    // After the effects of homePresses, which close everything that was open.
    LaunchedEffect(listenRequests) {
        if (listenRequests > 0) {
            // The phone gives the microphone only to an app that is on the screen.
            lifecycle.withResumed { listen() }
        }
    }
    LaunchedEffect(fromReminder) {
        if (fromReminder == null) return@LaunchedEffect
        phone.closeReminder(fromReminder.id)
        // Only calls and messages, which the user still has to confirm or send.
        val command = PhoneRules.understand(fromReminder.command) as? PersonCommand ?: return@LaunchedEffect
        lifecycle.withResumed {
            talk.commandWasTyped()
            run(listOf(command), words = null)
        }
    }
    LaunchedEffect(carRequests) {
        if (carRequests > 0) {
            startedByCar = true
            inCar = true
        }
    }
    LaunchedEffect(homePresses, query) { list.scrollToItem(0) }
    // A home screen has nothing behind it, so back only goes to the ring.
    BackHandler { clearSearch() }

    // First, so that everything else opens over it. A search for the user to pick from is on the home screen itself.
    if (inCar && query.isEmpty() && !showingApps) {
        CarScreen(
            places.all.map { it.name },
            playlists.all.map { it.name },
            onTalk = ::listen,
            onPlace = {
                talk.commandWasTyped()
                run(listOf(Navigate(it)), words = null)
            },
            onPlaylist = {
                talk.commandWasTyped()
                run(listOf(Play(it)), words = null)
            },
            onPlay = { phone.pressMediaKey(MediaKey.Play) },
            onNext = { phone.pressMediaKey(MediaKey.Next) },
            onClose = { inCar = false },
        )
    }
    refused?.let { app ->
        AppBlockedCard(
            app,
            onEdit = {
                refused = null
                editingBlocked = true
            },
            onClose = { refused = null },
        )
    }
    choosingApp?.let { choice ->
        AppChoiceCard(
            choice,
            onChoose = {
                heardApps.remember(choice.heard, it)
                choosingApp = null
                openUnlessBlocked(it)
            },
            onClose = { choosingApp = null },
        )
    }
    if (showingShortcuts) ShortcutCard(phone, onClose = { showingShortcuts = false })
    if (showingRecent) RecentCommandsCard(recent, lessons::add, onClose = { showingRecent = false })
    teaching?.let {
        TeachCard(
            it,
            lessons,
            onSpeak = {
                it.heard = null
                listen()
            },
            onShowLessons = { showingLessons = true },
            onClose = { teaching = null },
        )
    }
    if (showingLessons) LessonsCard(lessons, onClose = { showingLessons = false })
    if (backingUp) BackupCard(phone, onRestored, onClose = { backingUp = false })
    if (settingUpVoice) VoiceSettingsCard(voice, speech, onClose = { settingUpVoice = false })
    if (settingUpClaude) ClaudeSettingsCard(claude, onClose = { settingUpClaude = false })
    if (editingPeople) PeopleCard(people, onClose = { editingPeople = false })
    if (editingPlaces) PlacesCard(places, onClose = { editingPlaces = false })
    if (editingReady) ReadyMessagesCard(ready, onClose = { editingReady = false })
    if (editingPlaylists) PlaylistsCard(playlists, onClose = { editingPlaylists = false })
    if (editingNotes) NotesCard(notes, onClose = { editingNotes = false })
    if (foundNotes.isNotEmpty()) FoundNotesCard(foundNotes, onClose = { foundNotes = emptyList() })
    if (inEmergency) EmergencyScreen(phone, people.all, onClose = { inEmergency = false })
    if (choosingSim) SimCard(phone, onClose = { choosingSim = false })
    if (settingUpCar) {
        CarCard(
            phone,
            onOpenCarMode = {
                settingUpCar = false
                showingSettings = false
                startedByCar = false
                inCar = true
            },
            onClose = { settingUpCar = false },
        )
    }
    if (editingBirthdays) {
        BirthdaysCard(birthdays, onSaved = { plans.setBirthdays(birthdays.all) }, onClose = { editingBirthdays = false })
    }
    if (editingRoutines) {
        RoutinesCard(routines, onSaved = { plans.setRoutines(routines.all) }, onClose = { editingRoutines = false })
    }
    if (editingBills) BillsCard(bills, onSaved = { plans.setBills(bills.all) }, onClose = { editingBills = false })
    if (editingBlocked) BlockedAppsCard(apps.orEmpty(), blocked, onClose = { editingBlocked = false })

    if (showingSettings) {
        SettingsScreen(
            listOf(
                R.string.emergency to { inEmergency = true },
                R.string.family to { editingPeople = true },
                R.string.call_sim to { choosingSim = true },
                R.string.places to { editingPlaces = true },
                R.string.ready to { editingReady = true },
                R.string.birthdays to { editingBirthdays = true },
                R.string.routines to { editingRoutines = true },
                R.string.bills to { editingBills = true },
                R.string.shopping_list to { daily(ShowList(ListName.Shopping)) },
                R.string.todo_list to { daily(ShowList(ListName.ToDo)) },
                R.string.expenses to { daily(ShowSpending(Period.ThisMonth)) },
                R.string.notes to { editingNotes = true },
                R.string.playlists to { editingPlaylists = true },
                R.string.car_mode to { settingUpCar = true },
                R.string.reminders to plans.showReminders,
                R.string.voice to { settingUpVoice = true },
                R.string.teach to { teaching = Teaching(practiceSentences(context, people, places, use.dock(apps.orEmpty()))) },
                R.string.open_from_any_app to { showingShortcuts = true },
                R.string.claude to { settingUpClaude = true },
                R.string.backup to { backingUp = true },
                R.string.recent_commands to { showingRecent = true },
                R.string.blocked_apps to { editingBlocked = true },
                R.string.change_home to ::changeHome,
            ),
            onClose = { showingSettings = false },
        )
    }

    // Opening the keyboard shows the apps at once, so they can be picked instead of typed.
    val picking = showingApps || WindowInsets.isImeVisible || query.isNotEmpty()
    Surface(Modifier.fillMaxSize().backdrop(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = ScreenPadding)) {
            Box(Modifier.weight(1f)) {
                if (picking) {
                    Column {
                        AppsHeader(onClose = ::clearSearch)
                        AppList(
                            shown.orEmpty(),
                            phone,
                            list,
                            showLetters = query.isBlank(),
                            onOpen = ::open,
                            modifier = Modifier.weight(1f),
                        )
                        if (command != null) {
                            WideButton(
                                command.suggestion(context),
                                { runTyped(command) },
                                Glass.Light,
                            )
                        } else if (shown != null && shown.isEmpty() && query.isNotBlank()) {
                            Text(
                                stringResource(R.string.no_apps_found, query.trim()),
                                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                textAlign = TextAlign.Center,
                            )
                            WideButton(
                                stringResource(if (claude.hasKey) R.string.ask_claude else R.string.set_up_claude),
                                { if (claude.hasKey) askClaudeTyped() else settingUpClaude = true },
                                Glass.Light,
                            )
                        }
                    }
                } else {
                    HomeFace(
                        phone,
                        dock = use.dock(apps.orEmpty()),
                        plansChanged = plansChanged,
                        onSetAsHome = if (isHome) null else ::changeHome,
                        onSettings = { showingSettings = true },
                        onTalk = {
                            clearSearch()
                            listen()
                        },
                        onPlans = { plans.show(Agenda(daysAhead = 0)) },
                        onOpen = ::open,
                        onAllApps = { showingApps = true },
                    )
                }
            }
            CommandBox(
                query,
                onChange = { query = it },
                onGo = {
                    // An app comes first, so "WhatsApp Business" opens the app of that name.
                    val app = if (query.isBlank()) null else shown?.firstOrNull()
                    when {
                        app != null -> open(app)
                        command != null -> runTyped(command)
                        query.isNotBlank() && shown != null && claude.hasKey -> askClaudeTyped()
                    }
                },
            )
        }
    }
}

/** Starts with the user's own people and places, since names are what a phone hears wrongly most often. */
private fun practiceSentences(context: Context, people: People, places: Places, apps: List<InstalledApp>): List<String> =
    people.all.take(4).map { context.getString(R.string.practice_call, it.name.replaceFirstChar(Char::lowercase).takeIf { name -> name.startsWith("my ") } ?: it.name) } +
        places.all.take(2).map { context.getString(R.string.practice_navigate, it.name) } +
        apps.map { context.getString(R.string.suggest_open, it.label) } +
        context.resources.getStringArray(R.array.practice)

private fun Command.suggestion(context: Context) = when (this) {
    is Call -> context.getString(R.string.suggest_call, who)
    is Sms -> context.getString(if (polish == null) R.string.suggest_sms else R.string.suggest_better, who)
    is WhatsApp -> context.getString(if (polish == null) R.string.suggest_whatsapp else R.string.suggest_better, who)
    is OpenApp -> context.getString(R.string.suggest_open, name)
    is Remind -> at?.next(LocalDateTime.now())?.let { context.getString(R.string.suggest_remind_at, context.dayAndTime(it, at?.repeat()), what) }
        ?: context.getString(R.string.suggest_remind, what)
    is Agenda -> context.getString(R.string.suggest_agenda, context.day(LocalDate.now().plusDays(daysAhead.toLong())))
    is Navigate -> context.getString(R.string.suggest_navigate, place)
    is SetAlarm -> context.getString(R.string.suggest_alarm)
    is Control -> label(context)
    is DailyCommand -> label(context)
    Emergency -> context.getString(R.string.emergency)
    CarMode -> context.getString(R.string.car_open)
    is Remember -> context.getString(R.string.suggest_remember, text)
    is Recall -> context.getString(R.string.suggest_recall, about)
    is Forget -> context.getString(R.string.suggest_forget, about)
    ShowNotes -> context.getString(R.string.notes)
}
