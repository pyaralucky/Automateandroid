package com.automateandroid.home

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.automateandroid.R
import com.automateandroid.look.AboveRing
import com.automateandroid.look.ClockRing
import com.automateandroid.look.HeaderHeight
import com.automateandroid.look.RingWords
import com.automateandroid.look.WideButton
import com.automateandroid.look.ringSize
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private const val PLANS_SHOWN = 2
private const val MINUTE_MILLIS = 60_000L
internal val TileShape = RoundedCornerShape(20.dp)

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
        // The box for commands is not part of this height, so the ring sits where RingScreen puts it.
        val size = ringSize(maxWidth, maxHeight + CommandBoxSpace)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(HeaderHeight), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(now.format(pattern("EEEEdMMMM")), color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconTile(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
            }
            Spacer(Modifier.height(AboveRing))
            val speak = stringResource(R.string.speak)
            ClockRing(
                size,
                now.minute,
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onTalk).semantics { contentDescription = speak },
            ) {
                RingWords(now.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm")), size)
                Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    val color = MaterialTheme.colorScheme.primary
                    Icon(painterResource(R.drawable.ic_mic), contentDescription = null, Modifier.size(20.dp), color)
                    Text(stringResource(R.string.tap_to_talk), color = color, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 20.dp)) {
                next?.let { Plans(it, onPlans) }
            }
            if (onSetAsHome != null) {
                WideButton(stringResource(R.string.set_as_home), onSetAsHome, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
            }
            Dock(dock, phone, onOpen, onAllApps)
        }
    }
}

@Composable
private fun Plans(next: NextPlans, onClick: () -> Unit) = Column {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        next.plans.forEach {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(
                    it.title,
                    Modifier.weight(1f).alignByBaseline(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(it.time, Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (next.plans.isEmpty()) {
            Text(
                stringResource(if (next.calendarAllowed) R.string.nothing_more_today else R.string.show_today),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Dock(apps: List<InstalledApp>, phone: PhoneControl, onOpen: (InstalledApp) -> Unit, onAllApps: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) {
        apps.forEach { app ->
            Box(
                Modifier
                    .size(60.dp)
                    .clip(TileShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = stringResource(R.string.app_info, app.label),
                        onLongClick = { phone.openAppInfo(app) },
                        onClick = { onOpen(app) },
                    )
                    .semantics { contentDescription = app.label },
                Alignment.Center,
            ) { AppGlyph(app, phone, 34.dp) }
        }
        Box(
            Modifier
                .size(60.dp)
                .clip(TileShape)
                .border(1.5.dp, MaterialTheme.colorScheme.outline, TileShape)
                .clickable(role = Role.Button, onClick = onAllApps),
            Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_up), stringResource(R.string.all_apps), Modifier.size(26.dp)) }
    }

@Composable
internal fun IconTile(icon: Int, label: String, onClick: () -> Unit) = Box(
    Modifier
        .size(HeaderHeight)
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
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
