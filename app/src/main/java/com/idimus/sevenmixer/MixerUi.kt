package com.idimus.sevenmixer

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Keeps the channel list fresh while the calling screen is on. */
@Composable
fun PollWhileVisible() {
    LaunchedEffect(Unit) {
        while (true) {
            Mixer.poll()
            delay(1000)
        }
    }
}

@Composable
fun Header(res: Int) {
    Text(stringResource(res), color = SevenColors.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 32.dp, top = 16.dp, bottom = 8.dp))
}

@Composable
fun Card(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(SevenColors.card())) { content() }
}

/** Explains what is missing and offers the one action that fixes it; nothing when the engine runs. */
@Composable
fun StatusCard() {
    val (text, action, onAction) = when (Mixer.state) {
        Mixer.State.Running -> return
        Mixer.State.Connecting -> Triple(R.string.state_connecting, null, {})
        Mixer.State.NoShizuku -> Triple(R.string.state_no_shizuku, null, {})
        Mixer.State.ShizukuStopped -> Triple(R.string.state_shizuku_stopped, R.string.open_shizuku, { Mixer.openShizuku() })
        Mixer.State.NeedPermission -> Triple(R.string.state_need_permission, R.string.allow, { Mixer.requestPermission(); Unit })
        Mixer.State.Failed -> Triple(R.string.state_failed, R.string.retry, { Mixer.refresh() })
    }
    Spacer(Modifier.height(8.dp))
    Card {
        Text(stringResource(text), color = SevenColors.text(), fontSize = 16.sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = if (action == null) 16.dp else 8.dp))
        if (action != null) Text(stringResource(action), color = SevenColors.accent, fontSize = 17.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onAction).padding(horizontal = 20.dp, vertical = 14.dp))
    }
}

@Composable
fun ChannelRow(c: Channel, onForget: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(c)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.label, color = SevenColors.text(), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${c.level}%", color = SevenColors.secondaryText(), fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, end = 12.dp))
            }
            LevelSlider(c.level, c.label) { Mixer.setLevel(c.key, it) }
        }
        if (onForget != null) IconButton(onForget) { Icon(Icons.Rounded.Close, stringResource(R.string.forget), tint = SevenColors.secondaryText()) }
    }
}

@Composable
private fun AppIcon(c: Channel) {
    val bitmap = remember(c.icon) { c.icon?.let { runCatching { it.toBitmap(96, 96).asImageBitmap() }.getOrNull() } }
    if (bitmap != null) Image(bitmap, null, Modifier.size(36.dp).clip(CircleShape))
    else Box(Modifier.size(36.dp).clip(CircleShape).background(SevenColors.accent), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Navigation, null, Modifier.size(20.dp), tint = SevenColors.onAccent)
    }
}

/** Horizontal version of Sim Music's band slider: 0..100, accent fill from the left. */
@Composable
fun LevelSlider(level: Int, label: String, onChange: (Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val accent = SevenColors.accent
    val track = SevenColors.divider()
    Box(
        Modifier.fillMaxWidth().height(40.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(level.toFloat(), 0f..100f)
                setProgress { v -> change(v.roundToInt()); true }
            }
            .pointerInput(Unit) {
                val pad = 12.dp.toPx()
                fun at(x: Float) = change((((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 100).roundToInt())
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    at(down.position.x)
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull() ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        at(ch.position.x)
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 12.dp.toPx()
            val h = 4.dp.toPx()
            val w = size.width - 2 * pad
            val y = size.height / 2
            drawRoundRect(track, Offset(pad, y - h / 2), Size(w, h), CornerRadius(h / 2))
            val x = pad + w * level / 100f
            drawRoundRect(accent, Offset(pad, y - h / 2), Size(x - pad, h), CornerRadius(h / 2))
            drawCircle(accent, 10.dp.toPx(), Offset(x, y))
        }
    }
}

/** Main screen: playing apps, then saved ones that are quiet now and can be forgotten. */
@Composable
fun ChannelCards() {
    val playing = Mixer.channels.filter { it.playing }
    val idle = Mixer.channels.filter { !it.playing }
    Header(R.string.playing_now)
    Card {
        if (playing.isEmpty()) Text(stringResource(R.string.nothing_playing), color = SevenColors.secondaryText(), fontSize = 15.sp,
            modifier = Modifier.padding(20.dp))
        playing.forEach { ChannelRow(it, null) }
        Spacer(Modifier.height(8.dp))
    }
    if (idle.isNotEmpty()) {
        Header(R.string.not_playing)
        Card {
            idle.forEach { c -> ChannelRow(c, if (c.key in Mixer.levels) ({ Mixer.forget(c.key) }) else null) }
            Spacer(Modifier.height(8.dp))
        }
    }
}
