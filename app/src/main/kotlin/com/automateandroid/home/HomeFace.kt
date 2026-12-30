package com.automateandroid.home

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.automateandroid.R
import com.automateandroid.look.Glass
import com.automateandroid.look.HeaderHeight
import com.automateandroid.look.Next
import com.automateandroid.look.SOLAR_SYSTEM_SHAPE
import com.automateandroid.look.SolarSystem
import com.automateandroid.look.WideButton
import com.automateandroid.look.glassBead
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private const val PLANS_SHOWN = 2
private const val MINUTE_MILLIS = 60_000L
private const val HOUR_MILLIS = 3_600_000f

/** What the home button shows: the time, which is also the button to talk, the next plans and a few apps. */
@Composable
fun HomeFace(
    phone: PhoneControl,
    dock: List<InstalledApp>,
    plansChanged: Int,
    onSetAsHome: (() -> Unit)?,
    onSettings: () -> Unit,
    onTalk: () -> Unit,
    onPlans: () -> Unit,
    onOpen: (InstalledApp) -> Unit,
    onAllApps: () -> Unit,
) {
    val context = LocalContext.current
    val now by rememberMinute()
    val next by produceState<NextPlans?>(null, phone, now, plansChanged) { value = nextPlans(context, phone, PLANS_SHOWN) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val clockHeight = minOf(maxHeight * 0.13f, 92.dp)
        val space = minOf(maxWidth / SOLAR_SYSTEM_SHAPE, maxHeight * 0.33f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(HeaderHeight), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(now.format(pattern("EEEEdMMMM")))
                IconTile(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
            }
            Clock(now.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm")), clockHeight)
            val speak = stringResource(R.string.speak)
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            val focused by touch.collectIsFocusedAsState()
            Column(
                Modifier
                    .padding(top = 8.dp)
                    // The sun itself flares when it is touched.
                    .clickable(touch, indication = null, role = Role.Button, onClick = onTalk)
                    .semantics { contentDescription = speak },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SolarSystem(
                    remember(next) { next?.plans.orEmpty().map { (it.at - System.currentTimeMillis()) / HOUR_MILLIS } },
                    pressed || focused,
                    Modifier.size(space * SOLAR_SYSTEM_SHAPE, space),
                )
                Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_mic), contentDescription = null, Modifier.size(20.dp))
                    Text(stringResource(R.string.tap_to_talk), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.Center) {
                next?.let { Plans(it, onPlans) }
            }
            if (onSetAsHome != null) WideButton(stringResource(R.string.set_as_home), onSetAsHome, Glass.Light)
            Dock(dock, phone, onOpen, onAllApps)
        }
    }
}

@Composable
private fun Clock(time: String, height: Dp) = Text(
    time,
    maxLines = 1,
    style = MaterialTheme.typography.displayLarge.merge(
        TextStyle(
            // Not larger with the phone's text size: it is already as large as fits.
            fontSize = with(LocalDensity.current) { height.toSp() },
            lineHeight = 1.05.em,
            letterSpacing = (-0.06).em,
            fontWeight = FontWeight.Light,
        ),
    ),
)

@Composable
private fun Plans(next: NextPlans, onClick: () -> Unit) =
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        next.plans.forEachIndexed { index, it ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(
                    it.title,
                    Modifier.weight(1f).alignByBaseline(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                // The same colours as the planets.
                Text(it.time, Modifier.alignByBaseline(), color = if (index == 0) Next else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (next.plans.isEmpty()) {
            Text(
                stringResource(if (next.calendarAllowed) R.string.nothing_more_today else R.string.show_today),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

@Composable
private fun Dock(apps: List<InstalledApp>, phone: PhoneControl, onOpen: (InstalledApp) -> Unit, onAllApps: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) {
        apps.forEach { app ->
            Box(
                Modifier
                    .size(60.dp)
                    .glassBead()
                    .clip(CircleShape)
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = stringResource(R.string.app_info, app.label),
                        onLongClick = { phone.openAppInfo(app) },
                        onClick = { onOpen(app) },
                    )
                    .semantics { contentDescription = app.label },
                Alignment.Center,
            ) { AppGlyph(app, phone, 30.dp) }
        }
        Box(
            Modifier
                .size(60.dp)
                .glassBead()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onAllApps),
            Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_up), stringResource(R.string.all_apps), Modifier.size(26.dp)) }
    }

@Composable
internal fun IconTile(icon: Int, label: String, onClick: () -> Unit) = Box(
    Modifier
        .size(HeaderHeight)
        .glassBead()
        .clip(CircleShape)
        .clickable(role = Role.Button, onClick = onClick),
    Alignment.Center,
) { Icon(painterResource(icon), label, Modifier.size(22.dp)) }

/** The time now, changing as each minute starts while the screen is on. */
@Composable
private fun rememberMinute() = LocalLifecycleOwner.current.lifecycle.let { lifecycle ->
    produceState(LocalDateTime.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = LocalDateTime.now()
                delay(MINUTE_MILLIS - System.currentTimeMillis() % MINUTE_MILLIS)
            }
        }
    }
}

private fun pattern(parts: String) =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), parts), Locale.getDefault())
