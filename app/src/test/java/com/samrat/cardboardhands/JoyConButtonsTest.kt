package com.samrat.cardboardhands

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class JoyConButtonsTest {
    @Test fun standardAndroidRightStickKeepsZRz() {
        val axes = setOf(MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY)
        assertEquals(MotionEvent.AXIS_Z to MotionEvent.AXIS_RZ, JoyConButtons.rightStickAxes { it in axes })
    }

    @Test fun alternateRightStickUsesRxRyWhenStandardAxesAreMissing() {
        val axes = setOf(MotionEvent.AXIS_RX, MotionEvent.AXIS_RY)
        assertEquals(MotionEvent.AXIS_RX to MotionEvent.AXIS_RY, JoyConButtons.rightStickAxes { it in axes })
    }

    @Test fun triggerRangesAreNormalizedBeforeMapping() {
        assertEquals(0f, JoyConButtons.normalizeTrigger(-1f, -1f, 1f), .0001f)
        assertEquals(.5f, JoyConButtons.normalizeTrigger(0f, -1f, 1f), .0001f)
        assertEquals(1f, JoyConButtons.normalizeTrigger(1f, -1f, 1f), .0001f)
        assertEquals(.75f, JoyConButtons.normalizeTrigger(.75f, 0f, 1f), .0001f)
    }

    @Test fun triggerHysteresisPreventsThresholdChatter() {
        assertEquals(false, JoyConButtons.triggerPressed(false, .54f))
        assertEquals(true, JoyConButtons.triggerPressed(false, .55f))
        assertEquals(true, JoyConButtons.triggerPressed(true, .41f))
        assertEquals(false, JoyConButtons.triggerPressed(true, .39f))
    }

    @Test fun radialDeadzoneCentersSmallStickNoise() {
        val stick = JoyConButtons.stickWithDeadzone(.08f, -.08f)
        assertEquals(0f, stick[0], .0001f)
        assertEquals(0f, stick[1], .0001f)
    }

    @Test fun radialDeadzoneRescalesRemainingTravelSmoothly() {
        val threshold = JoyConButtons.stickWithDeadzone(.12f, 0f)
        assertEquals(0f, threshold[0], .0001f)
        assertEquals(0f, threshold[1], .0001f)

        val half = JoyConButtons.stickWithDeadzone(.56f, 0f)
        assertEquals(.5f, half[0], .0001f)
        assertEquals(0f, half[1], .0001f)
    }

    @Test fun radialDeadzonePreservesDiagonalDirectionAndCircularLimit() {
        val stick = JoyConButtons.stickWithDeadzone(1f, 1f)
        assertEquals(stick[0], stick[1], .0001f)
        assertEquals(1f, kotlin.math.sqrt(stick[0] * stick[0] + stick[1] * stick[1]), .0001f)
    }

    @Test fun neutralMotionDoesNotReleaseAHeldTriggerKeyOrOtherAction() {
        val state = JoyConButtons.ButtonState()
        state.key(0, JoyConButtons.TRIGGER, true)
        state.key(0, JoyConButtons.PRIMARY, true)

        state.axisTrigger(0, 0f)
        assertEquals(JoyConButtons.TRIGGER or JoyConButtons.PRIMARY, state.mask(0))
        // A digital press must not lower the activation threshold of the analogue source.
        state.axisTrigger(0, .45f)
        state.key(0, JoyConButtons.TRIGGER, false)

        assertEquals(JoyConButtons.PRIMARY, state.mask(0))
    }

    @Test fun triggerKeyReleaseDoesNotClearAnActiveAxis() {
        val state = JoyConButtons.ButtonState()
        state.axisTrigger(1, .7f)
        state.key(1, JoyConButtons.TRIGGER, true)
        state.key(1, JoyConButtons.TRIGGER, false)
        state.axisTrigger(1, .45f)

        assertEquals(0, state.mask(0))
        assertEquals(JoyConButtons.TRIGGER, state.mask(1))
        state.axisTrigger(1, 0f)
        assertEquals(0, state.mask(1))
    }

    @Test fun controllerResetClearsBothTriggerSources() {
        val state = JoyConButtons.ButtonState()
        state.key(0, JoyConButtons.TRIGGER, true)
        state.axisTrigger(1, .8f)

        state.clear()

        assertEquals(0, state.mask(0))
        assertEquals(0, state.mask(1))
    }
}
