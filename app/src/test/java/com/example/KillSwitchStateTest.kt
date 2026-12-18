package com.example

import com.example.model.KillSwitchStatus
import com.example.model.VpnTunnelState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KillSwitchStateTest {

    @Test
    fun killSwitchStatus_defaultsToArmedAndUnlocked() {
        val status = KillSwitchStatus()
        assertTrue(status.appKillSwitchEnabled)
        assertFalse(status.isLockdownActive)
    }

    @Test
    fun killSwitchState_tracksLockdownReasonOnUnexpectedDrop() {
        val locked = KillSwitchStatus(
            appKillSwitchEnabled = true,
            isLockdownActive = true,
            lastTriggeredReason = "تونل VPN به صورت ناگهانی قطع شد"
        )
        assertEquals(VpnTunnelState.KILL_SWITCH_LOCKED.name, "KILL_SWITCH_LOCKED")
        assertTrue(locked.isLockdownActive)
        assertTrue(!locked.lastTriggeredReason.isNullOrBlank())
    }
}
