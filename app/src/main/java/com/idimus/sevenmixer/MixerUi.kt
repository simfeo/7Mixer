package com.idimus.sevenmixer

import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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

/**
 * With a switch, an app switched off is left alone and its slider is greyed; moving the slider
 * switches it on.
 */
@Composable
fun ChannelRow(c: Channel, switch: Boolean = false) {
    val active = c.controlled || !switch
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(c)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val name = if (c.live && !c.playing && c.key != Mixer.NAV) stringResource(R.string.paused, c.label) else c.label
                Text(name, color = SevenColors.text(), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${c.level}%", color = SevenColors.secondaryText(), fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, end = 12.dp))
            }
            LevelSlider(c.level, c.label, active) { Mixer.setLevel(c.key, it) }
        }
        if (switch) {
            val label = stringResource(R.string.control, c.label)
            Spacer(Modifier.width(8.dp))
            Switch(c.controlled, { Mixer.setControlled(c.key, it) }, Modifier.semantics { contentDescription = label },
                colors = SwitchDefaults.colors(checkedTrackColor = SevenColors.accent, checkedThumbColor = SevenColors.onAccent))
        }
    }
}

@Composable
fun AppIcon(c: Channel, size: Dp = 36.dp) {
    val bitmap = remember(c.icon) { c.icon?.let { runCatching { it.toBitmap(96, 96).asImageBitmap() }.getOrNull() } }
    if (bitmap != null) Image(bitmap, null, Modifier.size(size).clip(CircleShape))
    else Box(Modifier.size(size).clip(CircleShape).background(SevenColors.accent), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Navigation, null, Modifier.size(size * 0.55f), tint = SevenColors.onAccent)
    }
}

/** Horizontal version of Sim Music's band slider: 0..100, accent fill from the left. */
@Composable
fun LevelSlider(level: Int, label: String, active: Boolean = true, onChange: (Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val accent = if (active) SevenColors.accent else SevenColors.secondaryText()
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

/** Chips for the outputs, the one in use marked with a dot, and the on/off switch of the shown one. */
@Composable
fun ProfileCard() {
    Header(R.string.profile)
    Card {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Profile.entries.forEach { p ->
                val chosen = p == Mixer.selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (chosen) SevenColors.accent else SevenColors.divider())
                        .clickable { Mixer.select(p) }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(p.label), fontSize = 13.sp, maxLines = 1,
                            color = if (chosen) SevenColors.onAccent else SevenColors.text())
                        Box(Modifier.padding(top = 4.dp).size(6.dp).clip(CircleShape)
                            .background(if (p == Mixer.active) (if (chosen) SevenColors.onAccent else SevenColors.accent) else Color.Transparent))
                    }
                }
            }
        }
        val p = Mixer.selected
        Row(Modifier.fillMaxWidth().clickable { Mixer.setEnabled(p, p !in Mixer.enabled) }.padding(start = 20.dp, end = 20.dp, bottom = 14.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.profile_on, stringResource(p.label)), color = SevenColors.text(), fontSize = 17.sp)
                Text(stringResource(if (p == Mixer.active) R.string.profile_in_use else R.string.profile_not_in_use),
                    color = SevenColors.secondaryText(), fontSize = 14.sp)
            }
            Switch(p in Mixer.enabled, { Mixer.setEnabled(p, it) },
                colors = SwitchDefaults.colors(checkedTrackColor = SevenColors.accent, checkedThumbColor = SevenColors.onAccent))
        }
    }
}

@Composable
fun UpdatePopup() {
    val context = LocalContext.current
    var update by remember { mutableStateOf<Update?>(null) }
    LaunchedEffect(Unit) { update = Updates.check(context) }
    val u = update ?: return
    AlertDialog(
        onDismissRequest = { update = null },
        title = { Text(stringResource(R.string.update_title)) },
        text = { Text(stringResource(R.string.update_text, u.version, BuildConfig.VERSION_NAME)) },
        confirmButton = {
            TextButton({
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                update = null
            }) { Text(stringResource(R.string.update_download), color = SevenColors.accent) }
        },
        dismissButton = { TextButton({ update = null }) { Text(stringResource(R.string.update_later), color = SevenColors.accent) } },
    )
}

/** Stands in for the sliders where the profile in use is switched off: they would change nothing. */
@Composable
fun ProfileOffCard() {
    val p = Mixer.active
    Card {
        Row(Modifier.fillMaxWidth().clickable { Mixer.setEnabled(p, true) }.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.profile_off, stringResource(p.label)), color = SevenColors.text(), fontSize = 16.sp,
                modifier = Modifier.weight(1f))
            Switch(false, { Mixer.setEnabled(p, it) },
                colors = SwitchDefaults.colors(checkedTrackColor = SevenColors.accent, checkedThumbColor = SevenColors.onAccent))
        }
    }
}

/** Main screen: apps with a player (paused ones marked), then controlled apps that are quiet now. */
@Composable
fun ChannelCards() {
    val live = Mixer.channels.filter { it.live }
    val idle = Mixer.channels.filter { !it.live }
    Header(R.string.playing_now)
    Card {
        if (live.isEmpty()) Text(stringResource(R.string.nothing_playing), color = SevenColors.secondaryText(), fontSize = 15.sp,
            modifier = Modifier.padding(20.dp))
        live.forEach { ChannelRow(it, switch = true) }
        Spacer(Modifier.height(8.dp))
    }
    if (idle.isNotEmpty()) {
        Header(R.string.not_playing)
        Card {
            idle.forEach { ChannelRow(it, switch = true) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Samsung-style column: percent on top, a tall bar filled from the bottom, the app icon under it. */
@Composable
fun VerticalChannel(c: Channel) {
    Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${c.level}", color = SevenColors.secondaryText(), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        VerticalLevelSlider(c.level, c.label) { Mixer.setLevel(c.key, it) }
        Spacer(Modifier.height(10.dp))
        AppIcon(c, 32.dp)
    }
}

@Composable
private fun VerticalLevelSlider(level: Int, label: String, onChange: (Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val accent = SevenColors.accent
    val track = SevenColors.divider()
    Box(
        Modifier.width(44.dp).height(180.dp).clip(RoundedCornerShape(22.dp)).background(track)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(level.toFloat(), 0f..100f)
                setProgress { v -> change(v.roundToInt()); true }
            }
            .pointerInput(Unit) {
                fun at(y: Float) = change(((1f - y / size.height).coerceIn(0f, 1f) * 100).roundToInt())
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    at(down.position.y)
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull() ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        at(ch.position.y)
                    }
                }
            },
    ) {
        // The fill is a pill running past the bottom, cut by the bar's rounded outline: a round top
        // at any level, narrowing through a half circle to a sliver as it nears zero.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height * level / 100f
            drawRoundRect(accent, Offset(0f, size.height - h), Size(w, h + w), CornerRadius(w / 2))
        }
    }
}
