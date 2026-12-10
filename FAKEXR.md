# FakeXR controller mode

Open **PhoneXR → Settings → Controls → FakeXR** and pair a conventional Bluetooth or USB gamepad. Enable the PhoneXR Joy-Con accessibility service to let PhoneXR read its buttons while a VR game is in front. FakeXR is off by default.

- **Sticks move hands:** each stick moves one virtual hand on a plane in front of the viewer. Stick values are not sent to the game for locomotion.
- **Sticks for movement:** both virtual hands rest around the gamepad's shared position, and both sticks continue to reach the VR game. The game's own bindings decide what they do.
- **Track marker 0 (Full edition):** print `markers/joycon_markers_A4.pdf` at actual size and attach marker **0** to the center of the gamepad where the phone's outward camera can see it. Both hands follow that marker with a small side offset. When the marker is lost, both hands return to the fixed forward pose. Lite does not include marker tracking.

A standard gamepad reports buttons and sticks, not its location. Marker tracking provides an approximate shared pose; it does not track either real hand independently. Some games need separate tracked controllers and may reject or ignore this input.

Games already classified as OpenXR, Quest/Gear VR, or Daydream/Cardboard are launched through their declared immersive activity when present. Original headset builds may still need PhoneXR's existing patch or runtime path and may not run on a phone. Ordinary Android games use PhoneXR's existing Cinema virtual display or VR app windows; they remain flat games on a VR screen rather than becoming native stereoscopic VR.

## Galaxy S25 smoke test (Full debug)

Build from the latest Latitude review branch with
`./gradlew :app:testFullDebugUnitTest :app:assembleFullDebug --no-daemon`.
The APK is at `app/build/outputs/apk/full/debug/app-full-debug.apk`.
The default branch does not yet include changes that are still in the review stack.

1. **Controller input:** Pair a Bluetooth or USB gamepad and enable the input service.
   In each FakeXR mode, hold LT/RT (L2/R2) while moving both sticks. Each trigger
   should stay held until released. Slowly roll a stick out from center and check
   that the response starts smoothly. Disconnect with a trigger held or a stick
   deflected; input should return to neutral, then work again after reconnecting.
2. **Tracking:** With marker 0 enabled, cover and uncover the marker to check the
   transition between the fixed fallback pose and the camera-assisted pose. Without
   a marker, stick movement alone is not evidence of physical tracking.
3. **Native XR vs. virtual screen:** Try a known OpenXR title and any Quest or other
   XR title you can legally install. Record whether the native attempt reaches a
   stereoscopic scene, and whether head and controller input respond. Try a regular
   Android game separately and confirm it opens on a flat virtual screen.
4. **English UI:** Check Settings, the VR keyboard and tracking notification, then
   trigger an in-headset store error. Note the exact screen if text falls back to Russian.

For a failed check, note the APK commit or CI run, Android/One UI version, controller
model and connection type, FakeXR mode, and the title/version if applicable. Include
the exact error or the last visible screen. A passing desktop build is not a
substitute for these device checks.
