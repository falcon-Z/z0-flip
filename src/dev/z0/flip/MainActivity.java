package dev.z0.flip;

import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Activity {
    private SharedPreferences prefs;
    private Appearance theme;
    private boolean black;
    private int dialogStyle;
    private TokenView token;
    private TextView result;
    private TextView volume;
    private FrameLayout stage;
    private TextView gesture;
    private TextView replay;
    private View timer;
    private int lastResult = -1;
    private boolean busy;
    private int taps;
    private long lastTap;
    private int pendingWidget;
    private Motions motions;
    private boolean holding, armed, game;
    private LinearLayout actions;
    private TextView primary, secondary;
    private int buttonHeight;
    private final Runnable secondBuzz = () -> {
        if (armed && holding) feedback(stage);
    };
    private int secondDie;
    private android.media.SoundPool rattles;
    private int rattleId;
    private TextView setButton;
    private boolean resumed;
    private Dialog options;

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER);
        return layout;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setLetterSpacing(-.025f);
        return view;
    }

    private void icon(TextView view, int resource, int color) {
        Drawable image = getDrawable(resource).mutate();
        image.setTint(color);
        view.setCompoundDrawablesWithIntrinsicBounds(image, null, null, null);
    }

    private TextView button(String name, int drawable, int background, int foreground) {
        TextView view = label("", 19, foreground);
        view.setContentDescription(name);
        view.setFocusable(true);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(64));
        shape.setStroke(dp(1),theme.light ? 0x17000000 : 0x26ffffff);
        if (background == theme.accent && prefs.getInt(Appearance.APP,0) == 1) {
            shape.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            shape.setColors(new int[]{0xffffdb89,0xffedb352});
        }
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), shape, null));
        view.setPadding(dp(12), 0, dp(12), 0);
        icon(view, drawable, foreground);
        return view;
    }

    private void caption(TextView view, String text) {
        view.setText(text);
        view.setCompoundDrawablePadding(dp(9));
        view.setSingleLine();
        view.setAutoSizeTextTypeUniformWithConfiguration(12, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        view.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int content = dp(33) + Math.round(view.getPaint().measureText(view.getText().toString()));
            int margin = Math.max(0, (r - l - content) / 2);
            view.setPaddingRelative(margin, 0, margin, 0);
        });
    }

    private void updateAudio() {
        boolean on = prefs.getBoolean("speech", true);
        volume.setContentDescription(on ? "Mute spoken results" : "Enable spoken results");
        if (replay != null) replay.setVisibility(on && lastResult >= 0 && !busy && !holding && taps == 0
                ? View.VISIBLE : View.INVISIBLE);
        volume.setStateDescription(on ? "Spoken results on" : "Spoken results off");
        icon(volume, on ? R.drawable.sound : R.drawable.mute, theme.ink);
    }

    private void motion(int action) {
        if (!resumed || !hasWindowFocus() || busy || taps > 0) return;
        if (action == MotionGesture.FLIP) {
            if (!game && prefs.getBoolean("flick", true)) {
                feedback(stage);
                enqueue(1);
            }
            return;
        }
        if (!prefs.getBoolean("shake", true)) return;
        if (action == MotionGesture.ROLL) {
            if (armed) releaseDice();
        } else if (action == MotionGesture.READY_TO_TOSS) {
            if (!holding) return;
            armed = true;
            result.setText("Ready");
            gesture.setText(prefs.getBoolean("release", true) ? "Flick up or tap to toss" : "Tap to toss");
            stage.setContentDescription("Ready. Toss dice");
            primary.setEnabled(true);
            primary.setAlpha(1);
            primary.setText("Toss dice");
            primary.setContentDescription("Toss dice");
            feedback(stage);
            stage.postDelayed(secondBuzz, 115);
        } else {
            if (!game) {
                game = true;
                prefs.edit().putBoolean("game", true).apply();
                updateSet();
                buildActions();
            }
            boolean pair = prefs.getBoolean("pair", false);
            if (!holding || armed) {
                holding = true;
                armed = false;
                stage.removeCallbacks(secondBuzz);
                result.setText("Shaking…");
                gesture.setVisibility(View.VISIBLE);
                gesture.setText(prefs.getBoolean("haptics", true) ? "Pause for two buzzes" : "Pause until ready");
                replay.setVisibility(View.INVISIBLE);
                stage.setContentDescription("Shaking. Pause until ready.");
                primary.setText("Shaking…");
                primary.setContentDescription("Shaking. Pause until ready.");
                primary.setEnabled(false);
                primary.setAlpha(.6f);
            }
            token.rattle(pair, action == MotionGesture.LEFT ? -1 : 1);
            feedback(stage);
            if (rattles != null && prefs.getBoolean("effects", true))
                rattles.play(rattleId, .45f, .45f, 1, 0, action == MotionGesture.LEFT ? .95f : 1.08f);
        }
    }

    private void hint() {
        gesture.setText(game ? (motions.available() && prefs.getBoolean("shake", true) ? "Shake, pause, then toss" : "Tap to roll") : HINT);
        if (!game && !prefs.getBoolean("triple", true)) gesture.setText("Tap or swipe up to flip");
    }

    private void restHands() {
        holding = armed = false;
        stage.removeCallbacks(secondBuzz);
        motions.reset();
        primary.setText(game ? "Roll dice" : "Flip coin");
        primary.setContentDescription(primary.getText());
        primary.setEnabled(true);
        primary.setAlpha(1);
    }

    private void cancelHold() {
        if (!holding) return;
        restHands();
        restoreResult();
        hint();
    }

    private void releaseDice() {
        if (!armed || busy) return;
        restHands();
        feedback(stage);
        rollSet();
    }

    private void gameTap() {
        if (busy) return;
        if (holding) releaseDice();
        else {
            feedback(stage);
            rollSet();
        }
    }

    private void rollSet() {
        if (busy) return;
        int other = prefs.getBoolean("pair", false) ? Draw.pick(6) : 0;
        play(Draw.pick(6), other, true);
    }

    private void updateSet() {
        String name = prefs.getBoolean("pair", false) ? "2 dice" : "1 die";
        setButton.setText(game ? name : "Game");
        setButton.setContentDescription(game ? "Game mode. " + name + ". Choose dice." : "Choose game dice");
        motions.configure(game, prefs.getBoolean("release", true));
    }

    private void setGame(boolean enabled) {
        if (busy) return;
        stage.removeCallbacks(settle);
        taps = 0;
        timer.setVisibility(View.INVISIBLE);
        cancelHold();
        game = enabled;
        prefs.edit().putBoolean("game", game).apply();
        motions.reset();
        updateSet();
        buildActions();
        hint();
        restoreResult();
        updateMotion();
    }

    private void restoreResult() {
        if (game) {
            int value = prefs.getInt("gameFace", -1);
            boolean pair = prefs.getBoolean("pair", false);
            if (value < 2 || pair != (prefs.getInt("gameOther", 0) != 0)) {
                lastResult = -1;
                replay.setVisibility(View.INVISIBLE);
                token.rattle(pair, 0);
                result.setText(pair ? "Two dice" : "One die");
                stage.setContentDescription("Roll dice");
            } else showResult(value, prefs.getInt("gameOther", 0));
        } else if (prefs.getBoolean("lastGame", false)) {
            showResult(prefs.getInt("coin", -1), 0);
        } else showResult(prefs.getInt("result", -1), prefs.getInt("other", 0));
    }

    private void chooseSet() {
        if (busy) return;
        cancelHold();
        AlertDialog.Builder sheet = new AlertDialog.Builder(this, dialogStyle);
        sheet.setTitle("Game mode").setSingleChoiceItems(new String[]{"One die  ·  1–6", "Two dice  ·  2–12"},
                prefs.getBoolean("pair", false) ? 1 : 0, (d, i) -> {
                    prefs.edit().putBoolean("pair", i == 1).apply();
                    feedback(setButton);
                    setGame(true);
                    d.dismiss();
                });
        sheet.setPositiveButton(game ? "Done" : "Start game", (d, i) -> setGame(true));
        showPicker(sheet);
    }

    private void showPicker(AlertDialog.Builder sheet) {
        AlertDialog picker = sheet.show();
        Button positive = picker.getButton(DialogInterface.BUTTON_POSITIVE);
        if (positive != null) positive.setTextColor(theme.accent);
        ListView list = picker.getListView();
        list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) {
                if (child instanceof TextView) ((TextView) child).setTextColor(theme.ink);
                if (child instanceof CheckedTextView)
                    ((CheckedTextView) child).setCheckMarkTintList(ColorStateList.valueOf(theme.accent));
            }
            @Override public void onChildViewRemoved(View parent, View child) {}
        });
        options = picker;
        picker.setOnDismissListener(d -> options = null);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(black ? 0xf5080808 : theme.control);
        surface.setCornerRadius(dp(30));
        picker.getWindow().setBackgroundDrawable(surface);
        picker.getWindow().setLayout(Math.min(dp(410), getResources().getDisplayMetrics().widthPixels - dp(40)), -2);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Draw.prefs(this);
        black = prefs.getInt(Appearance.APP,0) == Appearance.BLACK;
        theme = Appearance.app(this,prefs.getInt(Appearance.APP,0),Appearance.night(this));
        dialogStyle = theme.light ? android.R.style.Theme_Material_Light_Dialog_Alert
                : android.R.style.Theme_Material_Dialog_Alert;
        game = prefs.getBoolean("game", false);
        motions = new Motions(this, this::motion);
        if (state != null && state.getBoolean("widgetConsumed")) {
            setIntent(new Intent(this, MainActivity.class));
        }
        getWindow().setDecorFitsSystemWindows(false);
        LinearLayout root = row();
        root.setOrientation(LinearLayout.VERTICAL);
        if (black) {
            // Only the system wallpaper is visible behind the table.
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{theme.base, theme.glow, theme.base}));
        } else {
            GradientDrawable felt = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{theme.glow, theme.middle, theme.base});
            felt.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            felt.setGradientCenter(.48f,.37f);
            felt.setGradientRadius(getResources().getDisplayMetrics().heightPixels*.65f);
            Bitmap grain = Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);
            java.util.Random fibers = new java.util.Random(37);
            for (int i=0;i<128*128;i++)
                grain.setPixel(i%128,i/128, fibers.nextBoolean() ? 0x05ffffff : 0x15000000);
            BitmapDrawable texture = new BitmapDrawable(getResources(), grain);
            texture.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
            root.setBackground(new LayerDrawable(new Drawable[]{felt,texture}));
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left + dp(24), bars.top + dp(14), bars.right + dp(24), bars.bottom + dp(16));
            return insets;
        });

        LinearLayout header = row();
        TextView title = label("Flip", 30, theme.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(-.055f);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setAccessibilityHeading(true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        setButton = button("Game dice", R.drawable.dice, theme.control, theme.ink);
        setButton.setTextSize(15);
        setButton.setCompoundDrawablePadding(dp(7));
        updateSet();
        setButton.setOnClickListener(v -> chooseSet());
        header.addView(setButton, -2, dp(48));
        header.addView(new Space(this), dp(10), 1);
        volume = button("", R.drawable.sound, theme.control, theme.ink);
        updateAudio();
        volume.setOnClickListener(v -> {
            prefs.edit().putBoolean("speech", !prefs.getBoolean("speech", true)).apply();
            updateAudio();
            feedback(v);
        });
        header.addView(volume, dp(48), dp(48));
        header.addView(new Space(this), dp(10), 1);
        TextView settings = button("Settings", R.drawable.settings, theme.control, theme.ink);
        settings.setOnClickListener(v -> settings());
        header.addView(settings, dp(48), dp(48));
        root.addView(header, -1, -2);

        stage = new FrameLayout(this);
        token = new TokenView(this);
        stage.addView(token);
        stage.setOnClickListener(v -> {
            if (game) gameTap();
            else draw(false);
        });
        stage.setOnTouchListener(new TapListener());
        stage.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (!game) info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                        android.R.id.button1, "Roll one to three"));
            }
            @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (!game && action == android.R.id.button1) {
                    draw(true);
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        replay = button("Hear the last result again", R.drawable.sound, theme.control, theme.ink);
        caption(replay, "Hear again");
        replay.setOnClickListener(v -> {
            if (lastResult < 0 || busy || taps > 0) return;
            feedback(v);
            startForegroundService(new Intent(this, Announcer.class).setAction(Announcer.REPLAY)
                    .putExtra("result", lastResult).putExtra("other", secondDie));
        });
        result = label("", 52, theme.ink);
        result.setTypeface(Typeface.create("serif", Typeface.BOLD));
        result.setMaxLines(1);
        result.setAutoSizeTextTypeUniformWithConfiguration(22, 52, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        result.setLetterSpacing(-.045f);
        result.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        restoreResult();

        LinearLayout center = row();
        center.setOrientation(LinearLayout.VERTICAL);
        boolean wide = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout readout = row();
        readout.setOrientation(LinearLayout.VERTICAL);
        if (wide) center.setOrientation(LinearLayout.HORIZONTAL);
        center.addView(stage, wide ? new LinearLayout.LayoutParams(0, -1, 1)
                : new LinearLayout.LayoutParams(-1, 0, 1));
        readout.addView(result, -1, dp(76));
        FrameLayout detail = new FrameLayout(this);
        detail.addView(replay, new FrameLayout.LayoutParams(dp(160), dp(48), Gravity.CENTER));
        timer = new View(this);
        GradientDrawable line = new GradientDrawable();
        line.setColor(theme.accent);
        line.setCornerRadius(dp(4));
        timer.setBackground(line);
        timer.setVisibility(View.INVISIBLE);
        detail.addView(timer, new FrameLayout.LayoutParams(dp(104), dp(5), Gravity.CENTER));
        readout.addView(detail, -1, dp(56));
        center.addView(readout, wide ? new LinearLayout.LayoutParams(0, -2, 1)
                : new LinearLayout.LayoutParams(-1, -2));
        center.setOnTouchListener(new TapListener());
        root.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, .65f));
        root.addView(center, new LinearLayout.LayoutParams(-1, 0, 6));
        root.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1.1f));

        actions = row();
        buttonHeight = dp(wide ? 56 : 72);
        buildActions();
        root.addView(actions, -1, -2);
        gesture = label(HINT, 14, theme.soft);
        gesture.setPadding(0, dp(wide ? 4 : 18), 0, dp(wide ? 0 : 8));
        root.addView(gesture, -1, -2);
        root.setOnTouchListener(new TapListener());
        setContentView(root);

    }

    private void buildActions() {
        actions.removeAllViews();
        String label = game ? "Roll dice" : "Flip coin";
        primary = button(label, game ? R.drawable.dice : R.drawable.flip, theme.accent, theme.onAccent);
        caption(primary, label);
        primary.setOnClickListener(v -> {
            if (game) gameTap();
            else draw(false);
        });
        actions.addView(primary, new LinearLayout.LayoutParams(0, buttonHeight, 1));
        actions.addView(new Space(this), dp(12), 1);
        secondary = button(game ? "Return to coin mode" : "Roll one to three",
                game ? R.drawable.flip : R.drawable.dice, theme.control, theme.ink);
        caption(secondary, game ? "Coin" : "1–3");
        secondary.setOnClickListener(v -> {
            if (game) {
                feedback(v);
                setGame(false);
            } else draw(true);
        });
        actions.addView(secondary, new LinearLayout.LayoutParams(0, buttonHeight, .59f));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("widgetConsumed", !Announcer.FLIP.equals(getIntent().getAction()));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (resumed) consumeWidget();
    }

    private void consumeWidget() {
        Intent intent = getIntent();
        if (!Announcer.FLIP.equals(intent.getAction())) return;
        setIntent(new Intent(this, MainActivity.class));
        if (options != null) options.dismiss();
        stage.removeCallbacks(settle);
        taps = 0;
        timer.setVisibility(View.INVISIBLE);
        int sides = intent.getIntExtra("sides", 1);
        if (sides != 1 && sides != 3 && sides != 6 && sides != 10 && sides != 20) return;
        feedback(stage);
        if (busy) {
            pendingWidget = sides;
            return;
        }
        runWidget(sides);
    }

    private void drainWidget() {
        if (!resumed || busy || pendingWidget == 0) return;
        int sides = pendingWidget;
        pendingWidget = 0;
        runWidget(sides);
    }

    private void runWidget(int sides) {
        // A widget makes a single draw, even if the last game used two dice.
        if (game) setGame(false);
        cancelHold();
        enqueue(sides);
    }

    private void updateMotion() {
        motions.configure(game, prefs.getBoolean("release", true));
        motions.listen(resumed && hasWindowFocus() &&
                (prefs.getBoolean("flick", true) || prefs.getBoolean("shake", true)));
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        int barFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (focused) getWindow().getInsetsController().setSystemBarsAppearance(theme.light ? barFlags : 0, barFlags);
        else cancelHold();
        if (motions != null) updateMotion();
    }

    @Override protected void onResume() {
        super.onResume();
        updateAudio();
        if (!busy) {
            restoreResult();
            hint();
            drainWidget();
        }
        if (rattles == null && motions.available()) {
            rattles = new android.media.SoundPool.Builder().setMaxStreams(2)
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()).build();
            rattleId = rattles.load(this, R.raw.rattle, 1);
        }
        resumed = true;
        updateMotion();
        consumeWidget();
        CoinWidget.refresh(this);
    }

    private void showResult(int value, int other) {
        lastResult = value;
        replay.setVisibility(value >= 0 && prefs.getBoolean("speech", true) ? View.VISIBLE : View.INVISIBLE);
        secondDie = other;
        token.show(Math.max(0, value), secondDie);
        String text = value < 0 ? "Tap to flip" : Draw.word(value);
        if (value >= 2 && secondDie == 0) text = "Rolled " + (value - 1);
        if (secondDie > 0) text = (value - 1) + " + " + (secondDie - 1) + " = " + (value + secondDie - 2);
        result.setText(text);
        if (getSystemService(android.view.accessibility.AccessibilityManager.class).isTouchExplorationEnabled()) {
            result.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            result.setAccessibilityLiveRegion(prefs.getBoolean("speech", true)
                    ? View.ACCESSIBILITY_LIVE_REGION_NONE : View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        String action = game ? "Roll dice" : "Flip coin";
        stage.setContentDescription(value < 0 ? action : Draw.spoken(value, secondDie) + ". " + action);
    }

    private void feedback(View view) {
        if (prefs.getBoolean("haptics", true)) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private static final int TAP_WINDOW = 500;

    private static final String HINT = "Swipe up to flip  ·  6 taps roll 1–6";

    private final Runnable settle = () -> {
        timer.setVisibility(View.INVISIBLE);
        int count = taps;
        taps = 0;
        if (count > 0) enqueue(count);
    };

    private void draw(boolean dice) {
        if (busy) return;
        feedback(stage);
        if (game) {
            gameTap();
            return;
        }
        if (taps > 0) {
            stage.removeCallbacks(settle);
            taps = 0;
            timer.setVisibility(View.INVISIBLE);
        }
        enqueue(dice ? 3 : 1);
    }

    private void enqueue(int count) {
        if (isDestroyed() || isFinishing() || game) return;
        cancelHold();
        play(Draw.pick(count), 0, false);
    }

    private void play(int value, int other, boolean gameRoll) {
        play(value, other, gameRoll, (float)Math.random()*1.4f-.7f, .55f);
    }

    private void play(int value, int other, boolean gameRoll, float direction, float strength) {
        busy = true;
        replay.setVisibility(View.INVISIBLE);
        gesture.setText(value < 2 ? "Flipping…" : "Rolling…");
        ResultReceiver started = new ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int code, Bundle data) {
                if (isFinishing() || isDestroyed()) return;
                ResultReceiver landing = data.getParcelable("landing");
                result.setText("");
                token.toss(value, other, direction, strength, () -> {
                    if (prefs.getBoolean("haptics", true))
                        stage.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }, () -> {
                    if (taps == 0) {
                        showResult(value, other);
                        hint();
                    }
                    if (value < 2 && prefs.getBoolean("haptics", true))
                        stage.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
                    else feedback(stage);
                    busy = false;
                    landing.send(value, null);
                    drainWidget();
                });
            }
        };
        startForegroundService(new Intent(this, Announcer.class).putExtra("result", value)
                .putExtra("gameRoll", gameRoll).putExtra("other", other).putExtra("started", started));
    }

    private void registerTap(long time) {
        if (busy) return;
        if (game) {
            gameTap();
            return;
        }
        stage.removeCallbacks(settle);
        lastTap = time;
        taps++;
        feedback(stage);
        replay.setVisibility(View.INVISIBLE);
        token.pulse();
        timer.animate().cancel();
        timer.setScaleX(1);
        timer.setVisibility(View.VISIBLE);
        timer.animate().scaleX(0).setDuration(TAP_WINDOW)
                .setInterpolator(new android.view.animation.LinearInterpolator()).start();
        String count = taps == 1 ? "1 tap" : taps + " taps";
        result.setText(count);
        gesture.setText(taps == 1 ? "Flip coin" : "Roll 1–" + taps);
        stage.postDelayed(settle, TAP_WINDOW);
    }

    private final class TapListener implements View.OnTouchListener {
        private float x, y;
        private boolean canFlick;
        private boolean valid;

        @Override public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    // Count the next touch as soon as it starts, even if release crosses the deadline.
                    if (taps > 0) {
                        stage.removeCallbacks(settle);
                        timer.animate().cancel();
                        if (event.getEventTime() - lastTap > TAP_WINDOW) settle.run();
                    }
                    x = event.getRawX();
                    y = event.getRawY();
                    valid = !busy && (!holding || armed);
                    canFlick = valid && taps == 0 && !busy;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.hypot(event.getRawX() - x, event.getRawY() - y) > dp(20)) valid = false;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    if (taps > 0) settle.run();
                    valid = false;
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    canFlick = false;
                    valid = false;
                    break;
                case MotionEvent.ACTION_UP:
                    float rise = y - event.getRawY(), dx = event.getRawX() - x;
                    float speed = rise / Math.max(1,event.getEventTime()-event.getDownTime())
                            / getResources().getDisplayMetrics().density;
                    if (canFlick && !busy && rise > dp(38) && rise > Math.abs(dx) && speed > .14f) {
                        if (holding && !armed) break;
                        if (holding) restHands();
                        feedback(stage);
                        int other = game && prefs.getBoolean("pair",false) ? Draw.pick(6) : 0;
                        play(Draw.pick(game ? 6 : 1), other, game, dx/rise, Math.min(1,speed/1.35f));
                        break;
                    }
                    if (!valid) {
                        if (taps > 0) settle.run();
                        break;
                    }
                    if (game || !prefs.getBoolean("triple", true)) {
                        stage.performClick();
                        break;
                    }
                    registerTap(event.getEventTime());
            }
            return true;
        }
    }

    @Override protected void onPause() {
        stage.removeCallbacks(settle);

        timer.setVisibility(View.INVISIBLE);
        taps = 0;
        gesture.setText(HINT);
        cancelHold();
        if (rattles != null) {
            rattles.release();
            rattles = null;
        }
        resumed = false;
        motions.listen(false);
        super.onPause();
    }

    private void option(LinearLayout list, String key, String name) {
        Switch toggle = new Switch(this);
        toggle.setText(name);
        toggle.setTextSize(16);
        toggle.setTextColor(theme.ink);
        toggle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        toggle.setMinHeight(dp(48));
        toggle.setSwitchPadding(dp(12));
        toggle.setSwitchMinWidth(dp(48));
        int[][] states = {{android.R.attr.state_checked}, {}};
        toggle.setThumbTintList(new ColorStateList(states,new int[]{theme.accent,theme.soft}));
        toggle.setTrackTintList(new ColorStateList(states,new int[]{theme.accent & 0x66ffffff,theme.soft & 0x44ffffff}));
        toggle.setChecked(prefs.getBoolean(key, true));
        toggle.setOnCheckedChangeListener((v, enabled) -> {
            prefs.edit().putBoolean(key, enabled).apply();
            updateAudio();
            hint();
            if (key.equals("open")) CoinWidget.refresh(this);
            if (enabled) feedback(v);
        });
        list.addView(toggle,-1,-2);
    }

    private void section(LinearLayout list, String title) {
        TextView header = label(title, 15, theme.accent);
        header.setGravity(Gravity.START);
        View divider = new View(this);
        divider.setBackgroundColor(theme.ink & 0x24ffffff);
        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1,dp(1));
        line.topMargin = dp(8);
        list.addView(divider,line);
        header.setPadding(0, dp(14), 0, dp(2));
        header.setAccessibilityHeading(true);
        list.addView(header, -1, -2);
    }

    private void themeChoice(LinearLayout list, Dialog panel, boolean app) {
        String key = app ? Appearance.APP : Appearance.WIDGET;
        String[] names = app ? Appearance.apps : Appearance.widgets;
        String title = app ? "App theme" : "Widget theme";
        LinearLayout header = row();
        TextView name = label(title,16,theme.ink);
        name.setGravity(Gravity.START);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView current = label(names[prefs.getInt(key,0)] + "  ▾",15,theme.accent);
        current.setGravity(Gravity.END);
        header.addView(current,new LinearLayout.LayoutParams(0,-2,1.2f));
        header.setMinimumHeight(dp(48));
        list.addView(header,-1,-2);
        LinearLayout choices = row();
        choices.setOrientation(LinearLayout.VERTICAL);
        choices.setVisibility(View.GONE);
        list.addView(choices,-1,-2);
        header.setOnClickListener(v -> {
            boolean expand = choices.getVisibility() != View.VISIBLE;
            choices.setVisibility(expand ? View.VISIBLE : View.GONE);
            if (expand) choices.post(() -> {
                ScrollView scroll = (ScrollView) list.getParent();
                int overflow = choices.getBottom() - scroll.getHeight() + dp(6);
                scroll.smoothScrollTo(0, Math.max(0, Math.min(header.getTop(), overflow)));
            });
            current.setText(names[prefs.getInt(key,0)] + (expand ? "  ▴" : "  ▾"));
        });
        for (int i=0;i<names.length;i++) {
            final int index = i;
            boolean night = Appearance.night(this);
            Appearance sample = app ? Appearance.app(this,i,night) : Appearance.widget(this,i,night);
            TextView item = label(names[i],16,sample.ink);
            item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            item.setPadding(dp(16),dp(10),dp(16),dp(10));
            item.setCompoundDrawablePadding(dp(14));
            icon(item,app ? R.drawable.flip : R.drawable.sun,sample.accent);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(i==1 && !app ? 0xff181818 : app ? sample.middle : sample.base);
            bg.setStroke(dp(1),sample.ink & 0x48ffffff);
            bg.setCornerRadius(dp(18));
            item.setBackground(bg);
            item.setMinimumHeight(dp(52));
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1,-2);
            layout.bottomMargin = dp(6);
            choices.addView(item,layout);
            item.setOnClickListener(v -> {
                choices.setVisibility(View.GONE);
                current.setText(names[index] + "  ▾");
                if (index == prefs.getInt(key,0)) return;
                prefs.edit().putInt(key,index).apply();
                feedback(v);
                CoinWidget.refresh(this);
                if (app) {
                    panel.dismiss();
                    recreate();
                }
            });
        }
    }

    private void settings() {
        cancelHold();
        Dialog panel = new Dialog(this, dialogStyle);
        options = panel;
        panel.setOnDismissListener(d -> { if (options == panel) options = null; });
        panel.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = row();
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24),dp(14),dp(24),dp(12));
        LinearLayout list = row();
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0,0,0,dp(6));
        scroll.addView(list);
        LinearLayout top = row();
        TextView heading = label("Settings", 26, theme.ink);
        heading.setAccessibilityHeading(true);
        heading.setGravity(Gravity.START);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView done = label("Done", 16, theme.accent);
        done.setPadding(dp(12), 0, 0, 0);
        done.setOnClickListener(v -> panel.dismiss());
        top.addView(done, -2, dp(48));
        body.addView(top, -1, -2);
        body.addView(scroll, new LinearLayout.LayoutParams(-1,-2,1));
        themeChoice(list, panel, true);
        section(list, "Gestures");
        if (motions.available()) {
            option(list, "flick", "Flick wrist to flip coin");
            option(list, "shake", "Shake to pick up dice");
            option(list, "release", "Flick wrist to toss dice");
        }
        option(list, "triple", "Multi-tap to roll");
        section(list, "Feedback");
        option(list, "speech", "Speak results in app");
        option(list, "effects", "Sound effects");
        option(list, "haptics", "Haptics");
        section(list, "Home screen widgets");
        themeChoice(list, panel, false);
        String[] actions = {"Open app", "Speak on home screen"};
        LinearLayout action = row();
        TextView actionTitle = label("On tap",16,theme.ink);
        actionTitle.setGravity(Gravity.START);
        action.addView(actionTitle,new LinearLayout.LayoutParams(0,-2,1));
        TextView selected = label(actions[prefs.getBoolean("open",true) ? 0 : 1] + "  ▾",15,theme.accent);
        selected.setGravity(Gravity.END);
        action.addView(selected,new LinearLayout.LayoutParams(0,-2,2));
        action.setOnClickListener(v -> {
            AlertDialog menu = new AlertDialog.Builder(this,dialogStyle).setTitle("Widget action")
                    .setItems(actions,(d,i) -> {
                        prefs.edit().putBoolean("open",i==0).apply();
                        selected.setText(actions[i] + "  ▾");
                        CoinWidget.refresh(this);
                        feedback(v);
                    }).show();
            GradientDrawable surface = new GradientDrawable();
            surface.setColor(black ? 0xf5080808 : theme.control);
            surface.setCornerRadius(dp(28));
            menu.getWindow().setBackgroundDrawable(surface);
        });
        list.addView(action,-1,dp(48));
        AppWidgetManager manager = getSystemService(AppWidgetManager.class);
        if (manager.isRequestPinAppWidgetSupported()) {

            TextView add = label("+  Add widget",16,theme.accent);
            add.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            add.setOnClickListener(v -> {
                panel.dismiss();
                showPicker(new AlertDialog.Builder(this, dialogStyle).setTitle("Add widget")
                        .setItems(CoinWidget.names, (d, i) -> {
                            ComponentName component = new ComponentName(this, CoinWidget.providers[i]);
                            if (!manager.requestPinAppWidget(component, null, null))
                                Toast.makeText(this, "Choose Flip in your home screen widgets.", Toast.LENGTH_LONG).show();
                        }));
            });
            list.addView(add, -1, dp(48));
        }
        panel.setContentView(body);
        GradientDrawable background = new GradientDrawable();
        background.setColor(black ? 0xeb070707 : theme.control);
        if (black) background.setStroke(dp(1),0x26ffffff);
        background.setCornerRadius(dp(32));
        Window window = panel.getWindow();
        window.setBackgroundDrawable(background);
        if (black) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            params.setBlurBehindRadius(dp(10));
            window.setAttributes(params);
        }
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        window.getAttributes().y = dp(18);
        window.setLayout(Math.min(dp(430), getResources().getDisplayMetrics().widthPixels - dp(28)), -2);
        panel.show();
    }
}
