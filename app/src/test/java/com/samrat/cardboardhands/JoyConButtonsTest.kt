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

}
