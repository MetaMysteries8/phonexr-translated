package com.samrat.cardboardhands

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import java.util.concurrent.atomic.AtomicIntegerArray

/** Joy-Con state shared between the accessibility filter and the hand-tracking service. */
object JoyConButtons {
    const val PRIMARY = 1
    const val SECONDARY = 1 shl 1
    const val TRIGGER = 1 shl 2
    const val SQUEEZE = 1 shl 3
    const val MENU = 1 shl 4
    const val STICK_CLICK = 1 shl 5
    const val SYSTEM = 1 shl 6

    /** Live state of one Joy-Con, used by the settings screen to show what is arriving. */
    data class Live(
        val connected: Boolean,
        /** Bits of the VR inputs currently pressed. */
        val buttons: Int,
        /** Bits over Settings.KNOWN_KEYS: which physical buttons are held. */
        val rawKeys: Int,
        val stickX: Float,
        val stickY: Float
    )

    private val buttonState = ButtonState()
    private val rawMasks = AtomicIntegerArray(2)
    // Motion events and tracking frames arrive on different threads. Publish each axis pair together.
    @Volatile private var leftStick = floatArrayOf(0f, 0f)
    @Volatile private var rightStick = floatArrayOf(0f, 0f)
    @Volatile private var bindings: Map<Int, Settings.Action> = Settings.defaults().bindings
    /** While set, key presses are reported here instead of being turned into VR buttons. */
    @Volatile private var learner: ((keyCode: Int, left: Boolean) -> Unit)? = null

    fun mask(left: Boolean): Int = buttonState.mask(if (left) 0 else 1)

    fun stick(left: Boolean): FloatArray = if (left) leftStick else rightStick

    fun live(left: Boolean): Live {
        val slot = if (left) 0 else 1
        val stick = stick(left)
        return Live(connected(left), buttonState.mask(slot), rawMasks.get(slot), stick[0], stick[1])
    }

    fun apply(state: Settings.State) {
        bindings = state.bindings
        clear()
    }

    /** Puts the filter into "press a button" mode for the settings screen. */
    fun learn(callback: ((keyCode: Int, left: Boolean) -> Unit)?) {
        learner = callback
        clear()
    }

    /**
     * Any controller PhoneXR can play VR with: a Joy-Con, a DualShock, an Xbox pad or a no-name one
     * from a marketplace. They all speak the same gamepad language to Android, so they are all let
     * in; what differs is which hand a button belongs to.
     */
    fun isController(device: InputDevice?): Boolean {
        device ?: return false
        if (isJoyCon(device)) return true
        if (device.isVirtual) return false
        val sources = device.sources
        val gamepad = sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
        val joystick = sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        return gamepad || joystick
    }

    /**
     * Which hand a button belongs to. A Joy-Con is already one hand's worth; a single gamepad plays
     * both, so its left side (X, Y, L, ZL, left stick) is the left hand and its right side the right.
     */
    fun handOf(device: InputDevice, keyCode: Int): Boolean {
        if (isJoyCon(device)) return isLeft(device)
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
            else -> false
        }
    }

    fun isJoyCon(device: InputDevice?): Boolean {
        device ?: return false
        val name = device.name.lowercase()
        return name.contains("joy-con") || name.contains("joycon") ||
            (device.vendorId == 0x057e && (device.productId == 0x2006 || device.productId == 0x2007))
    }

    fun isLeft(device: InputDevice): Boolean {
        val name = device.name.lowercase()
        return device.productId == 0x2006 || name.contains("left") || name.contains("(l)")
    }

    /** A Joy-Con of that side, or any other controller — one pad stands for both hands. */
    fun connected(left: Boolean): Boolean = InputDevice.getDeviceIds().any { id ->
        val device = InputDevice.getDevice(id) ?: return@any false
        if (isJoyCon(device)) isLeft(device) == left else isController(device)
    }

    /** Names of the controllers plugged in or paired, for the settings screen. */
    fun names(): List<String> = InputDevice.getDeviceIds().toList().mapNotNull { id ->
        InputDevice.getDevice(id)?.takeIf { isController(it) }?.name
    }.distinct()

    /** A conventional gamepad has no intrinsic tracked position. */
    fun hasConventionalGamepad(): Boolean = InputDevice.getDeviceIds().any { id ->
        InputDevice.getDevice(id)?.let { isController(it) && !isJoyCon(it) } == true
    }

    /** Returns true when the event came from a controller, so the game never sees it. */
    fun onKey(event: KeyEvent): Boolean {
        val device = InputDevice.getDevice(event.deviceId)
        if (!isController(device)) return false
        val left = handOf(device!!, event.keyCode)
        val slot = if (left) 0 else 1
        val rawBit = Settings.KNOWN_KEYS.indexOf(event.keyCode).takeIf { it >= 0 }?.let { 1 shl it } ?: 0
        if (rawBit != 0) {
            val pressedNow = event.action != KeyEvent.ACTION_UP
            while (true) {
                val current = rawMasks.get(slot)
                val next = if (pressedNow) current or rawBit else current and rawBit.inv()
                if (rawMasks.compareAndSet(slot, current, next)) break
            }
        }
        val teacher = learner
        if (teacher != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) teacher(event.keyCode, left)
            return true
        }
        val bit = bindings[event.keyCode]?.bit ?: return true
        if (bit == 0) return true
        val pressed = event.action != KeyEvent.ACTION_UP
        buttonState.key(slot, bit, pressed)
        return true
    }

    /**
     * Sticks arrive as joystick axes. A gamepad holds both of them at once; a single Joy-Con is held
     * sideways, so its axes are swapped and turned.
     */
    fun onMotion(event: MotionEvent): Boolean {
        val device = InputDevice.getDevice(event.deviceId)
        if (!isController(device)) return false
        if (!isJoyCon(device)) return onGamepadMotion(event)
        val left = isLeft(device!!)
        val rawX: Float
        val rawY: Float
        if (left) {
            rawX = event.getAxisValue(MotionEvent.AXIS_X)
            rawY = event.getAxisValue(MotionEvent.AXIS_Y)
        } else {
            rawX = event.getAxisValue(MotionEvent.AXIS_Z)
            rawY = event.getAxisValue(MotionEvent.AXIS_RZ)
        }
        // Sideways: the stick's own up is the player's left on the left Joy-Con, right on the right one.
        val turn = if (left) 1f else -1f
        val stick = stickWithDeadzone(-rawY * turn, rawX * turn)
        if (left) leftStick = stick else rightStick = stick
        return true
    }

    /**
     * One gamepad for both hands: the left stick is the left hand, the right stick the right one.
     * Many pads (DualShock above all) only report their triggers as axes, so those become presses.
     */
    private fun onGamepadMotion(event: MotionEvent): Boolean {
        leftStick = stickWithDeadzone(
            event.getAxisValue(MotionEvent.AXIS_X),
            -event.getAxisValue(MotionEvent.AXIS_Y)
        )
        val (rightX, rightY) = rightStickAxes { event.device?.getMotionRange(it) != null }
        rightStick = stickWithDeadzone(
            event.getAxisValue(rightX),
            -event.getAxisValue(rightY)
        )
        buttonState.axisTrigger(0, triggerValue(event, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE))
        buttonState.axisTrigger(1, triggerValue(event, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS))
        return true
    }

    /**
     * Controllers use both 0..1 and -1..1 trigger ranges. Normalize the advertised range before
     * combining modern L/R trigger axes with the legacy brake/gas fallback.
     */
    private fun triggerValue(event: MotionEvent, primaryAxis: Int, fallbackAxis: Int): Float {
        fun value(axis: Int): Float {
            val range = event.device?.getMotionRange(axis) ?: return 0f
            return normalizeTrigger(event.getAxisValue(axis), range.min, range.max)
        }
        return maxOf(value(primaryAxis), value(fallbackAxis))
    }

    /**
     * Keep key and analogue trigger state independent. Store both in one atomic value per hand
     * so readers see a single snapshot, and translate the private axis bit only when publishing.
     */
    internal class ButtonState {
        private val state = AtomicIntegerArray(2)

        fun mask(slot: Int): Int {
            val current = state.get(slot)
            val trigger = if (current and AXIS_TRIGGER != 0) TRIGGER else 0
            return (current and AXIS_TRIGGER.inv()) or trigger
        }

        fun key(slot: Int, bit: Int, pressed: Boolean) = update(slot, bit) { pressed }

        fun axisTrigger(slot: Int, value: Float) =
            update(slot, AXIS_TRIGGER) { wasPressed -> triggerPressed(wasPressed, value) }

        private inline fun update(slot: Int, bit: Int, pressed: (Boolean) -> Boolean) {
            while (true) {
                val current = state.get(slot)
                val next = if (pressed(current and bit != 0)) current or bit else current and bit.inv()
                if (state.compareAndSet(slot, current, next)) return
            }
        }

        fun clear() {
            state.set(0, 0)
            state.set(1, 0)
        }

        private companion object {
            const val AXIS_TRIGGER = 1 shl 30
        }
    }

    internal fun normalizeTrigger(value: Float, min: Float, max: Float): Float =
        if (max > min) ((value - min) / (max - min)).coerceIn(0f, 1f)
        else value.coerceIn(0f, 1f)

    internal fun triggerPressed(wasPressed: Boolean, value: Float): Boolean =
        if (wasPressed) value >= .40f else value >= .55f

    /**
     * Apply one circular deadzone to a stick, then rescale the remaining travel back to 0..1.
     * This preserves direction, avoids square diagonal response, and removes the old 0-to-12% jump.
     */
    internal fun stickWithDeadzone(x: Float, y: Float, deadzone: Float = .12f): FloatArray {
        val limitedX = x.coerceIn(-1f, 1f)
        val limitedY = y.coerceIn(-1f, 1f)
        val magnitude = kotlin.math.sqrt(limitedX * limitedX + limitedY * limitedY)
        val threshold = deadzone.coerceIn(0f, .99f)
        if (magnitude <= threshold || magnitude == 0f) return floatArrayOf(0f, 0f)

        val scaledMagnitude = ((magnitude.coerceAtMost(1f) - threshold) / (1f - threshold))
            .coerceIn(0f, 1f)
        val scale = scaledMagnitude / magnitude
        return floatArrayOf(limitedX * scale, limitedY * scale)
    }

    /** Standard Android pads use Z/RZ; some drivers expose the second stick as RX/RY. */
    internal fun rightStickAxes(hasAxis: (Int) -> Boolean): Pair<Int, Int> = when {
        hasAxis(MotionEvent.AXIS_Z) && hasAxis(MotionEvent.AXIS_RZ) -> MotionEvent.AXIS_Z to MotionEvent.AXIS_RZ
        hasAxis(MotionEvent.AXIS_RX) && hasAxis(MotionEvent.AXIS_RY) -> MotionEvent.AXIS_RX to MotionEvent.AXIS_RY
        else -> MotionEvent.AXIS_Z to MotionEvent.AXIS_RZ
    }

    fun clear() {
        buttonState.clear()
        rawMasks.set(0, 0)
        rawMasks.set(1, 0)
        leftStick = floatArrayOf(0f, 0f)
        rightStick = floatArrayOf(0f, 0f)
    }
}
