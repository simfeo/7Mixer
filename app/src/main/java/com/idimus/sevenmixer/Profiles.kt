package com.idimus.sevenmixer

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.car.app.connection.CarConnection

/** Each output keeps its own levels, and can be switched off to leave every app alone there. */
enum class Profile(val id: String, val label: Int) {
    Speaker("speaker", R.string.profile_speaker),
    Headphones("headphones", R.string.profile_headphones),
    Bluetooth("bluetooth", R.string.profile_bluetooth),
    Car("car", R.string.profile_car),
}

/**
 * Works out which profile applies from where sound goes now. Android Auto wins over everything,
 * since a wireless car link also brings Bluetooth along; then wired, then Bluetooth, then speaker.
 */
object Output {
    private var car = false
    private lateinit var audio: AudioManager

    private val wired = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_LINE_ANALOG,
    )
    private val bluetooth = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
    )

    fun init(context: Context) {
        audio = context.getSystemService(AudioManager::class.java)
        audio.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = update()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = update()
        }, Handler(Looper.getMainLooper()))
        CarConnection(context).type.observeForever {
            car = it == CarConnection.CONNECTION_TYPE_PROJECTION
            update()
        }
        update()
    }

    private fun update() {
        val types = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }.toSet()
        Mixer.onOutput(when {
            car -> Profile.Car
            types.any { it in wired } -> Profile.Headphones
            types.any { it in bluetooth } -> Profile.Bluetooth
            else -> Profile.Speaker
        })
    }
}
