package com.automateandroid.car

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.look.FullScreen
import com.automateandroid.look.Glass
import com.automateandroid.look.WideButton
import com.automateandroid.look.glass

/** More would make each of them smaller. */
private const val MOST_PLACES = 3
private const val MOST_PLAYLISTS = 2

/** Few and large buttons, for a glance. [places] and [playlists] are the names the user saved. */
@Composable
fun CarScreen(
    places: List<String>,
    playlists: List<String>,
    onTalk: () -> Unit,
    onPlace: (String) -> Unit,
    onPlaylist: (String) -> Unit,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) = FullScreen(onClose) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.car_mode), style = MaterialTheme.typography.titleLarge)
        BigButton(stringResource(R.string.car_talk), onTalk, Modifier.fillMaxWidth(), Glass.Light, mic = true)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
            places.take(MOST_PLACES).forEach { place ->
                BigButton(stringResource(R.string.suggest_navigate, place), { onPlace(place) }, Modifier.fillMaxWidth())
            }
            if (places.isEmpty()) Text(stringResource(R.string.car_no_places), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                BigButton(stringResource(R.string.car_play), onPlay, Modifier.weight(1f))
                BigButton(stringResource(R.string.car_next), onNext, Modifier.weight(1f))
            }
            playlists.take(MOST_PLAYLISTS).forEach { playlist ->
                BigButton(stringResource(R.string.car_playlist, playlist), { onPlaylist(playlist) }, Modifier.fillMaxWidth())
            }
        }
        WideButton(stringResource(R.string.car_leave), onClose)
    }
}

@Composable
private fun BigButton(label: String, onClick: () -> Unit, modifier: Modifier, glass: Glass = Glass.Dark, mic: Boolean = false) = Box(
    modifier
        .heightIn(min = if (mic) 132.dp else 88.dp)
        .glass(glass)
        .clip(CircleShape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 24.dp, vertical = 12.dp),
    Alignment.Center,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mic) Icon(painterResource(R.drawable.ic_mic), contentDescription = null, Modifier.size(40.dp), tint = glass.words)
        Text(
            label,
            color = glass.words,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}
