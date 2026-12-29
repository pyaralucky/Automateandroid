package com.automateandroid.home

import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.automateandroid.R
import com.automateandroid.action.rememberPersonActions
import com.automateandroid.brain.Agenda
import com.automateandroid.brain.Call
import com.automateandroid.brain.Command
import com.automateandroid.brain.Navigate
import com.automateandroid.brain.OpenApp
import com.automateandroid.brain.PersonCommand
import com.automateandroid.brain.PhoneRules
import com.automateandroid.brain.Remind
import com.automateandroid.brain.SetAlarm
import com.automateandroid.brain.Sms
import com.automateandroid.brain.WhatsApp
import com.automateandroid.claude.ClaudeSettings
import com.automateandroid.claude.ClaudeSettingsCard
import com.automateandroid.claude.rememberClaude
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.Speaker
import com.automateandroid.phone.SpeechInput
import com.automateandroid.plan.day
import com.automateandroid.plan.dayAndTime
import com.automateandroid.plan.rememberPlans
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.StoredVoiceSettings
import com.automateandroid.voice.VoiceSettingsCard
import com.automateandroid.voice.rememberListener
import com.automateandroid.voice.rememberTalk
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val IconSize = 52.dp

@Composable
fun HomeScreen(
    phone: PhoneControl,
    speech: SpeechInput,
    claude: ClaudeSettings,
    homePresses: Int,
    listenRequests: Int = 0,
    speaker: Speaker = Speaker.Silent,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val grid = rememberLazyGridState()
    // Null until the first list has loaded, so "no app matches" never flashes up.
    val apps by remember(phone) { phone.installedApps() }.collectAsStateWithLifecycle(initialValue = null)
    var query by rememberSaveable { mutableStateOf("") }
    var isHome by remember { mutableStateOf(phone.isDefaultHome()) }
    val command = remember(query) { PhoneRules.understand(query) }
    val blocked = remember { BlockedApps(context) }
    val recent = remember { RecentCommands(context) }
    var showingShortcuts by remember { mutableStateOf(false) }
    var showingRecent by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<InstalledApp?>(null) }
    var editingBlocked by remember { mutableStateOf(false) }
    val voice = remember { StoredVoiceSettings(context) }
    var settingUpVoice by remember { mutableStateOf(false) }
    var settingUpClaude by remember { mutableStateOf(false) }
    // What to ask Claude if no contact matches. Null when the command came from Claude.
    var spokenWords by remember { mutableStateOf<String?>(null) }
    var askAgain by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val talk = rememberTalk(speech, speaker, voice)
    val act = rememberPersonActions(
        phone,
        talk,
        homePresses,
        onAskClaude = spokenWords?.takeIf { claude.hasKey }?.let { words -> { askAgain?.invoke(words) } },
    )
    val plans = rememberPlans(
        phone,
        talk,
        homePresses,
        onAskClaude = spokenWords?.takeIf { claude.hasKey }?.let { words -> { askAgain?.invoke(words) } },
    )
    val shown = remember(apps, query) { apps?.let { searchApps(it, query) } }

    fun clearSearch() {
        query = ""
        focus.clearFocus()
    }

    /** Shows [message], and says it after a spoken command. */
    fun tell(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        talk.say(message)
    }

    fun open(app: InstalledApp) {
        if (phone.open(app)) {
            clearSearch()
        } else {
            Toast.makeText(context, context.getString(R.string.cannot_open, app.label), Toast.LENGTH_SHORT).show()
        }
    }

    /** [names] are ways the app's name could have been heard, best first. */
    fun openByCommand(names: List<String>) {
        val found = names.firstNotNullOfOrNull { appsNamed(apps.orEmpty(), it).ifEmpty { null } }
        when {
            // The search then shows the apps to pick from, or says that there are none.
            found == null -> {
                val similar = names.firstNotNullOfOrNull { similarApp(apps.orEmpty(), it) }
                query = similar?.label ?: names.first()
                if (similar == null) talk.say(context.getString(R.string.no_apps_found, names.first()))
            }
            found.size > 1 -> query = names.first()
            found.single() in blocked -> refused = found.single()
            else -> open(found.single())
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

    /** [options] are ways one command could have been heard, best first. [words] are the user's own. */
    fun run(options: List<Command>, words: String?) {
        clearSearch()
        spokenWords = words
        when (val best = options.first()) {
            is PersonCommand -> act(options.filterIsInstance<PersonCommand>())
            is OpenApp -> openByCommand(options.filterIsInstance<OpenApp>().map { it.name })
            is SetAlarm -> setAlarm(best)
            // A way of hearing it that has a time is better than one without.
            is Remind -> plans.remind(options.filterIsInstance<Remind>().run { firstOrNull { it.at != null } ?: first() })
            is Agenda -> plans.show(best)
            is Navigate -> if (!phone.navigate(best.place)) tell(context.getString(R.string.cannot_navigate))
        }
    }

    val askClaude = rememberClaude(claude, talk, homePresses, onOpenSettings = { settingUpClaude = true }) {
        recent.changeNewestResult(context.getString(R.string.result_from_claude, it.suggestion(context)))
        run(listOf(it), words = null)
    }
    askAgain = askClaude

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
    ) { options ->
        talk.commandWasSpoken()
        val commands = options.mapNotNull(PhoneRules::understand)
        val best = options.first()
        fun remember(result: String) = recent.add(RecentCommand(best, spoken = true, options.drop(1).take(3), result))
        when {
            commands.isNotEmpty() -> runSpoken(options, commands)
            // Saying an app's name finds it. Only what the phone cannot place goes to Claude.
            claude.hasKey && searchApps(apps.orEmpty(), best).isEmpty() -> {
                remember(context.getString(R.string.result_claude))
                query = best
                askClaude(best)
            }
            else -> {
                remember(context.getString(R.string.result_search, best))
                query = best
                if (searchApps(apps.orEmpty(), best).isEmpty()) talk.say(context.getString(R.string.no_apps_found, best))
            }
        }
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
        onPauseOrDispose {}
    }
    SpokenCard(talk, refused) { talk.say(context.getString(R.string.app_blocked, it.label)) }
    LaunchedEffect(homePresses) {
        refused = null
        editingBlocked = false
        settingUpClaude = false
        settingUpVoice = false
        showingRecent = false
        showingShortcuts = false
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
    // One effect for both: two scrolls waiting for the first layout crash the grid.
    LaunchedEffect(homePresses, query) { grid.scrollToItem(0) }
    // A home screen has nothing behind it, so back only clears the search.
    BackHandler { clearSearch() }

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
    if (showingShortcuts) ShortcutCard(phone, onClose = { showingShortcuts = false })
    if (showingRecent) RecentCommandsCard(recent, onClose = { showingRecent = false })
    if (settingUpVoice) VoiceSettingsCard(voice, speech, onClose = { settingUpVoice = false })
    if (settingUpClaude) ClaudeSettingsCard(claude, onClose = { settingUpClaude = false })
    if (editingBlocked) BlockedAppsCard(apps.orEmpty(), blocked, onClose = { editingBlocked = false })

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            TopButtons(
                isHome,
                onVoice = { settingUpVoice = true },
                onClaude = { settingUpClaude = true },
                onShortcuts = { showingShortcuts = true },
                onReminders = plans.showReminders,
                onRecent = { showingRecent = true },
                onBlockedApps = { editingBlocked = true },
            ) {
                if (!phone.openHomeAppSettings()) {
                    Toast.makeText(context, R.string.cannot_open_settings, Toast.LENGTH_SHORT).show()
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.command_hint)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = { query = "" }) { Text(stringResource(R.string.clear_search)) }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    // An app comes first, so "WhatsApp Business" opens the app of that name.
                    val app = if (query.isBlank()) null else shown?.firstOrNull()
                    when {
                        app != null -> open(app)
                        command != null -> runTyped(command)
                        query.isNotBlank() && shown != null && claude.hasKey -> askClaudeTyped()
                    }
                }),
            )
            if (command != null) {
                Button({ runTyped(command) }, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(command.suggestion(context), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else if (shown != null && shown.isEmpty() && query.isNotBlank()) {
                Text(
                    stringResource(R.string.no_apps_found, query.trim()),
                    Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 16.dp),
                    textAlign = TextAlign.Center,
                )
                Button(
                    { if (claude.hasKey) askClaudeTyped() else settingUpClaude = true },
                    Modifier.align(Alignment.CenterHorizontally),
                ) { Text(stringResource(if (claude.hasKey) R.string.ask_claude else R.string.set_up_claude)) }
            }
            Box(Modifier.weight(1f)) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 80.dp),
                    modifier = Modifier.fillMaxSize(),
                    state = grid,
                    // The space at the bottom lets the last row scroll clear of the mic button.
                    contentPadding = PaddingValues(top = 12.dp, bottom = 112.dp),
                ) {
                    items(shown.orEmpty(), key = { "${it.packageName}/${it.activityName}/${it.profile}" }) { app ->
                        AppIcon(app, phone, onOpen = { open(app) })
                    }
                }
                LargeFloatingActionButton(
                    onClick = {
                        clearSearch()
                        listen()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(80.dp),
                    shape = CircleShape,
                ) {
                    Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.speak), Modifier.size(36.dp))
                }
            }
        }
    }
}

private fun Command.suggestion(context: Context) = when (this) {
    is Call -> context.getString(R.string.suggest_call, who)
    is Sms -> context.getString(R.string.suggest_sms, who)
    is WhatsApp -> context.getString(R.string.suggest_whatsapp, who)
    is OpenApp -> context.getString(R.string.suggest_open, name)
    is Remind -> at?.next(LocalDateTime.now())?.let { context.getString(R.string.suggest_remind_at, context.dayAndTime(it), what) }
        ?: context.getString(R.string.suggest_remind, what)
    is Agenda -> context.getString(R.string.suggest_agenda, context.day(LocalDate.now().plusDays(daysAhead.toLong())))
    is Navigate -> context.getString(R.string.suggest_navigate, place)
    is SetAlarm -> context.getString(R.string.suggest_alarm)
}

@Composable
private fun TopButtons(
    isHome: Boolean,
    onVoice: () -> Unit,
    onClaude: () -> Unit,
    onShortcuts: () -> Unit,
    onReminders: () -> Unit,
    onRecent: () -> Unit,
    onBlockedApps: () -> Unit,
    onHomeApp: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (!isHome) Button(onHomeApp, Modifier.fillMaxWidth()) { Text(stringResource(R.string.set_as_home)) }
        Box(Modifier.align(Alignment.End)) {
            TextButton({ open = true }) { Text(stringResource(R.string.settings)) }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                @Composable
                fun item(label: Int, onClick: () -> Unit) = DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        onClick()
                    },
                )
                item(R.string.reminders, onReminders)
                item(R.string.voice, onVoice)
                item(R.string.open_from_any_app, onShortcuts)
                item(R.string.claude, onClaude)
                item(R.string.recent_commands, onRecent)
                item(R.string.blocked_apps, onBlockedApps)
                if (isHome) item(R.string.change_home, onHomeApp)
            }
        }
    }
}

@Composable
private fun AppIcon(app: InstalledApp, phone: PhoneControl, onOpen: () -> Unit) {
    val pixels = with(LocalDensity.current) { IconSize.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app, pixels) {
        value = withContext(Dispatchers.IO) { phone.icon(app)?.toBitmap(pixels, pixels)?.asImageBitmap() }
    }
    Column(
        Modifier
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.app_info, app.label),
                onLongClick = { phone.openAppInfo(app) },
                onClick = onOpen,
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(IconSize)) {
            icon?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            app.label,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
