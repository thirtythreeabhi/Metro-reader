package com.metroreader.feature.handsfree

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

sealed interface VolumeCommand {
    data object PageNext : VolumeCommand
    data object PagePrev : VolumeCommand
    data object SymbolNext : VolumeCommand
    data object SymbolPrev : VolumeCommand
    data object ToggleAutoScroll : VolumeCommand
    data object SpeedUpAutoScroll : VolumeCommand
    data object SlowDownAutoScroll : VolumeCommand
    data object UnlockTouchLock : VolumeCommand
}

/**
 * Interprets hardware Volume Up / Down key events for hands-free reading.
 * Only active when [isActive] is true; otherwise returns false so system volume works normally.
 */
class VolumeKeyController(
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val delayScheduler: ((delayMs: Long, action: () -> Unit) -> () -> Unit)? = null,
    private val onCommand: (VolumeCommand) -> Unit
) {
    var isActive: Boolean = false
    var volumePagingEnabled: Boolean = true
    var doublePressAutoScrollEnabled: Boolean = true
    var invertKeys: Boolean = false
    var longPressOutlineJump: Boolean = true
    var isAutoScrolling: Boolean = false
    var isTouchLocked: Boolean = false

    private var volUpPressed = false
    private var volDownPressed = false
    private var volUpLongHandled = false
    private var volDownLongHandled = false
    private var lastVolDownTapMs = 0L
    private var bothComboTriggered = false
    private var cancelPendingDownTap: (() -> Unit)? = null

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    companion object {
        const val DOUBLE_PRESS_WINDOW_MS = 260L
    }

    private fun scheduleSingleDownTap(action: () -> Unit) {
        cancelPendingDownTap?.invoke()
        val custom = delayScheduler
        if (custom != null) {
            cancelPendingDownTap = custom(DOUBLE_PRESS_WINDOW_MS, action)
        } else {
            val runnable = Runnable { action() }
            mainHandler.postDelayed(runnable, DOUBLE_PRESS_WINDOW_MS)
            cancelPendingDownTap = { mainHandler.removeCallbacks(runnable) }
        }
    }

    fun handleKeyEvent(event: KeyEvent): Boolean =
        handleKey(event.action, event.keyCode, event.repeatCount)

    fun handleKey(action: Int, keyCode: Int, repeatCount: Int = 0): Boolean {
        if (!isActive) return false
        val code = keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        // When touch-locked, we still intercept volume keys (and allow both-keys unlock)
        if (!volumePagingEnabled && !isTouchLocked) {
            return false
        }

        val isDownKey = code == KeyEvent.KEYCODE_VOLUME_DOWN
        when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (isDownKey) volDownPressed = true else volUpPressed = true

                // Both volume keys together -> unlock touch lock
                if (isTouchLocked && volUpPressed && volDownPressed && !bothComboTriggered) {
                    bothComboTriggered = true
                    onCommand(VolumeCommand.UnlockTouchLock)
                    return true
                }

                if (repeatCount == 0) {
                    if (isDownKey) volDownLongHandled = false else volUpLongHandled = false
                } else if (repeatCount > 0 && longPressOutlineJump && volumePagingEnabled && !isAutoScrolling) {
                    val already = if (isDownKey) volDownLongHandled else volUpLongHandled
                    if (!already) {
                        if (isDownKey) volDownLongHandled = true else volUpLongHandled = true
                        val next = if (invertKeys) !isDownKey else isDownKey
                        onCommand(if (next) VolumeCommand.SymbolNext else VolumeCommand.SymbolPrev)
                    }
                }
                return true
            }

            KeyEvent.ACTION_UP -> {
                val longHandled = if (isDownKey) volDownLongHandled else volUpLongHandled
                if (isDownKey) volDownPressed = false else volUpPressed = false

                if (bothComboTriggered) {
                    if (!volUpPressed && !volDownPressed) {
                        bothComboTriggered = false
                    }
                    return true
                }

                if (!longHandled && volumePagingEnabled) {
                    if (isAutoScrolling) {
                        cancelPendingDownTap?.invoke()
                        cancelPendingDownTap = null
                        onCommand(if (isDownKey) VolumeCommand.SlowDownAutoScroll else VolumeCommand.SpeedUpAutoScroll)
                    } else if (isDownKey) {
                        if (!doublePressAutoScrollEnabled) {
                            lastVolDownTapMs = 0L
                            cancelPendingDownTap?.invoke()
                            cancelPendingDownTap = null
                            onCommand(if (invertKeys) VolumeCommand.PagePrev else VolumeCommand.PageNext)
                        } else {
                            val now = timeProvider()
                            if (now - lastVolDownTapMs <= DOUBLE_PRESS_WINDOW_MS) {
                                lastVolDownTapMs = 0L
                                cancelPendingDownTap?.invoke()
                                cancelPendingDownTap = null
                                onCommand(VolumeCommand.ToggleAutoScroll)
                            } else {
                                lastVolDownTapMs = now
                                val cmd = if (invertKeys) VolumeCommand.PagePrev else VolumeCommand.PageNext
                                scheduleSingleDownTap {
                                    lastVolDownTapMs = 0L
                                    onCommand(cmd)
                                }
                            }
                        }
                    } else {
                        lastVolDownTapMs = 0L
                        cancelPendingDownTap?.invoke()
                        cancelPendingDownTap = null
                        onCommand(if (invertKeys) VolumeCommand.PageNext else VolumeCommand.PagePrev)
                    }
                }
                return true
            }
        }
        return false
    }
}
