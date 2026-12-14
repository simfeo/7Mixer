package com.idimus.sevenmixer

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Sound panel: a sheet over whatever is on screen, opened from the Quick Settings tile. */
class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SevenTheme {
                PollWhileVisible()
                Box(
                    Modifier.fillMaxSize().background(Color(0x66000000))
                        .clickable(remember { MutableInteractionSource() }, null) { finish() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(SevenColors.canvas())
                            .clickable(remember { MutableInteractionSource() }, null) {}
                            .navigationBarsPadding().heightIn(max = 560.dp).verticalScroll(rememberScrollState())
                            .padding(top = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        StatusCard()
                        Header(R.string.app_name)
                        if (Mixer.active !in Mixer.enabled) ProfileOffCard()
                        else Card {
                            val shown = Mixer.channels.take(8)
                            if (shown.isEmpty()) Text(stringResource(R.string.nothing_playing), color = SevenColors.secondaryText(),
                                fontSize = 15.sp, modifier = Modifier.padding(20.dp))
                            shown.forEach { ChannelRow(it) }
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(stringResource(R.string.open_app), color = SevenColors.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 14.dp).clickable {
                                startActivity(Intent(this@PanelActivity, MainActivity::class.java))
                                finish()
                            })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Mixer.refresh()
    }
}

class MixerTile : TileService() {
    override fun onStartListening() {
        Mixer.refresh()
        qsTile?.apply {
            state = if (Mixer.state == Mixer.State.Running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}
