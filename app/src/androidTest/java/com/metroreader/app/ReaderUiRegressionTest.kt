package com.metroreader.app

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.metroreader.core.design.MetroReaderTheme
import com.metroreader.feature.handsfree.TouchLockOverlay
import com.metroreader.feature.handsfree.VolumeCommand
import com.metroreader.feature.handsfree.VolumeKeyController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderUiRegressionTest {

    @get:Rule(order = 0)
    val activityRule = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    @Test
    fun mainActivity_hasNoEditableTextFieldsByDefault() {
        val editableMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val editableNodes = activityRule.onAllNodes(editableMatcher).fetchSemanticsNodes()
        assertTrue("Reading/Library UI must contain zero editable text fields", editableNodes.isEmpty())
    }

    @Test
    fun touchLockOverlay_blocksTouchesUntilHeldForUnlock() {
        var clicks = 0
        var locked by mutableStateOf(true)
        var clickCountState by mutableIntStateOf(0)

        composeRule.setContent {
            MetroReaderTheme {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(onClick = {
                        clicks++
                        clickCountState = clicks
                    }) {
                        Text("Target Button $clickCountState")
                    }
                    if (locked) {
                        TouchLockOverlay(onUnlock = { locked = false })
                    }
                }
            }
        }

        // While locked, tapping the underlying button must not register
        composeRule.onNodeWithText("Target Button 0").performClick()
        assertEquals(0, clicks)

        // Holding the lock badge for >1.5s unlocks
        composeRule.onNodeWithText("Touch locked • Hold 1.5s or press both Vol keys")
            .performTouchInput {
                longClick(durationMillis = 1750L)
            }
        composeRule.waitForIdle()
        assertEquals(false, locked)

        // Now taps pass through
        composeRule.onNodeWithText("Target Button 0").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun volumeKeyController_handlesRealAndroidKeyEvents() {
        val commands = mutableListOf<VolumeCommand>()
        val controller = VolumeKeyController(
            delayScheduler = { _, action ->
                action()
                val noop: () -> Unit = {}
                noop
            },
            onCommand = { commands.add(it) }
        ).apply { isActive = true }

        assertTrue(controller.handleKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
        assertTrue(controller.handleKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN)))
        assertTrue(controller.handleKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
        assertTrue(controller.handleKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_UP)))

        assertEquals(listOf(VolumeCommand.PageNext, VolumeCommand.PagePrev), commands)
    }
}
