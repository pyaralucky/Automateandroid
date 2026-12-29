package com.automateandroid.look

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

val HeaderHeight = 48.dp
val AboveRing = 24.dp
val ScreenPadding = 24.dp

/** Covers the whole screen. Going back calls [onClose]. */
@Composable
fun FullScreen(onClose: () -> Unit, content: @Composable () -> Unit) = Dialog(
    onDismissRequest = onClose,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding().padding(horizontal = ScreenPadding)) { content() }
    }
}

/** A title, the ring in the same place as on the home screen, [details] under it, and [buttons] in reach of the thumb. */
@Composable
fun RingScreen(
    title: String,
    titleColor: Color,
    onClose: () -> Unit,
    ring: @Composable (size: Dp) -> Unit,
    details: @Composable ColumnScope.() -> Unit,
    buttons: @Composable ColumnScope.() -> Unit,
) = FullScreen(onClose) {
    BoxWithConstraints {
        val size = ringSize(maxWidth, maxHeight)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(HeaderHeight), Alignment.CenterStart) {
                Text(title, color = titleColor, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(AboveRing))
            ring(size)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                Arrangement.spacedBy(12.dp, Alignment.Bottom),
                content = details,
            )
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), content = buttons)
        }
    }
}

@Composable
fun WideButton(
    label: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    icon: @Composable () -> Unit = {},
) = Button(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 60.dp),
    shape = RoundedCornerShape(20.dp),
    colors = ButtonDefaults.buttonColors(color, contentColor),
) {
    icon()
    Text(label, style = MaterialTheme.typography.titleMedium)
}
