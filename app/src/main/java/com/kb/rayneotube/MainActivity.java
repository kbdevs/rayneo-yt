package com.kb.rayneotube;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity implements RayneoGestureBridge.Receiver, SensorEventListener {
    private static final String TAG = "RayneoTube";
    private static final int REQUEST_RECORD_AUDIO = 42;
    private static final int GRID_COLUMNS = 3;
    private static final int MAX_RESULTS = 12;
    private static final int RAYNEO_EYE_WIDTH_DP = 640;
    private static final int RAYNEO_EYE_HEIGHT_DP = 480;
    private static final int COMFORT_MAX_WIDTH_DP = 560;
    private static final int COMFORT_MAX_HEIGHT_DP = 380;
    private static final int PLAYER_3DOF_EXTRA_WIDTH_DP = 0;
    private static final int PLAYER_3DOF_EXTRA_HEIGHT_DP = 0;
    private static final int PLAYER_3DOF_MAX_PAN_X_DP = 0;
    private static final int PLAYER_3DOF_MAX_PAN_Y_DP = 0;
    private static final int STEREO_PARALLAX_DP = 0;
    private static final int COLOR_BG = 0xFF000000;
    private static final int COLOR_PANEL = 0xFF000000;
    private static final int COLOR_PANEL_SELECTED = 0xFFFFFFFF;
    private static final int COLOR_STROKE = 0xFFB8B8B8;
    private static final int COLOR_ACCENT = 0xFFFFFFFF;
    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_MUTED = 0xFFB8B8B8;
    private static final int COLOR_DIM_STROKE = 0xFF555555;
    private static final String YOUTUBE_QUALITY = "small";
    private static final int PLAYER_SEEK_SECONDS = 15;
    private static final int TEXT_SEARCH_SP = 21;
    private static final int TEXT_BODY_SP = 18;
    private static final int TEXT_STATUS_SP = 18;
    private static final int VOICE_SAMPLE_RATE = 16_000;
    private static final int VOICE_MAX_MS = 8_000;
    private static final int VOICE_MIN_MS = 1_000;
    private static final int VOICE_NO_SPEECH_MS = 4_000;
    private static final int VOICE_SILENCE_AFTER_SPEECH_MS = 1_400;
    private static final int VOICE_RMS_MIN_THRESHOLD = 450;
    private static final String PLAYER_BASE_URL = "https://rayneo-tube.local/player.html";
    private static final String PLAYER_ORIGIN = "https://rayneo-tube.local";
    private static final String PLAYER_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(5);
    private final YouTubeSearchClient searchClient = new YouTubeSearchClient();
    private final DeepgramVoiceClient voiceClient = new DeepgramVoiceClient();
    private ThumbnailLoader thumbnailLoader;

    private FrameLayout root;
    private LinearLayout searchShell;
    private EditText searchInput;
    private TextView statusText;
    private GridLayout videoGrid;
    private ScrollView resultsScrollView;
    private ProgressBar searchProgress;
    private GestureDetector activityGestureDetector;
    private SensorManager sensorManager;
    private Sensor rotationVectorSensor;
    private AudioManager audioManager;
    private volatile AudioRecord voiceRecorder;

    private final List<VideoItem> videos = new ArrayList<>();
    private final List<EditText> searchInputs = new ArrayList<>();
    private final List<TextView> statusTexts = new ArrayList<>();
    private final List<View> statusRows = new ArrayList<>();
    private final List<GridLayout> videoGrids = new ArrayList<>();
    private final List<ScrollView> resultsScrollViews = new ArrayList<>();
    private final List<View> resultFadeViews = new ArrayList<>();
    private final List<ProgressBar> searchProgressBars = new ArrayList<>();
    private final List<WebView> playerWebViews = new ArrayList<>();
    private final List<View> playerContentViews = new ArrayList<>();
    private final float[] rotationMatrix = new float[9];
    private final float[] orientationAngles = new float[3];
    private int selectedIndex = 0;
    private boolean playerMode = false;
    private WebView playerWebView;
    private boolean playerPlaying = false;
    private boolean headTrackingActive = false;
    private boolean headZeroSet = false;
    private boolean listeningForVoice = false;
    private volatile boolean voiceCancelRequested = false;
    private String lastSearchQuery = "";
    private float zeroYaw = 0f;
    private float zeroPitch = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        enterImmersiveMode();

        thumbnailLoader = new ThumbnailLoader(executor, mainHandler);
        activityGestureDetector = new GestureDetector(this, new ActivityGestureListener());
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);

        root = new FrameLayout(this);
        root.setBackgroundColor(COLOR_BG);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        setContentView(root);
        showSearch();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
    }

    @Override
    protected void onPause() {
        cancelVoiceSearch();
        stopHeadTracking();
        super.onPause();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (activityGestureDetector != null) {
            activityGestureDetector.onTouchEvent(event);
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_SCROLL) {
            float horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL);
            float vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (playerMode && Math.abs(horizontal) > 0.1f && Math.abs(horizontal) >= Math.abs(vertical)) {
                if (horizontal < 0) {
                    seekPlayback(-PLAYER_SEEK_SECONDS);
                } else {
                    seekPlayback(PLAYER_SEEK_SECONDS);
                }
                return true;
            }
            if (playerMode) {
                return super.onGenericMotionEvent(event);
            }
            if (Math.abs(horizontal) > 0.1f || Math.abs(vertical) > 0.1f) {
                if (Math.abs(horizontal) >= Math.abs(vertical)) {
                    if (horizontal < 0) {
                        RayneoGestureBridge.slideBackward(this);
                    } else {
                        RayneoGestureBridge.slideForward(this);
                    }
                } else if (vertical < 0) {
                    moveSelection(GRID_COLUMNS);
                } else {
                    moveSelection(-GRID_COLUMNS);
                }
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Log.d(TAG, "keyDown keyCode=" + keyCode + " playerMode=" + playerMode);
        if (playerMode) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_PAGE_DOWN
                || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
                || keyCode == KeyEvent.KEYCODE_FORWARD) {
                seekPlayback(PLAYER_SEEK_SECONDS);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_PAGE_UP
                || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                seekPlayback(-PLAYER_SEEK_SECONDS);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_BUTTON_A
                || keyCode == KeyEvent.KEYCODE_SPACE) {
                togglePlayback();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
                exitPlayer();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            moveSelection(1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            moveSelection(-1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            moveSelection(GRID_COLUMNS);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            moveSelection(-GRID_COLUMNS);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_PAGE_DOWN
            || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
            || keyCode == KeyEvent.KEYCODE_FORWARD
            || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            moveSelection(1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_PAGE_UP
            || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS
            || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            moveSelection(-1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
            || keyCode == KeyEvent.KEYCODE_ENTER
            || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            || keyCode == KeyEvent.KEYCODE_BUTTON_A
            || keyCode == KeyEvent.KEYCODE_SPACE) {
            activateSearchMode();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_SEARCH) {
            startVoiceSearch();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (playerMode) {
            exitPlayer();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        cancelVoiceSearch();
        stopHeadTracking();
        destroyPlayer();
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onTempleClick() {
        Log.d(TAG, "temple click playerMode=" + playerMode + " videos=" + videos.size());
        if (playerMode) {
            togglePlayback();
        } else if (selectedIndex < 0) {
            activateSearchMode();
        }
    }

    @Override
    public void onTempleDoubleClick() {
        Log.d(TAG, "temple doubleClick playerMode=" + playerMode + " videos=" + videos.size());
        if (playerMode) {
            exitPlayer();
        } else {
            activateSearchMode();
        }
    }

    @Override
    public void onTempleSlideForward() {
        Log.d(TAG, "temple slideForward videos=" + videos.size());
        if (playerMode) {
            seekPlayback(PLAYER_SEEK_SECONDS);
        } else {
            moveSelection(1);
        }
    }

    @Override
    public void onTempleSlideBackward() {
        Log.d(TAG, "temple slideBackward videos=" + videos.size());
        if (playerMode) {
            seekPlayback(-PLAYER_SEEK_SECONDS);
        } else {
            moveSelection(-1);
        }
    }

    private void showSearch() {
        playerMode = false;
        stopHeadTracking();
        destroyPlayer();
        root.removeAllViews();
        clearSearchMirrors();
        if (videos.isEmpty()) {
            selectedIndex = -1;
        } else if (selectedIndex >= videos.size()) {
            selectedIndex = 0;
        }

        int eyeCount = stereoEyeCount();
        for (int eyeIndex = 0; eyeIndex < eyeCount; eyeIndex++) {
            FrameLayout eyeRoot = createEyeRoot(eyeIndex, eyeCount);
            root.addView(eyeRoot);
            buildSearchPane(eyeRoot, eyeIndex == 0);
        }
        assignPrimarySearchRefs();
        updateSearchSelectionVisual();
        updateResultsSpacing();
        updateResultFadeVisibility();

        if (videos.isEmpty()) {
            setStatus("Search selected.");
        } else {
            renderVideos();
        }
        root.requestFocus();
    }

    private void assignPrimarySearchRefs() {
        if (!searchInputs.isEmpty()) {
            searchInput = searchInputs.get(0);
        }
        if (!statusTexts.isEmpty()) {
            statusText = statusTexts.get(0);
        }
        if (!videoGrids.isEmpty()) {
            videoGrid = videoGrids.get(0);
        }
        if (!resultsScrollViews.isEmpty()) {
            resultsScrollView = resultsScrollViews.get(0);
        }
        if (!searchProgressBars.isEmpty()) {
            searchProgress = searchProgressBars.get(0);
        }
    }

    private void clearSearchMirrors() {
        searchInputs.clear();
        statusTexts.clear();
        statusRows.clear();
        videoGrids.clear();
        resultsScrollViews.clear();
        resultFadeViews.clear();
        searchProgressBars.clear();
        searchShell = null;
        searchInput = null;
        statusText = null;
        videoGrid = null;
        resultsScrollView = null;
        searchProgress = null;
    }

    private void buildSearchPane(FrameLayout eyeRoot, boolean primaryPane) {
        searchShell = new LinearLayout(this);
        searchShell.setOrientation(LinearLayout.VERTICAL);
        searchShell.setPadding(dp(16), dp(14), dp(16), dp(12));
        searchShell.setBackgroundColor(COLOR_BG);
        searchShell.setFocusable(false);
        FrameLayout.LayoutParams shellParams = new FrameLayout.LayoutParams(
            comfortViewportWidth(),
            comfortViewportHeight(),
            Gravity.CENTER
        );
        eyeRoot.addView(searchShell, shellParams);

        LinearLayout searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBaselineAligned(false);
        searchShell.addView(searchBar, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(48)
        ));

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setFocusable(false);
        searchInput.setFocusableInTouchMode(false);
        searchInput.setCursorVisible(false);
        searchInput.setShowSoftInputOnFocus(false);
        searchInput.setTextColor(COLOR_TEXT);
        searchInput.setHintTextColor(COLOR_MUTED);
        searchInput.setTextSize(TEXT_SEARCH_SP);
        searchInput.setHint("Search YouTube");
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        searchInput.setPadding(dp(14), 0, dp(14), 0);
        searchInput.setBackground(inputBackground(false));
        GestureDetector searchGestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent event) {
                selectSearchField();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                selectSearchField();
                return true;
            }
        });
        searchInput.setOnTouchListener((view, event) -> {
            boolean handled = searchGestureDetector.onTouchEvent(event);
            if (event.getAction() == MotionEvent.ACTION_UP && handled) {
                view.performClick();
            }
            return handled;
        });
        searchInput.setOnClickListener(view -> selectSearchField());
        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (actionId == EditorInfo.IME_ACTION_SEARCH || enter) {
                runSearchFromInput();
                return true;
            }
            return false;
        });
        searchBar.addView(searchInput, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));
        searchInputs.add(searchInput);

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        searchShell.addView(statusRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(36)
        ));
        statusRows.add(statusRow);

        statusText = new TextView(this);
        statusText.setTextColor(COLOR_MUTED);
        statusText.setTextSize(TEXT_STATUS_SP);
        statusText.setGravity(Gravity.CENTER_VERTICAL);
        statusText.setIncludeFontPadding(false);
        statusText.setSingleLine(true);
        statusRow.addView(statusText, new LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.MATCH_PARENT,
            1
        ));
        statusTexts.add(statusText);

        searchProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        searchProgress.setVisibility(View.GONE);
        statusRow.addView(searchProgress, new LinearLayout.LayoutParams(dp(24), dp(24)));
        searchProgressBars.add(searchProgress);

        FrameLayout resultsFrame = new FrameLayout(this);
        searchShell.addView(resultsFrame, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1
        ));

        resultsScrollView = new ScrollView(this);
        resultsScrollView.setFillViewport(true);
        resultsScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        resultsScrollView.setOnScrollChangeListener((view, scrollX, scrollY, oldScrollX, oldScrollY) ->
            updateResultFadeVisibility()
        );
        resultsFrame.addView(resultsScrollView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        videoGrid = new GridLayout(this);
        videoGrid.setColumnCount(GRID_COLUMNS);
        videoGrid.setUseDefaultMargins(false);
        resultsScrollView.addView(videoGrid, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        resultsScrollViews.add(resultsScrollView);
        videoGrids.add(videoGrid);

        View resultFade = new View(this);
        resultFade.setBackground(bottomFadeBackground());
        resultFade.setVisibility(View.GONE);
        resultFade.setClickable(false);
        resultFade.setFocusable(false);
        FrameLayout.LayoutParams fadeParams = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(52),
            Gravity.BOTTOM
        );
        resultsFrame.addView(resultFade, fadeParams);
        resultFadeViews.add(resultFade);

        if (primaryPane) {
            this.searchShell = searchShell;
            this.searchInput = searchInput;
            this.statusText = statusText;
            this.searchProgress = searchProgress;
            this.resultsScrollView = resultsScrollView;
            this.videoGrid = videoGrid;
        }
    }

    private void runSearchFromInput() {
        String query = currentSearchQuery();
        if (query.isEmpty()) {
            startVoiceSearch();
            return;
        }
        runSearch(query);
    }

    private void runSearch(String query) {
        final String searchQuery = query.trim();
        if (searchQuery.isEmpty()) {
            startVoiceSearch();
            return;
        }
        String apiKey = BuildConfig.YOUTUBE_API_KEY.trim();
        if (apiKey.isEmpty()) {
            setStatus("Missing YOUTUBE_API_KEY in local.properties.");
            return;
        }

        lastSearchQuery = searchQuery;
        setLoading(true);
        setStatus("Searching YouTube...");
        executor.execute(() -> {
            try {
                List<VideoItem> results = searchClient.search(searchQuery, apiKey, MAX_RESULTS);
                mainHandler.post(() -> {
                    videos.clear();
                    videos.addAll(results);
                    selectedIndex = 0;
                    renderVideos();
                    setStatus(results.isEmpty() ? "No videos found." : "Showing " + results.size() + " videos.");
                    setLoading(false);
                });
            } catch (Exception error) {
                mainHandler.post(() -> {
                    setStatus(error.getMessage() == null ? "Search failed." : error.getMessage());
                    setLoading(false);
                });
            }
        });
    }

    private void renderVideos() {
        updateSearchSelectionVisual();
        updateResultsSpacing();
        for (int gridIndex = 0; gridIndex < videoGrids.size(); gridIndex++) {
            GridLayout grid = videoGrids.get(gridIndex);
            grid.removeAllViews();
            int availableWidth = comfortViewportWidth() - dp(32);
            View parent = (View) grid.getParent();
            if (parent != null && parent.getWidth() > 0) {
                availableWidth = parent.getWidth();
            }
            int cardWidth = Math.max(dp(150), (availableWidth - dp(24)) / GRID_COLUMNS);

            for (int i = 0; i < videos.size(); i++) {
                VideoItem video = videos.get(i);
                View card = createVideoCard(video, i, cardWidth);
                grid.addView(card);
                if (selectedIndex >= 0 && i == selectedIndex) {
                    card.requestFocus();
                    ScrollView scrollView = gridIndex < resultsScrollViews.size()
                        ? resultsScrollViews.get(gridIndex)
                        : null;
                    scrollSelectedIntoView(scrollView, card);
                }
            }
        }
        updateResultFadeVisibility();
    }

    private View createVideoCard(VideoItem video, int index, int cardWidth) {
        VideoCardLayout card = new VideoCardLayout();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setPadding(dp(7), dp(7), dp(7), dp(7));
        card.setBackground(cardBackground(index == selectedIndex));
        card.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus && selectedIndex != index) {
                selectVideo(index);
            }
        });

        GestureDetector cardGestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent event) {
                selectVideo(index);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                selectVideo(index);
                openSelectedVideo();
                return true;
            }
        });
        card.setOnTouchListener((view, event) -> {
            boolean handled = cardGestureDetector.onTouchEvent(event);
            if (event.getAction() == MotionEvent.ACTION_UP && handled) {
                view.performClick();
            }
            return handled;
        });
        card.setOnClickListener(view -> selectVideo(index));

        ImageView thumbnail = new ImageView(this);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setBackgroundColor(0xFF1A1A1A);
        card.addView(thumbnail, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(72)
        ));
        thumbnailLoader.load(video.thumbnailUrl, thumbnail);

        TextView title = new TextView(this);
        title.setText(video.title);
        title.setTextColor(index == selectedIndex ? Color.BLACK : COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TEXT_BODY_SP);
        title.setMaxLines(2);
        title.setIncludeFontPadding(false);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(48)
        );
        titleParams.topMargin = dp(7);
        card.addView(title, titleParams);

        TextView channel = new TextView(this);
        channel.setText(video.channel);
        channel.setTextColor(index == selectedIndex ? 0xFF303030 : COLOR_MUTED);
        channel.setTextSize(TEXT_BODY_SP);
        channel.setSingleLine(true);
        channel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams channelParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(28)
        );
        channelParams.topMargin = dp(4);
        card.addView(channel, channelParams);

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = cardWidth;
        params.height = dp(176);
        params.setMargins(dp(4), dp(4), dp(4), dp(8));
        card.setLayoutParams(params);
        return card;
    }

    private void selectVideo(int index) {
        if (index < 0 || index >= videos.size()) {
            return;
        }
        selectedIndex = index;
        renderVideos();
    }

    private void selectSearchField() {
        selectedIndex = -1;
        renderVideos();
        setStatus("Search selected.");
    }

    private void moveSelection(int delta) {
        if (videos.isEmpty()) {
            selectedIndex = -1;
            updateSearchSelectionVisual();
            setStatus("Search selected.");
            return;
        }

        if (selectedIndex < 0) {
            if (delta > 0) {
                selectedIndex = 0;
            } else {
                updateSearchSelectionVisual();
                setStatus("Search selected.");
                return;
            }
        } else {
            int nextIndex = selectedIndex + delta;
            boolean movingAboveFirstRow = delta <= -GRID_COLUMNS && selectedIndex < GRID_COLUMNS;
            boolean movingBeforeFirstCard = nextIndex < 0;
            selectedIndex = movingAboveFirstRow || movingBeforeFirstCard
                ? -1
                : Math.max(0, Math.min(videos.size() - 1, nextIndex));
        }

        renderVideos();
        if (selectedIndex < 0) {
            setStatus("Search selected.");
        } else {
            setStatus((selectedIndex + 1) + "/" + videos.size() + " selected.");
        }
    }

    private void scrollSelectedIntoView(ScrollView scrollView, View selectedCard) {
        if (scrollView == null) {
            return;
        }
        scrollView.post(() -> {
            int top = Math.max(0, selectedCard.getTop() - dp(6));
            scrollView.smoothScrollTo(0, top);
            updateResultFadeVisibility();
        });
    }

    private void activateSearchMode() {
        if (selectedIndex < 0 || videos.isEmpty()) {
            String query = currentSearchQuery();
            if (query.isEmpty() || query.equals(lastSearchQuery)) {
                startVoiceSearch();
            } else {
                runSearch(query);
            }
        } else {
            openSelectedVideo();
        }
    }

    private String currentSearchQuery() {
        for (EditText input : searchInputs) {
            String candidate = input.getText().toString().trim();
            if (!candidate.isEmpty()) {
                return candidate;
            }
        }
        return "";
    }

    private void openSelectedVideo() {
        if (selectedIndex >= 0 && selectedIndex < videos.size()) {
            openVideo(videos.get(selectedIndex));
        }
    }

    private void exitApp() {
        cancelVoiceSearch();
        destroyPlayer();
        moveTaskToBack(true);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void openVideo(VideoItem video) {
        playerMode = true;
        playerPlaying = false;
        headZeroSet = false;
        root.removeAllViews();
        playerWebViews.clear();
        playerContentViews.clear();

        int eyeCount = stereoEyeCount();
        FrameLayout primaryEyeRoot = createEyeRoot(0, eyeCount);
        root.addView(primaryEyeRoot);
        WebView sourcePlayer = addPlayerForEye(primaryEyeRoot, video);
        playerWebView = sourcePlayer;

        if (eyeCount == 2) {
            FrameLayout mirrorEyeRoot = createEyeRoot(1, eyeCount);
            root.addView(mirrorEyeRoot);
            addMirrorForEye(mirrorEyeRoot, sourcePlayer);
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private WebView addPlayerForEye(FrameLayout eyeRoot, VideoItem video) {
        FrameLayout playerRoot = new FrameLayout(this);
        playerRoot.setBackgroundColor(Color.BLACK);
        eyeRoot.addView(playerRoot, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        WebView webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new PlayerBridge(), "RayneoTube");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUserAgentString(PLAYER_USER_AGENT);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        FrameLayout.LayoutParams playerParams = new FrameLayout.LayoutParams(
            activeEyeWidth() + dp(PLAYER_3DOF_EXTRA_WIDTH_DP),
            activeEyeHeight() + dp(PLAYER_3DOF_EXTRA_HEIGHT_DP),
            Gravity.CENTER
        );
        playerRoot.addView(webView, playerParams);

        playerContentViews.add(webView);
        playerWebViews.add(webView);

        webView.loadDataWithBaseURL(
            PLAYER_BASE_URL,
            buildPlayerHtml(video, false),
            "text/html",
            "UTF-8",
            PLAYER_BASE_URL
        );
        return webView;
    }

    private void addMirrorForEye(FrameLayout eyeRoot, WebView sourcePlayer) {
        FrameLayout playerRoot = new FrameLayout(this);
        playerRoot.setBackgroundColor(Color.BLACK);
        eyeRoot.addView(playerRoot, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        PlayerMirrorView mirrorView = new PlayerMirrorView(sourcePlayer);
        FrameLayout.LayoutParams mirrorParams = new FrameLayout.LayoutParams(
            activeEyeWidth(),
            activeEyeHeight(),
            Gravity.CENTER
        );
        playerRoot.addView(mirrorView, mirrorParams);
        playerContentViews.add(mirrorView);
    }

    private String buildPlayerHtml(VideoItem video, boolean muted) {
        String videoId = JSONObject.quote(video.videoId);
        String quality = JSONObject.quote(YOUTUBE_QUALITY);
        String mute = muted ? "true" : "false";
        String origin = JSONObject.quote(PLAYER_ORIGIN);
        String referrer = JSONObject.quote(PLAYER_BASE_URL);
        return "<!doctype html>"
            + "<html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">"
            + "<meta name=\"referrer\" content=\"strict-origin-when-cross-origin\">"
            + "<style>"
            + "html,body{margin:0;width:100%;height:100%;background:#000;overflow:hidden;}"
            + "#stage{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;background:#000;}"
            + "#player{width:min(calc(100vw - 24px),calc((100vh - 24px) * 16 / 9));"
            + "height:min(calc(100vh - 24px),calc((100vw - 24px) * 9 / 16));background:#000;}"
            + "#message{position:absolute;left:28px;right:28px;bottom:26px;color:#f4f8fa;font:18px sans-serif;text-align:center;}"
            + "</style></head><body>"
            + "<div id=\"stage\"><div id=\"player\"></div><div id=\"message\"></div></div>"
            + "<script src=\"https://www.youtube.com/iframe_api\"></script>"
            + "<script>"
            + "var player;var targetQuality=" + quality + ";var startMuted=" + mute + ";"
            + "var origin=" + origin + ";var referrer=" + referrer + ";"
            + "var hosts=['https://www.youtube.com','https://www.youtube-nocookie.com'];var hostIndex=0;"
            + "function message(t){document.getElementById('message').textContent=t||'';}"
            + "function onYouTubeIframeAPIReady(){createPlayer();}"
            + "function createPlayer(){message('');if(player&&player.destroy){try{player.destroy();}catch(e){}}"
            + "player=new YT.Player('player',{host:hosts[hostIndex],videoId:" + videoId + ","
            + "playerVars:{autoplay:1,playsinline:1,controls:0,rel:0,modestbranding:1,fs:0,iv_load_policy:3,cc_load_policy:0,"
            + "enablejsapi:1,origin:origin,widget_referrer:referrer},"
            + "events:{onReady:function(e){if(startMuted){e.target.mute();}e.target.setPlaybackQuality(targetQuality);e.target.playVideo();},"
            + "onError:function(e){if(window.RayneoTube){window.RayneoTube.onPlayerError(e.data);}var code=Number(e.data);"
            + "if(hostIndex===0&&(code===101||code===150||code===152||code===153)){hostIndex=1;message('Trying alternate player...');setTimeout(createPlayer,350);}"
            + "else{message('Video unavailable. Double tap back.');}},"
            + "onStateChange:function(e){if(window.RayneoTube){window.RayneoTube.onPlayerStateChange(e.data);}}}});}"
            + "function togglePlayback(){if(!player){return;}var s=player.getPlayerState();"
            + "if(s===1){player.pauseVideo();}else{player.setPlaybackQuality(targetQuality);player.playVideo();}}"
            + "function seekBy(seconds){if(!player||!player.getCurrentTime){return;}var next=Math.max(0,player.getCurrentTime()+seconds);"
            + "player.seekTo(next,true);player.setPlaybackQuality(targetQuality);}"
            + "function stopPlayback(){if(player){player.stopVideo();}}"
            + "</script></body></html>";
    }

    private void togglePlayback() {
        if (playerWebViews.isEmpty()) {
            return;
        }
        for (WebView webView : playerWebViews) {
            webView.evaluateJavascript("togglePlayback();", null);
        }
        playerPlaying = !playerPlaying;
    }

    private void seekPlayback(int seconds) {
        if (playerWebViews.isEmpty()) {
            return;
        }
        String script = "seekBy(" + seconds + ");";
        for (WebView webView : playerWebViews) {
            webView.evaluateJavascript(script, null);
        }
    }

    private void exitPlayer() {
        destroyPlayer();
        showSearch();
    }

    private void destroyPlayer() {
        if (playerWebViews.isEmpty() && playerWebView == null) {
            return;
        }
        stopHeadTracking();
        for (WebView webView : new ArrayList<>(playerWebViews)) {
            try {
                webView.evaluateJavascript("stopPlayback();", null);
                webView.loadUrl("about:blank");
                webView.stopLoading();
                webView.removeAllViews();
                webView.destroy();
            } catch (Exception ignored) {
                // WebView teardown can race the Activity lifecycle.
            }
        }
        playerWebViews.clear();
        playerContentViews.clear();
        playerWebView = null;
        playerPlaying = false;
    }

    private void startVoiceSearch() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
            return;
        }
        if (listeningForVoice) {
            cancelVoiceSearch();
            setStatus("Voice canceled.");
            return;
        }
        startDeepgramVoiceSearch();
    }

    private void startDeepgramVoiceSearch() {
        String apiKey = BuildConfig.DEEPGRAM_API_KEY.trim();
        if (apiKey.isEmpty()) {
            setStatus("Missing DEEPGRAM_API_KEY.");
            return;
        }

        listeningForVoice = true;
        voiceCancelRequested = false;
        setLoading(true);
        setStatus("Listening...");

        executor.execute(() -> {
            try {
                byte[] pcmAudio = recordVoicePcm();
                if (voiceCancelRequested) {
                    return;
                }
                mainHandler.post(() -> setStatus("Recognizing..."));
                String transcript = voiceClient.transcribe(wavFromPcm(pcmAudio, VOICE_SAMPLE_RATE), apiKey);
                mainHandler.post(() -> {
                    finishVoiceSearch();
                    handleVoiceText(transcript);
                });
            } catch (Exception error) {
                Log.w(TAG, "voice search failed", error);
                mainHandler.post(() -> {
                    finishVoiceSearch();
                    setStatus(error.getMessage() == null ? "Voice failed. Tap again." : error.getMessage());
                });
            }
        });
    }

    @SuppressLint("MissingPermission")
    private byte[] recordVoicePcm() throws IOException {
        int minBufferSize = AudioRecord.getMinBufferSize(
            VOICE_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        );
        if (minBufferSize <= 0) {
            throw new IOException("Mic is unavailable.");
        }

        AudioRecord recorder = createVoiceRecorder(minBufferSize);
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            recorder.release();
            throw new IOException("Mic failed to start.");
        }

        voiceRecorder = recorder;
        setRayneoMicMode(true);
        ByteArrayOutputStream pcm = new ByteArrayOutputStream(VOICE_SAMPLE_RATE * 2 * VOICE_MAX_MS / 1000);
        byte[] buffer = new byte[Math.max(minBufferSize, 2048)];
        long startMs = SystemClock.elapsedRealtime();
        long firstSpeechMs = 0;
        long lastSpeechMs = 0;
        int noiseFloor = 0;
        int noiseSamples = 0;

        try {
            recorder.startRecording();
            while (!voiceCancelRequested) {
                int read = recorder.read(buffer, 0, buffer.length);
                if (read <= 0) {
                    continue;
                }
                pcm.write(buffer, 0, read);

                long now = SystemClock.elapsedRealtime();
                long elapsed = now - startMs;
                int rms = pcmRms(buffer, read);
                if (elapsed < 700) {
                    noiseFloor = ((noiseFloor * noiseSamples) + rms) / (noiseSamples + 1);
                    noiseSamples++;
                }
                int threshold = Math.max(VOICE_RMS_MIN_THRESHOLD, noiseFloor * 3);
                boolean isSpeech = rms > threshold;
                if (isSpeech) {
                    if (firstSpeechMs == 0) {
                        firstSpeechMs = now;
                    }
                    lastSpeechMs = now;
                }

                if (elapsed >= VOICE_MIN_MS
                    && firstSpeechMs > 0
                    && now - lastSpeechMs >= VOICE_SILENCE_AFTER_SPEECH_MS) {
                    break;
                }
                if (firstSpeechMs == 0 && elapsed >= VOICE_NO_SPEECH_MS) {
                    throw new IOException("No speech heard. Tap again.");
                }
                if (elapsed >= VOICE_MAX_MS) {
                    break;
                }
            }
        } finally {
            stopVoiceRecorder(recorder);
            if (voiceRecorder == recorder) {
                voiceRecorder = null;
            }
            setRayneoMicMode(false);
        }

        if (voiceCancelRequested) {
            throw new IOException("Voice canceled.");
        }
        if (firstSpeechMs == 0) {
            throw new IOException("No speech heard. Tap again.");
        }
        return pcm.toByteArray();
    }

    @SuppressLint("MissingPermission")
    private AudioRecord createVoiceRecorder(int minBufferSize) {
        AudioRecord recorder = new AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            VOICE_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            Math.max(minBufferSize * 2, 4096)
        );
        if (recorder.getState() == AudioRecord.STATE_INITIALIZED) {
            return recorder;
        }
        recorder.release();
        return new AudioRecord(
            MediaRecorder.AudioSource.MIC,
            VOICE_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            Math.max(minBufferSize * 2, 4096)
        );
    }

    private int pcmRms(byte[] buffer, int length) {
        long sumSquares = 0;
        int samples = 0;
        for (int i = 0; i + 1 < length; i += 2) {
            int sample = (buffer[i] & 0xFF) | (buffer[i + 1] << 8);
            sumSquares += (long) sample * sample;
            samples++;
        }
        if (samples == 0) {
            return 0;
        }
        return (int) Math.sqrt(sumSquares / (double) samples);
    }

    private void stopVoiceRecorder(AudioRecord recorder) {
        try {
            recorder.stop();
        } catch (Exception ignored) {
            // Recorder may already be stopped by cancellation or lifecycle changes.
        }
        try {
            recorder.release();
        } catch (Exception ignored) {
            // Best-effort teardown.
        }
    }

    private byte[] wavFromPcm(byte[] pcmAudio, int sampleRate) {
        ByteArrayOutputStream wav = new ByteArrayOutputStream(44 + pcmAudio.length);
        writeAscii(wav, "RIFF");
        writeLittleEndianInt(wav, 36 + pcmAudio.length);
        writeAscii(wav, "WAVE");
        writeAscii(wav, "fmt ");
        writeLittleEndianInt(wav, 16);
        writeLittleEndianShort(wav, 1);
        writeLittleEndianShort(wav, 1);
        writeLittleEndianInt(wav, sampleRate);
        writeLittleEndianInt(wav, sampleRate * 2);
        writeLittleEndianShort(wav, 2);
        writeLittleEndianShort(wav, 16);
        writeAscii(wav, "data");
        writeLittleEndianInt(wav, pcmAudio.length);
        wav.write(pcmAudio, 0, pcmAudio.length);
        return wav.toByteArray();
    }

    private void writeAscii(ByteArrayOutputStream output, String value) {
        byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        output.write(bytes, 0, bytes.length);
    }

    private void writeLittleEndianInt(ByteArrayOutputStream output, int value) {
        output.write(value & 0xFF);
        output.write((value >> 8) & 0xFF);
        output.write((value >> 16) & 0xFF);
        output.write((value >> 24) & 0xFF);
    }

    private void writeLittleEndianShort(ByteArrayOutputStream output, int value) {
        output.write(value & 0xFF);
        output.write((value >> 8) & 0xFF);
    }

    private void handleVoiceText(String spokenQuery) {
        if (spokenQuery == null || spokenQuery.trim().isEmpty()) {
            setStatus("No voice result.");
            return;
        }
        spokenQuery = spokenQuery.trim();
        for (EditText input : searchInputs) {
            input.setText(spokenQuery);
            input.setSelection(spokenQuery.length());
        }
        runSearch(spokenQuery);
    }

    private void cancelVoiceSearch() {
        voiceCancelRequested = true;
        AudioRecord recorder = voiceRecorder;
        if (recorder != null) {
            try {
                recorder.stop();
            } catch (Exception ignored) {
                // The recording thread owns final release.
            }
        }
        finishVoiceSearch();
    }

    private void finishVoiceSearch() {
        listeningForVoice = false;
        setLoading(false);
        setRayneoMicMode(false);
    }

    private void setRayneoMicMode(boolean active) {
        if (audioManager == null) {
            return;
        }
        try {
            audioManager.setParameters(active ? "audio_source_record=voice_recognition" : "audio_source_record=default");
        } catch (Exception error) {
            Log.d(TAG, "mic parameter ignored", error);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO
            && grantResults.length > 0
            && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startDeepgramVoiceSearch();
        }
    }

    private void updateSearchSelectionVisual() {
        boolean searchSelected = selectedIndex < 0;
        for (EditText input : searchInputs) {
            input.setBackground(inputBackground(searchSelected));
            input.setTextColor(searchSelected ? Color.BLACK : COLOR_TEXT);
            input.setHintTextColor(searchSelected ? 0xFF333333 : COLOR_MUTED);
            input.setSelected(searchSelected);
            input.setActivated(searchSelected);
        }
    }

    private void updateResultsSpacing() {
        int statusHeight = videos.isEmpty() ? dp(36) : dp(24);
        for (View statusRow : statusRows) {
            ViewGroup.LayoutParams params = statusRow.getLayoutParams();
            if (params != null && params.height != statusHeight) {
                params.height = statusHeight;
                statusRow.setLayoutParams(params);
            }
        }
    }

    private void updateResultFadeVisibility() {
        for (int i = 0; i < resultFadeViews.size(); i++) {
            View fade = resultFadeViews.get(i);
            ScrollView scrollView = i < resultsScrollViews.size() ? resultsScrollViews.get(i) : null;
            if (scrollView == null || videos.isEmpty()) {
                fade.setVisibility(View.GONE);
                continue;
            }
            scrollView.post(() ->
                fade.setVisibility(scrollView.canScrollVertically(1) ? View.VISIBLE : View.GONE)
            );
        }
    }

    private GradientDrawable inputBackground(boolean selected) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(selected ? COLOR_PANEL_SELECTED : COLOR_BG);
        drawable.setStroke(dp(selected ? 4 : 2), selected ? COLOR_ACCENT : COLOR_STROKE);
        drawable.setCornerRadius(dp(6));
        return drawable;
    }

    private GradientDrawable bottomFadeBackground() {
        return new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x00000000, COLOR_BG}
        );
    }

    private GradientDrawable cardBackground(boolean selected) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(selected ? COLOR_PANEL_SELECTED : COLOR_PANEL);
        drawable.setStroke(dp(selected ? 4 : 2), selected ? COLOR_ACCENT : COLOR_DIM_STROKE);
        drawable.setCornerRadius(dp(6));
        return drawable;
    }

    private void setStatus(String message) {
        if (statusTexts.isEmpty() && statusText != null) {
            statusText.setText(message);
            return;
        }
        for (TextView text : statusTexts) {
            text.setText(message);
        }
    }

    private void setLoading(boolean loading) {
        if (searchProgressBars.isEmpty() && searchProgress != null) {
            searchProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
            return;
        }
        for (ProgressBar progressBar : searchProgressBars) {
            progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int displayWidth() {
        return Math.max(1, getResources().getDisplayMetrics().widthPixels);
    }

    private int displayHeight() {
        return Math.max(1, getResources().getDisplayMetrics().heightPixels);
    }

    private int stereoEyeCount() {
        return displayWidth() >= dp(RAYNEO_EYE_WIDTH_DP * 2) - dp(8) ? 2 : 1;
    }

    private int activeEyeWidth() {
        if (stereoEyeCount() == 2) {
            return dp(RAYNEO_EYE_WIDTH_DP);
        }
        return Math.min(displayWidth(), dp(RAYNEO_EYE_WIDTH_DP));
    }

    private int activeEyeHeight() {
        return Math.min(displayHeight(), dp(RAYNEO_EYE_HEIGHT_DP));
    }

    private FrameLayout createEyeRoot(int eyeIndex, int eyeCount) {
        FrameLayout eyeRoot = new FrameLayout(this);
        eyeRoot.setBackgroundColor(COLOR_BG);
        eyeRoot.setClipChildren(true);
        eyeRoot.setClipToPadding(true);

        int eyeWidth = eyeCount == 2 ? dp(RAYNEO_EYE_WIDTH_DP) : activeEyeWidth();
        int eyeHeight = activeEyeHeight();
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(eyeWidth, eyeHeight);
        params.leftMargin = eyeCount == 2
            ? Math.max(0, (displayWidth() - eyeWidth * 2) / 2) + eyeIndex * eyeWidth
            : Math.max(0, (displayWidth() - eyeWidth) / 2);
        params.topMargin = Math.max(0, (displayHeight() - eyeHeight) / 2);
        eyeRoot.setLayoutParams(params);
        return eyeRoot;
    }

    private int comfortViewportWidth() {
        int displayWidth = activeEyeWidth();
        int designWidth = Math.min(displayWidth, dp(RAYNEO_EYE_WIDTH_DP));
        int targetWidth = Math.min(dp(COMFORT_MAX_WIDTH_DP), Math.round(designWidth * 0.88f));
        int maxAllowedWidth = Math.max(dp(280), displayWidth - dp(40));
        return Math.min(Math.max(dp(360), targetWidth), maxAllowedWidth);
    }

    private int comfortViewportHeight() {
        int displayHeight = activeEyeHeight();
        int designHeight = Math.min(displayHeight, dp(RAYNEO_EYE_HEIGHT_DP));
        int targetHeight = Math.min(dp(COMFORT_MAX_HEIGHT_DP), Math.round(designHeight * 0.80f));
        int maxAllowedHeight = Math.max(dp(260), displayHeight - dp(32));
        return Math.min(Math.max(dp(300), targetHeight), maxAllowedHeight);
    }

    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    private void startHeadTracking() {
        if (headTrackingActive || sensorManager == null || rotationVectorSensor == null) {
            return;
        }
        headZeroSet = false;
        headTrackingActive = sensorManager.registerListener(
            this,
            rotationVectorSensor,
            SensorManager.SENSOR_DELAY_GAME,
            mainHandler
        );
    }

    private void stopHeadTracking() {
        if (!headTrackingActive || sensorManager == null) {
            return;
        }
        sensorManager.unregisterListener(this);
        headTrackingActive = false;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!playerMode || event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) {
            return;
        }
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
        SensorManager.getOrientation(rotationMatrix, orientationAngles);

        float yaw = orientationAngles[0];
        float pitch = orientationAngles[1];
        if (!headZeroSet) {
            zeroYaw = yaw;
            zeroPitch = pitch;
            headZeroSet = true;
        }

        float yawDelta = normalizeRadians(yaw - zeroYaw);
        float pitchDelta = pitch - zeroPitch;
        applyHeadPan(yawDelta, pitchDelta);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op. The visual fallback uses relative orientation only.
    }

    private void applyHeadPan(float yawDelta, float pitchDelta) {
        int maxX = dp(PLAYER_3DOF_MAX_PAN_X_DP);
        int maxY = dp(PLAYER_3DOF_MAX_PAN_Y_DP);
        float panX = clamp(-yawDelta * dp(190), -maxX, maxX);
        float panY = clamp(pitchDelta * dp(150), -maxY, maxY);
        for (int i = 0; i < playerContentViews.size(); i++) {
            View view = playerContentViews.get(i);
            float parallax = stereoEyeCount() == 2
                ? (i == 0 ? dp(STEREO_PARALLAX_DP) : -dp(STEREO_PARALLAX_DP))
                : 0f;
            view.setTranslationX(parallax + panX);
            view.setTranslationY(panY);
        }
    }

    private float normalizeRadians(float angle) {
        while (angle > Math.PI) {
            angle -= (float) (Math.PI * 2.0);
        }
        while (angle < -Math.PI) {
            angle += (float) (Math.PI * 2.0);
        }
        return angle;
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private final class ActivityGestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDown(MotionEvent event) {
            return true;
        }

        @Override
        public boolean onSingleTapConfirmed(MotionEvent event) {
            RayneoGestureBridge.click(MainActivity.this);
            return true;
        }

        @Override
        public boolean onDoubleTap(MotionEvent event) {
            if (playerMode) {
                RayneoGestureBridge.doubleClick(MainActivity.this);
            } else {
                mainHandler.postDelayed(() -> {
                    if (!playerMode) {
                        RayneoGestureBridge.doubleClick(MainActivity.this);
                    }
                }, 80);
            }
            return true;
        }

        @Override
        public void onLongPress(MotionEvent event) {
            exitApp();
        }

        @Override
        public boolean onFling(MotionEvent start, MotionEvent end, float velocityX, float velocityY) {
            if (start == null || end == null) {
                return false;
            }
            float deltaX = end.getX() - start.getX();
            float deltaY = end.getY() - start.getY();
            if (playerMode) {
                if (Math.abs(deltaX) >= Math.abs(deltaY) && Math.abs(deltaX) > dp(40)) {
                    seekPlayback(deltaX > 0 ? PLAYER_SEEK_SECONDS : -PLAYER_SEEK_SECONDS);
                    return true;
                }
                return false;
            }
            if (Math.abs(deltaX) >= Math.abs(deltaY)) {
                if (deltaX > dp(40)) {
                    RayneoGestureBridge.slideForward(MainActivity.this);
                } else if (deltaX < -dp(40)) {
                    RayneoGestureBridge.slideBackward(MainActivity.this);
                }
            } else if (deltaY > dp(40)) {
                moveSelection(GRID_COLUMNS);
            } else if (deltaY < -dp(40)) {
                moveSelection(-GRID_COLUMNS);
            }
            return true;
        }
    }

    private final class PlayerBridge {
        @JavascriptInterface
        public void onPlayerStateChange(int state) {
            mainHandler.post(() -> playerPlaying = state == 1);
        }

        @JavascriptInterface
        public void onPlayerError(int errorCode) {
            Log.w(TAG, "youtube player error=" + errorCode);
        }
    }

    private final class PlayerMirrorView extends View {
        private final View source;

        PlayerMirrorView(View source) {
            super(MainActivity.this);
            this.source = source;
            setBackgroundColor(Color.BLACK);
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int sourceWidth = source.getWidth();
            int sourceHeight = source.getHeight();
            if (sourceWidth > 0 && sourceHeight > 0) {
                canvas.save();
                canvas.scale(getWidth() / (float) sourceWidth, getHeight() / (float) sourceHeight);
                source.draw(canvas);
                canvas.restore();
            }
            if (playerMode) {
                postInvalidateDelayed(33);
            }
        }
    }

    private final class VideoCardLayout extends LinearLayout {
        VideoCardLayout() {
            super(MainActivity.this);
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }
    }
}
