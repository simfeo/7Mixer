package com.idimus.sevenmixer

import android.app.Application
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon as PlatformIcon
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Accent.load(this)
        Mixer.init(this)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SevenTheme { MainScreen() } }
    }

    override fun onResume() {
        super.onResume()
        Mixer.refresh()
    }

    // The overlay, tile and car screen edit the shown profile, so leave it on the one in use.
    override fun onStop() {
        super.onStop()
        Mixer.select(Mixer.active)
    }
}

@Composable
private fun MainScreen() {
    PollWhileVisible()
    UpdatePopup()
    Column(Modifier.fillMaxSize().background(SevenColors.canvas()).systemBarsPadding().verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.app_name), fontSize = 28.sp, fontWeight = FontWeight.Medium, color = SevenColors.text(),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp))
        Text(stringResource(R.string.how_it_works), color = SevenColors.secondaryText(), fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 24.dp))
        StatusCard()
        ProfileCard()
        ChannelCards()

        Header(R.string.quick_access)
        Card {
            val context = LocalContext.current
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Text(stringResource(R.string.add_tile), color = SevenColors.accent, fontSize = 17.sp,
                    modifier = Modifier.fillMaxWidth().clickable {
                        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                            ComponentName(context, MixerTile::class.java), context.getString(R.string.app_name),
                            PlatformIcon.createWithResource(context, R.drawable.ic_tile), context.mainExecutor) {}
                    }.padding(horizontal = 20.dp, vertical = 14.dp))
            }
            Row(
                Modifier.fillMaxWidth().clickable { Mixer.turnKeysPanel(!Mixer.keysPanel) }.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.keys_panel), color = SevenColors.text(), fontSize = 17.sp)
                    Text(stringResource(R.string.keys_panel_summary), color = SevenColors.secondaryText(), fontSize = 14.sp)
                }
                Switch(Mixer.keysPanel, { Mixer.turnKeysPanel(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = SevenColors.accent, checkedThumbColor = SevenColors.onAccent))
            }
            Text(stringResource(R.string.android_auto_hint), color = SevenColors.secondaryText(), fontSize = 14.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp))
        }

        Header(R.string.accent_color)
        Card { AccentGrid() }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AccentGrid() {
    val context = LocalContext.current
    AccentPreset.entries.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            row.forEach { p ->
                val c = p.color(isSystemInDarkTheme())
                val on = p == Accent.preset
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { Accent.set(context, p) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .border(if (on) 3.dp else 1.dp, if (on) c.copy(alpha = 0.45f) else SevenColors.divider(), CircleShape)
                            .padding(if (on) 5.dp else 0.dp).clip(CircleShape).background(c),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = SevenColors.onAccent)
                    }
                    Text(stringResource(p.label), color = SevenColors.text(), fontSize = 12.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
                }
            }
        }
    }
}
