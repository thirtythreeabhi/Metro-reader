package com.metroreader.feature.handsfree

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyControllerTest {

    @Test
    fun `passes through volume keys when inactive`() {
        val commands = mutableListOf<VolumeCommand>()
        val controller = VolumeKeyController { commands.add(it) }
        controller.isActive = false
        assertFalse(controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(commands.isEmpty())
    }

    @Test
    fun `double press volume down toggles auto-scroll without extra page jump`() {
        var now = 1000L
        var pendingAction: (() -> Unit)? = null
        val commands = mutableListOf<VolumeCommand>()
        val controller = VolumeKeyController(
            timeProvider = { now },
            delayScheduler = { _, action ->
                pendingAction = action
                { pendingAction = null }
            },
            onCommand = { commands.add(it) }
        ).apply { isActive = true }

        assertTrue(controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(controller.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(commands.isEmpty())

        now += 150L
        assertTrue(controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(controller.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(listOf(VolumeCommand.ToggleAutoScroll), commands)
        assertEquals(null, pendingAction)
    }

    @Test
    fun `long press volume keys jump symbols`() {
        val commands = mutableListOf<VolumeCommand>()
        val controller = VolumeKeyController { commands.add(it) }.apply { isActive = true }
        controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN, repeatCount = 0)
        controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN, repeatCount = 1)
        controller.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN)
        assertEquals(listOf(VolumeCommand.SymbolNext), commands)
    }

    @Test
    fun `both volume keys together unlock touch lock`() {
        val commands = mutableListOf<VolumeCommand>()
        val controller = VolumeKeyController { commands.add(it) }.apply {
            isActive = true
            isTouchLocked = true
        }
        controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)
        controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)
        assertEquals(listOf(VolumeCommand.UnlockTouchLock), commands)
    }

    @Test
    fun `disabling double-press auto-scroll pages immediately on volume down`() {
        val commands = mutableListOf<VolumeCommand>()
        val controller = VolumeKeyController { commands.add(it) }.apply {
            isActive = true
            doublePressAutoScrollEnabled = false
        }
        assertTrue(controller.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(controller.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(listOf(VolumeCommand.PageNext), commands)
    }
}
