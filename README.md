# Youtube

Native Android YouTube viewer prototype for RayNeo X-Series glasses.

The app is sized for the RayNeo X-Series display target (`640x480`, up to 60 Hz) and uses:

- Voice search through Deepgram
- YouTube Data API v3 search results in a 3-column grid
- Double tap to open the selected video
- Single tap while watching to pause/resume
- Double tap while watching to exit back to search
- Swipe right/left while watching to seek forward/back 15 seconds
- Long press anywhere to leave the app and return to the RayNeo launcher
- YouTube iframe playback with `small` quality requested for the glasses display

## Setup

1. Install Android Studio and the Android SDK. RayNeo's current X-Series docs recommend Android Studio Otter 2 Feature Drop `2025.2.2` or newer.
2. Copy the example config:

   ```sh
   cp local.properties.example local.properties
   ```

3. Add YouTube Data API v3 and Deepgram keys:

   ```properties
   sdk.dir=/Users/your_user/Library/Android/sdk
   YOUTUBE_API_KEY=your_key_here
   DEEPGRAM_API_KEY=your_key_here
   ```

4. Build or install:

   ```sh
   ./gradlew assembleDebug
   ./gradlew installDebug
   ```

## RayNeo Notes

The manifest includes the launcher metadata RayNeo documents for X-Series apps:

```xml
<meta-data android:name="com.rayneo.mercury.app" android:value="true" />
```

The code is intentionally dependency-light and compiles without the RayNeo ARSDK AAR. For production glasses behavior, add the current RayNeo ARSDK AAR from the X-Series `ARDK Download` docs into `app/libs/`, then wire the SDK event stream into `RayneoGestureBridge`:

- `TempleAction.Click` -> `RayneoGestureBridge.click(...)`
- `TempleAction.DoubleClick` -> `RayneoGestureBridge.doubleClick(...)`
- `TempleAction.SlideForward` -> `RayneoGestureBridge.slideForward(...)`
- `TempleAction.SlideBackward` -> `RayneoGestureBridge.slideBackward(...)`

RayNeo's docs also recommend `BaseMirrorActivity` / `BindingPair` for binocular UI fusion. This prototype stays plain Android because the vendor AAR is not checked into this repo. When the AAR is available, move `MainActivity` under RayNeo's `BaseMirrorActivity` and mirror the WebView/video surface using the current SDK video mirroring component.

## Input Model

Plain Android touch and DPAD input work out of the box:

- Touch/click a grid card to select it
- Double tap a grid card, press Enter, or press DPAD center to open it
- Use DPAD or horizontal swipes to move selection
- In playback, tap/Enter/DPAD center toggles pause, horizontal swipes seek, and double tap/Back exits video
- Hold/long-press to exit the app
