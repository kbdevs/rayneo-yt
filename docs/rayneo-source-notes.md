# RayNeo Source Notes

Checked against RayNeo X-Series docs on 2026-06-05:

- Device Introduction: RayNeo X3 Pro and X2 list `640x480` resolution and up to `60Hz`.
- Device Introduction: X3 Pro supports temple touch, voice, watch/phone interaction; X2 supports temple touch, smart ring, voice.
- Android SDK overview: X-Series glasses run a full Android 12 stack.
- Quick Start: apps need `<meta-data android:name="com.rayneo.mercury.app" android:value="true" />` to appear in the glasses launcher.
- Touch Events & Event Response: temple TP input is dispatched as `MotionEvent`, converted by `TouchDispatcher`, and exposed as gestures such as single tap, double tap, and slide through `CommonTouchCallback` / `TempleAction`.
- Binocular Display: production X-Series apps should use `BaseMirrorActivity` / `BindingPair`; video surfaces need the SDK mirroring component.
