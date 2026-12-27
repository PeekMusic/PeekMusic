package com.metrolist.desktop.deviceconnect

import com.metrolist.desktop.state.playback.ListenTogetherState
import com.metrolist.shared.deviceconnect.DeviceConnectDeviceType
import com.metrolist.shared.deviceconnect.DeviceConnectManager

object DesktopDeviceConnect {
    val manager: DeviceConnectManager =
        DeviceConnectManager(localDeviceType = DeviceConnectDeviceType.DESKTOP).also {
            // PeekMusic: a room that only lets friends listen in never holds the user back; it closes on a transfer.
            it.remote.transferBlocked = {
                ListenTogetherState.listenTogetherManager.run { hasActiveOrPendingRoom && !peekSilentRoom }
            }
        }
}
