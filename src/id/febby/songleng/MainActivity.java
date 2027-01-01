package id.febby.songleng;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.security.SecureRandom;

import static id.febby.songleng.Game.*;

public class MainActivity extends Activity {
    private static final int INK = 0xff082f2b, IVORY = 0xfffff8e8, RED = 0xffbc3240;
    // Table themes (BangBoss, 28 Dec 2026): Nusantara Emas default,
    // Malam Ungu, Kasino Merah, Samudra Biru. GOLD/MINT/FELT follow the
    // saved theme so every existing label follows it too.
    private static final String[] THEME_NAMES = {
            "Nusantara Emas", "Malam Ungu", "Kasino Merah", "Samudra Biru"};
    private static final int[][] THEMES = {
        // accent, accentLight, accentDeep, ring, mint, feltA, feltB, feltC, veil, avatarFg
        {0xffffcf73, 0xfff6dc9a, 0xffc9a24b, 0xffffd970, 0xffa2debf,
         0xff17603a, 0xff0e4a2c, 0xff08331f, 0x73082f2b, 0xff062a18},
        {0xfff0d48a, 0xfff6dc9a, 0xffa855f7, 0xffe9d5ff, 0xffd8b4fe,
         0xff4c1d95, 0xff2e1065, 0xff1e0a3d, 0x7317082a, 0xff210b38},
        {0xfff6dc9a, 0xfffbe7ae, 0xffe0b45c, 0xfffde68a, 0xfffecaca,
         0xff991b1b, 0xff7f1d1d, 0xff450a0a, 0x732a0606, 0xff450a0a},
        {0xffbae6fd, 0xffe0f2fe, 0xff38bdf8, 0xff7dd3fc, 0xffa5f3fc,
         0xff155e75, 0xff0e4a63, 0xff083344, 0x7304141c, 0xff082f3f}};
    private int themeIndex;
    private int GOLD = THEMES[0][0], MINT = THEMES[0][4], FELT = THEMES[0][6];
    private boolean soundMuted;
    private ToneGenerator tones;
    private String lastTurnCue = "", lastWinCue = "";
    private long lastOwnMoveAt;
    private android.view.View pageView;
    private static final int FILL = -1, AUTO = -2;
    private final Handler timer = new Handler();
    private final ArrayList<Integer> selected = new ArrayList<>();
    private final CardMotion motion = new CardMotion();
    private Game game;
    private RoomSession room;
    private EditText[] nameFields;
    private LinearLayout root, screen, tablePanel;
    private boolean landscape, compact;
    private ScrollView tableView;
    private List<Move> options;
    private boolean rankOrder;
    private boolean hintMode;
    private final Set<String> peekedStacks = new HashSet<>();
    private int target = -1;
    private TextView headingView;
    private String headingBase = "";
    private long turnDeadlineMs;
    private final Runnable turnTick = new Runnable() {
        @Override public void run() {
            if (headingView != null && turnDeadlineMs > 0) {
                long left = Math.max(0, (turnDeadlineMs - System.currentTimeMillis() + 999) / 1000);
                headingView.setText(headingBase + "   •   " + (left / 60) + ":"
                        + String.format("%02d", left % 60));
                timer.postDelayed(this, 500);
            }
        }
    };
    private long soloStartedAt, soloFinishedAt;
    private String soloFinishedMatch;
    private int lastExtension = -1;
    private final Runnable bot = () -> {
        Move move = hint(game.moves());
        playSound(moveSound(move));
        game.play(move);
        render();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        themeIndex = Math.max(0, Math.min(THEMES.length - 1,
                getPreferences(MODE_PRIVATE).getInt("theme", 0)));
        soundMuted = getPreferences(MODE_PRIVATE).getBoolean("muted", false);
        applyThemeColors();
        room = (RoomSession) getLastNonConfigurationInstance();
        if (state != null) {
            game = (Game) state.getSerializable("game");
            if (room == null && state.containsKey("room"))
                room = new RoomSession(state.getString("server"), (RoomApi.State) state.getSerializable("room"));
            rankOrder = state.getBoolean("rank");
            ArrayList<String> peeked = state.getStringArrayList("peeked");
            if (peeked != null) peekedStacks.addAll(peeked);
            lastExtension = state.getInt("extension", -1);
            selected.addAll(state.getIntegerArrayList("selected"));
            hintMode = state.getBoolean("hintMode", false) && !selected.isEmpty();
            motion.restore(room != null && room.state != null ? room.state.game : game);
            target = state.getInt("target", -1);
        }
        ScrollView page = new ScrollView(this);
        pageView = page;
        page.setFillViewport(true);
        page.setBackground(background());
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        Configuration config = getResources().getConfiguration();
        landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE;
        // Android 15 includes the system bars in screenHeightDp.
        int systemBars = android.os.Build.VERSION.SDK_INT >= 35 ? 72 : 0;
        compact = config.screenHeightDp - systemBars < (landscape ? 330 : 610);
        root = column();
        int inset = dp(compact ? 3 : landscape ? 5 : 10);
        root.setPadding(inset, inset, inset, inset);
        if (landscape) root.setOrientation(LinearLayout.HORIZONTAL);
        page.addView(root);
        page.getViewTreeObserver().addOnGlobalLayoutListener(() -> fitTable(page));
        setContentView(page);
        if (state != null && state.containsKey("draft")) askNames(state.getStringArray("draft"));
    }

    private Drawable background() {
        int id = getResources().getIdentifier("background", "drawable", getPackageName());
        Bitmap source = id == 0 ? null : BitmapFactory.decodeResource(getResources(), id);
        if (source == null) {
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{themeColor(7), FELT, themeColor(7)});
        }
        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        float scale = Math.max((float) width / source.getWidth(),
                (float) height / source.getHeight());
        int cropWidth = Math.min(source.getWidth(), Math.round(width / scale));
        int cropHeight = Math.min(source.getHeight(), Math.round(height / scale));
        Bitmap cropped = Bitmap.createBitmap(source,
                (source.getWidth() - cropWidth) / 2,
                (source.getHeight() - cropHeight) / 2, cropWidth, cropHeight);
        BitmapDrawable image = new BitmapDrawable(getResources(), cropped);
        image.setGravity(Gravity.FILL);
        // Dark green veil keeps cards and text readable over the room photo.
        return new LayerDrawable(new Drawable[]{image, new ColorDrawable(themeColor(8))});
    }

    private void fitTable(ScrollView page) {
        if (tableView == null) return;
        int available = page.getHeight() - page.getPaddingTop() - page.getPaddingBottom()
                - root.getPaddingTop() - root.getPaddingBottom();
        for (int i = 0; i < tablePanel.getChildCount(); i++) {
            View child = tablePanel.getChildAt(i);
            if (child != tableView) available -= child.getMeasuredHeight();
        }
        int height = Math.max(dp(compact ? 48 : 88), available);
        if (height != tableView.getLayoutParams().height) {
            tableView.getLayoutParams().height = height;
            tableView.requestLayout();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (room != null) room.attach(this::roomChanged);
        else render();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return room;
    }

    @Override protected void onPause() {
        if (room != null) room.attach(null);
        timer.removeCallbacks(bot);
        timer.removeCallbacks(turnTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (tones != null) { tones.release(); tones = null; }
        if (room != null && !isChangingConfigurations()) room.detach();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (room == null) super.onBackPressed();
        else if (room.state != null && room.state.finished()) exitRoom();
        else menu();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        if (room == null) out.putSerializable("game", game);
        else if (room.state != null) {
            out.putSerializable("room", room.state);
            out.putString("server", room.server);
        }
        out.putBoolean("rank", rankOrder);
        out.putStringArrayList("peeked", new ArrayList<>(peekedStacks));
        out.putInt("extension", lastExtension);
        out.putIntegerArrayList("selected", new ArrayList<>(selected));
        out.putBoolean("hintMode", hintMode);
        out.putInt("target", target);
        if (nameFields != null) out.putStringArray("draft", readNames());
        super.onSaveInstanceState(out);
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private int themeColor(int slot) { return THEMES[themeIndex][slot]; }

    private void applyThemeColors() {
        GOLD = themeColor(0);
        MINT = themeColor(4);
        FELT = themeColor(6);
    }

    private boolean motionEnabled() {
        return Settings.Global.getFloat(getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0;
    }

    // Synthesized cues, no external assets; mute is saved on device.
    private void playSound(String kind) {
        if (soundMuted || kind == null || kind.isEmpty()) return;
        try {
            if (tones == null)
                tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 32);
            int[] notes;
            switch (kind) {
                case "pok": notes = new int[]{ToneGenerator.TONE_DTMF_5,
                        ToneGenerator.TONE_DTMF_8, ToneGenerator.TONE_DTMF_0}; break;
                case "menang": notes = new int[]{ToneGenerator.TONE_DTMF_1,
                        ToneGenerator.TONE_DTMF_5, ToneGenerator.TONE_DTMF_8,
                        ToneGenerator.TONE_DTMF_0}; break;
                case "giliran": notes = new int[]{ToneGenerator.TONE_DTMF_8,
                        ToneGenerator.TONE_DTMF_0}; break;
                case "sambung": notes = new int[]{ToneGenerator.TONE_DTMF_5,
                        ToneGenerator.TONE_DTMF_8}; break;
                default: notes = new int[]{ToneGenerator.TONE_DTMF_4,
                        ToneGenerator.TONE_DTMF_5}; break;
            }
            for (int i = 0; i < notes.length; i++) {
                int note = notes[i];
                timer.postDelayed(() -> {
                    if (!soundMuted && tones != null) tones.startTone(note, 110);
                }, i * 95L);
            }
        } catch (RuntimeException ignored) {
            // A device without a tone generator still plays silently.
        }
    }

    private void vibrate(long... pattern) {
        if (soundMuted) return;
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26)
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
        else vibrator.vibrate(pattern, -1);
    }

    private String moveSound(Move move) {
        if (move == null) return "";
        if (move.target >= 0)
            return game.table.get(move.target).run ? "sambung" : "pok";
        return move.group.run ? "turun" : "pok";
    }

    private void settings() {
        String[] items = new String[THEME_NAMES.length + 1];
        for (int i = 0; i < THEME_NAMES.length; i++)
            items[i] = (i == themeIndex ? "● " : "○ ") + "Tema " + THEME_NAMES[i];
        items[THEME_NAMES.length] = soundMuted
                ? "🔇 Suara senyap — ketuk untuk menyalakan"
                : "🔊 Suara nyala — ketuk untuk mematikan";
        new AlertDialog.Builder(this).setTitle("Tema & suara")
                .setItems(items, (dialog, which) -> {
                    if (which < THEME_NAMES.length) {
                        themeIndex = which;
                        applyThemeColors();
                        getPreferences(MODE_PRIVATE).edit()
                                .putInt("theme", themeIndex).apply();
                        if (pageView != null) pageView.setBackground(background());
                    } else {
                        soundMuted = !soundMuted;
                        getPreferences(MODE_PRIVATE).edit()
                                .putBoolean("muted", soundMuted).apply();
                        if (!soundMuted) playSound("giliran");
                    }
                    render();
                })
                .setNegativeButton("Tutup", null).show();
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        return box;
    }

    private LinearLayout row(int height) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        screen.addView(bar, FILL, dp(height));
        return bar;
    }

    private void nextPanel() {
        if (!landscape) return;
        screen = column();
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, AUTO, 1);
        params.setMargins(dp(3), 0, dp(3), 0);
        root.addView(screen, params);
    }

    private GradientDrawable box(int color, int edge, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        bg.setStroke(dp(1), edge);
        return bg;
    }

    private TextView label(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(size);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        return t;
    }

    private void cell(LinearLayout bar, View v, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, FILL, weight);
        p.setMargins(dp(2), dp(3), dp(2), dp(3));
        bar.addView(v, p);
    }

    private void button(LinearLayout bar, String title, boolean primary, float weight, Runnable action) {
        TextView t = label(title, primary ? 16 : 14, primary ? INK : GOLD);
        if (primary) {
            GradientDrawable gold = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{themeColor(1), themeColor(2)});
            gold.setCornerRadius(dp(12));
            gold.setStroke(dp(1), GOLD);
            t.setBackground(gold);
            t.setElevation(dp(4));
        } else t.setBackground(box(0x26000000, themeColor(2), 12));
        if (action == null) t.setAlpha(.5f);
        else t.setOnClickListener(v -> action.run());
        cell(bar, t, weight);
    }

    private void start() {
        String[] draft = new String[PLAYERS];
        for (int i = 0; i < PLAYERS; i++)
            draft[i] = getPreferences(MODE_PRIVATE).getString("name" + i, i == 0 ? "" : NAMES[i]);
        askNames(draft);
    }

    private String[] readNames() {
        String[] names = new String[PLAYERS];
        for (int i = 0; i < PLAYERS; i++) names[i] = nameFields[i].getText().toString();
        return names;
    }

    private void askNames(String[] draft) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = column();
        form.setPadding(dp(20), dp(8), dp(20), dp(8));
        scroll.addView(form);
        form.addView(label("Nama wajib diisi dan terkunci selama permainan.", 14, GOLD));
        nameFields = new EditText[PLAYERS];
        for (int i = 0; i < PLAYERS; i++) {
            String role = i == 0 ? "Nama kamu" : "Komputer " + i;
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(label(role, 13, MINT), dp(94), AUTO);
            EditText field = new EditText(this);
            field.setHint("Isi nama");
            field.setContentDescription(role);
            field.setSingleLine();
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
            field.setText(draft[i]);
            line.addView(field, new LinearLayout.LayoutParams(0, AUTO, 1));
            nameFields[i] = field;
            form.addView(line, FILL, AUTO);
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Nama pemain")
                .setView(scroll).setNegativeButton("Batal", null)
                .setPositiveButton("Mulai", null).create();
        dialog.setOnDismissListener(d -> nameFields = null);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String[] names = readNames();
            for (int i = 0; i < PLAYERS; i++) {
                String error = Game.nameError(names, i);
                if (error != null) {
                    nameFields[i].requestFocus();
                    nameFields[i].setError(error);
                    return;
                }
            }
            dialog.dismiss();
            begin(names);
        });
    }

    private void begin(String[] names) {
        soloStartedAt = System.currentTimeMillis();
        soloFinishedAt = 0;
        soloFinishedMatch = null;
        game = new Game(new SecureRandom(), names);
        android.content.SharedPreferences.Editor prefs = getPreferences(MODE_PRIVATE).edit();
        for (int i = 0; i < PLAYERS; i++) prefs.putString("name" + i, game.name(i));
        prefs.apply();
        lastExtension = -1;
        rankOrder = false;
        clear();
        render();
    }

    private TextView playerLabel(int p, int size) {
        TextView text = label(game.name(p) + " · " + game.hands.get(p).size(), size, IVORY);
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        return text;
    }

    private void clear() {
        target = -1;
        selected.clear();
        hintMode = false;
    }

    private void home() {
        TextView title = label("SONG LENG", compact || landscape ? 32 : 42, GOLD);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        screen.addView(title, FILL, dp(compact ? 48 : 76));
        screen.addView(label("M E J A   N U S A N T A R A", 12, MINT));
        LinearLayout fan = row(compact ? 128 : landscape ? 176 : 220);
        for (int i = 0; i < 3; i++) {
            TextView card = label(RANKS[i + 10] + "\n♥", 36, RED);
            card.setBackground(box(IVORY, GOLD, 10));
            card.setRotation((i - 1) * 15);
            card.setTranslationY(i == 1 ? -dp(15) : 0);
            card.setElevation(dp(5));
            fan.addView(card, dp(compact ? 60 : 79), dp(compact ? 89 : 124));
        }
        nextPanel();
        screen.addView(label("Pilih meja bermain", 17, IVORY), FILL, dp(32));
        screen.addView(label("2 dek   •   20 kartu   •   1 joker di ronde pertama", 13, MINT), FILL, dp(44));
        String savedCode = getPreferences(MODE_PRIVATE).getString("resumeCode", "");
        if (!savedCode.isEmpty())
            button(row(56), "Masuk lagi ruang " + savedCode, true, 1, this::resumeSaved);
        button(row(56), "Main online • 5 pemain", true, 1, this::online);
        button(row(52), "Main luring • 4 komputer", false, 1, this::start);
        LinearLayout shortcuts = row(56);
        button(shortcuts, "Cara bermain", false, 1, this::rules);
        button(shortcuts, "Log hasil", false, 1, () -> ResultLog.show(this));
        LinearLayout prefs = row(52);
        button(prefs, "Tema: " + THEME_NAMES[themeIndex], false, 1.4f, this::settings);
        button(prefs, soundMuted ? "🔇 Senyap" : "🔊 Suara", false, 1, this::settings);
    }

    private EditText field(LinearLayout form, String hint, String value, int length) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setHint(hint);
        field.setContentDescription(hint);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        field.setText(value);
        form.addView(field, FILL, AUTO);
        return field;
    }

    // Seat session saved on this device only (server + room code +
    // seat token in private preferences, never shown) so closing the
    // app and reopening can return to the same chair. Keluar, a
    // finished match, or a closed room clears it.
    private void saveRoomSession() {
        if (room == null || room.state == null || room.state.code == null
                || room.state.code.isEmpty()) return;
        if (room.state.finished()) { clearRoomSession(); return; }
        getPreferences(MODE_PRIVATE).edit()
                .putString("resumeServer", room.server)
                .putString("resumeCode", room.state.code)
                .putString("resumeToken", room.state.token).apply();
    }

    private void clearRoomSession() {
        getPreferences(MODE_PRIVATE).edit()
                .remove("resumeServer").remove("resumeCode")
                .remove("resumeToken").apply();
    }

    private void resumeSaved() {
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        String code = prefs.getString("resumeCode", "");
        String token = prefs.getString("resumeToken", "");
        String server = prefs.getString("resumeServer",
                prefs.getString("server", "https://song-leng.onrender.com"));
        if (code.isEmpty() || token.isEmpty()) { clearRoomSession(); render(); return; }
        RoomApi.State restored = new RoomApi.State();
        restored.code = code;
        restored.token = token;
        restored.revision = -1;
        Arrays.fill(restored.names, "");
        room = new RoomSession(server, restored);
        room.attach(this::roomChanged);
    }

    private void online() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = column();
        form.setPadding(dp(20), dp(10), dp(20), dp(10));
        scroll.addView(form);
        form.addView(label("Gunakan server yang sama dengan temanmu.", 14, MINT));
        EditText server = field(form, "https://alamat-server",
                getPreferences(MODE_PRIVATE).getString("server", "https://song-leng.onrender.com"), 200);
        server.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        EditText name = field(form, "Nama kamu (wajib)",
                getPreferences(MODE_PRIVATE).getString("onlineName", ""), 14);
        form.addView(label("Nama terkunci setelah masuk.", 13, GOLD));
        EditText code = field(form, "Nomor ruang (8 digit)", "", 8);
        code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        form.addView(label("Buat ruang: kosongkan untuk nomor otomatis.", 13, MINT));
        Spinner rounds = new Spinner(this);
        List<String> choices = new ArrayList<>();
        for (int r = RoomApi.MIN_ROUNDS; r <= RoomApi.MAX_ROUNDS; r++)
            choices.add(r + " ronde");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        rounds.setAdapter(adapter);
        rounds.setSelection(RoomApi.DEFAULT_ROUNDS - RoomApi.MIN_ROUNDS);
        rounds.setContentDescription("Jumlah ronde saat membuat ruang");
        form.addView(label("Jumlah ronde • hanya untuk Buat ruang", 13, GOLD));
        form.addView(rounds, FILL, dp(48));
        Spinner visibility = new Spinner(this);
        ArrayAdapter<String> visAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                Arrays.asList("Umum — tampil di daftar, siapa pun bisa gabung",
                        "Private — hanya lewat kode/link"));
        visAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        visibility.setAdapter(visAdapter);
        visibility.setContentDescription("Jenis ruang saat membuat ruang");
        form.addView(label("Jenis ruang • hanya untuk Buat ruang", 13, GOLD));
        form.addView(visibility, FILL, dp(48));
        TextView publicList = label("Lihat ruang umum menunggu pemain", 14, GOLD);
        publicList.setBackground(box(0x26000000, themeColor(2), 12));
        publicList.setPadding(dp(8), dp(12), dp(8), dp(12));
        form.addView(publicList, FILL, AUTO);
        CheckBox legacy = new CheckBox(this);
        legacy.setText("Gabung dengan kode server lama");
        legacy.setOnCheckedChangeListener((button, checked) -> code.setInputType(checked
                ? android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                : android.text.InputType.TYPE_CLASS_NUMBER));
        form.addView(legacy);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Ruang online")
                .setView(scroll).setNegativeButton("Batal", null)
                .setNeutralButton("Buat ruang", null).setPositiveButton("Gabung", null).create();
        dialog.show();
        publicList.setOnClickListener(v -> {
            String url = server.getText().toString().trim().replaceAll("/+$", "");
            android.net.Uri uri = android.net.Uri.parse(url);
            if (!url.startsWith("https://") || TextUtils.isEmpty(uri.getHost())) {
                server.setError("Isi alamat server HTTPS yang tepercaya.");
                server.requestFocus();
                return;
            }
            String player;
            try { player = RoomApi.name(name.getText().toString()); }
            catch (RoomApi.Rejected e) {
                name.setError("Isi nama pemain dulu, lalu pilih ruang umum.");
                name.requestFocus();
                return;
            }
            publicList.setText("Memuat daftar ruang…");
            new Thread(() -> {
                try {
                    List<RoomApi.PublicRoom> rooms = RoomApi.publicRooms(url);
                    runOnUiThread(() -> {
                        publicList.setText("Lihat ruang umum menunggu pemain");
                        if (rooms.isEmpty()) {
                            Toast.makeText(this, "Belum ada ruang umum yang menunggu.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        String[] items = new String[rooms.size()];
                        for (int i = 0; i < rooms.size(); i++) {
                            RoomApi.PublicRoom r = rooms.get(i);
                            items[i] = "Ruang " + r.code() + " • Host " + r.host()
                                    + " • " + r.players() + "/5 • " + r.rounds() + " ronde";
                        }
                        new AlertDialog.Builder(this).setTitle("Ruang umum menunggu pemain")
                                .setItems(items, (d, which) -> {
                                    dialog.dismiss();
                                    getPreferences(MODE_PRIVATE).edit().putString("server", url)
                                            .putString("onlineName", player).apply();
                                    room = new RoomSession(url, null);
                                    room.attach(this::roomChanged);
                                    room.send(RoomApi.JOIN, rooms.get(which).code(), player, -1);
                                }).setNegativeButton("Batal", null).show();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        publicList.setText("Lihat ruang umum menunggu pemain");
                        Toast.makeText(this, "Daftar ruang belum bisa dimuat. Coba lagi sebentar.",
                                Toast.LENGTH_LONG).show();
                    });
                }
            }).start();
        });
        for (int id : new int[]{AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_POSITIVE}) {
            dialog.getButton(id).setOnClickListener(v -> {
                String url = server.getText().toString().trim().replaceAll("/+$", "");
                android.net.Uri uri = android.net.Uri.parse(url);
                if (!url.startsWith("https://") || TextUtils.isEmpty(uri.getHost()) ||
                        uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                    server.setError("Isi alamat server HTTPS yang tepercaya.");
                    server.requestFocus();
                    return;
                }
                String player;
                try { player = RoomApi.name(name.getText().toString()); }
                catch (RoomApi.Rejected e) {
                    name.setError(e.getMessage());
                    name.requestFocus();
                    return;
                }
                boolean join = id == AlertDialog.BUTTON_POSITIVE;
                String invite = code.getText().toString().trim();
                boolean oldCode = join && legacy.isChecked();
                if ((join || !invite.isEmpty()) && !invite.matches(oldCode ? "[a-zA-Z2-9]{8}" : "[0-9]{8}")) {
                    code.setError(oldCode ? "Masukkan 8 karakter kode lama." : "Masukkan 8 digit nomor ruang.");
                    code.requestFocus();
                    return;
                }
                dialog.dismiss();
                getPreferences(MODE_PRIVATE).edit().putString("server", url)
                        .putString("onlineName", player).apply();
                room = new RoomSession(url, null);
                room.attach(this::roomChanged);
                room.send(join ? RoomApi.JOIN : RoomApi.CREATE, invite, player,
                        join ? -1 : RoomApi.MIN_ROUNDS + rounds.getSelectedItemPosition(),
                        join ? 0 : visibility.getSelectedItemPosition() == 0
                                ? RoomApi.VIS_PUBLIC : RoomApi.VIS_PRIVATE);
            });
        }
    }

    private void roomChanged(String message) {
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        if (room.closed) {
            clearRoomSession();
            exitRoom();
            return;
        }
        saveRoomSession();
        Game next = room.state == null ? null : room.state.game;
        if (next != null && game != null && next != game
                && game.matchId.equals(next.matchId)
                && System.currentTimeMillis() - lastOwnMoveAt > 2500) {
            StringBuilder before = new StringBuilder(), after = new StringBuilder();
            for (Game.Group group : game.table) before.append(group.label()).append('|');
            for (Game.Group group : next.table) after.append(group.label()).append('|');
            if (!before.toString().equals(after.toString()))
                playSound(next.table.size() > game.table.size() ? "turun" : "sambung");
        }
        if (next != game) {
            clear();
            if (game == null || next == null || !game.matchId.equals(next.matchId)) lastExtension = -1;
            game = next;
        }
        render();
    }

    private void exitRoom() {
        clearRoomSession();
        if (room != null) {
            room.attach(null);
            room.close();
            room = null;
        }
        game = null;
        clear();
        render();
    }

    private int me() {
        return room == null ? 0 : room.state.seat;
    }

    private void lobby() {
        RoomApi.State state = room.state;
        if (state == null) {
            screen.addView(label("Menghubungkan…", 18, GOLD));
            button(row(50), "Batal", false, 1, this::exitRoom);
            return;
        }
        boolean numeric = state.code.matches("[0-9]{8}");
        screen.addView(label(numeric ? "NOMOR RUANG" : "KODE SERVER LAMA", 14, MINT));
        screen.addView(label(state.code, 32, GOLD), FILL, dp(58));
        screen.addView(label(state.rounds > 1 ? state.rounds + " ronde • APK 1.5 atau lebih baru"
                : "Meja versi lama • 1 ronde", 14, MINT), FILL, AUTO);
        screen.addView(label(state.publicRoom ? "Ruang Umum — tampil di daftar halaman awal"
                : "Ruang Private — hanya lewat kode/link", 13, GOLD), FILL, AUTO);
        button(row(50), "Bagikan undangan", false, 1, () -> {
            String base = room.server.replaceAll("/+$", "");
            Intent invite = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "SONG LENG • Main online\nServer: " + room.server
                            + (numeric ? "\nNomor ruang: " : "\nKode server lama: ") + state.code
                            + (numeric ? "\nLink Join: " + base + "/?ruang=" + state.code + "&mode=join"
                                    + "\nLink Tonton: " + base + "/?ruang=" + state.code + "&mode=tonton"
                                    + "\nDi APK: isi nama dan nomor, lalu pilih Gabung."
                                    : "\nPilih kode server lama, isi nama dan kode, lalu pilih Gabung."));
            startActivity(Intent.createChooser(invite, "Undang teman"));
        });
        nextPanel();
        screen.addView(label("PEMAIN   " + state.count() + " / " + PLAYERS, 15, MINT), FILL, dp(40));
        for (int i = 0; i < PLAYERS; i++) {
            String title = state.names[i].isEmpty() ? "Menunggu…" : state.names[i];
            if (i == 0) title += " • Pembuat • Siap";
            else if (!state.names[i].isEmpty())
                title += state.ready[i] ? " • Siap ✓" : " • Belum siap";
            if (!state.names[i].isEmpty() && state.disconnected[i]) title += " • putus…";
            if (i == me()) title += " • Kamu";
            LinearLayout line = row(44);
            cell(line, label(title, 15, i == me() ? GOLD : IVORY), 1);
            if (me() == 0 && i != 0 && !state.names[i].isEmpty()) {
                int target = i;
                String targetName = state.names[i];
                button(line, "Kick", false, .35f, () -> new AlertDialog.Builder(this)
                        .setTitle("Keluarkan pemain?")
                        .setMessage("Keluarkan " + targetName + " dari ruang ini?")
                        .setNegativeButton("Batal", null)
                        .setPositiveButton("Kick", (d, w) ->
                                room.send(RoomApi.KICK, "", "", target)).show());
            }
        }
        if (room.offline) screen.addView(label("Menyambungkan kembali…", 14, GOLD));
        boolean allReady = state.count() == PLAYERS;
        for (int i = 1; i < PLAYERS; i++) allReady &= state.ready[i];
        if (me() == 0) button(row(55), "Mulai permainan", true, 1,
                !allReady || room.sending || room.offline ? null :
                        () -> room.send(RoomApi.START, "", "", -1));
        else {
            boolean mine = state.ready[me()];
            button(row(55), mine ? "Batal siap" : "Siap", true, 1,
                    room.sending || room.offline ? null :
                            () -> room.send(RoomApi.READY, "", "", mine ? 0 : 1));
            screen.addView(label(mine ? "Menunggu semua siap dan host memulai."
                    : "Tekan Siap bila sudah siap bermain.", 14, MINT));
        }
        button(row(50), "Keluar", false, 1, this::menu);
    }

    private void rules() {
        new AlertDialog.Builder(this).setTitle("Cara bermain")
            .setMessage("TUJUAN & GILIRAN\n• 5 pemain, masing-masing 20 kartu. Tidak ada ambil atau buang kartu.\n• Pemenang ronde adalah pemain berpoin tertinggi ronde itu.\n• Satu giliran hanya satu tindakan: buka kelompok baru atau sambung ke meja.\n• Tidak ada langkah? Tekan Lewat dan tunggu hasil ronde.\n• Bila semua sudah lewat, poin tertinggi tetap menang. Poin tertinggi sama berarti seri.\n\nPEMBAGIAN KARTU\n• Dua dek, 108 kartu. Delapan kartu disisihkan.\n• Ronde pertama: 19 kartu biasa + 1 joker per pemain.\n• Mulai ronde kedua, semua 108 kartu dikocok bersama.\n\nBUKA KELOMPOK BARU\n• Seri: 3–5 kartu berurutan satu lambang, mis. 5♥ 6♥ 7♥. Maksimal 5 sekali turun.\n• As boleh di awal (A-2-3) atau akhir (Q-K-A), tidak di tengah. Khusus sekop cuma 2–K, karena As Sekop sudah jadi joker.\n• Pok: 3–5 kartu sama angka sekali turun, lambang boleh dobel. Mis. 2♠ 2♠ 2♥ sah.\n• Joker di Pok bebas berapa saja, total tetap 3–5 kartu. Mis. 2+2+3 joker, 1 kartu + 4 joker, bahkan Pok semua joker sah.\n• Boleh membuka Pok baru angka sama terpisah, jadi bisa ada dua Pok angka sama di meja.\n• Joker di seri baru juga bebas berapa saja selama urutan sah, total tetap 3–5 kartu. Mis. 5-★-★-8 dan 5-★-★-★-9 sah; seri butuh minimal 2 kartu biasa berjangkar. Satu kartu + joker-joker (5-★-★) jatuhnya Pok 5, bukan seri.\n\nJOKER\n• Ada 6 kartu pengganti: 2 JOKER WARNA ★, 2 JOKER HITAM ☆, 2 As Sekop A♠★.\n• As hati, keriting, wajik adalah As biasa. Hanya As Sekop yang jadi joker.\n• Nilai joker tidak bergeser: 5-6-★ berarti joker = 7, berikutnya 8.\n• Matikan kartu: 5♠-6♠-7♠-★(8♠) membuat 8♠ mati, berikutnya cuma 9♠.\n• Di bawah: ★(4♠)-5♠-6♠-7♠ membuat 4♠ mati, berikutnya cuma 3♠.\n\nSAMBUNG\n• Ketuk kelompok di meja untuk menyambung.\n• Seri disambung maksimal 2 kartu, di satu ujung saja: atas atau bawah.\n• Dua kartu harus urutan di ujung yang sama, mis. 8♥+9♥. Tidak bisa dibagi dua ujung.\n• Sambung tidak dibatasi 5 kartu. Batas 5 hanya untuk open seri baru.\n• Pok yang sudah turun bisa diisi 1–2 kartu angka sama per giliran, termasuk kartu sama dari dek kedua dan joker (mis. 2 joker sekaligus).\n• Kartu tunggal yang bisa masuk Pok sekaligus menyambung seri otomatis masuk Pok.\n• Kartu itu baru bisa menyambung seri bila ditemani pendampingnya, mis. 4♠+5♠.\n• Joker tunggal menampilkan semua pilihan seri dan Pok. Kamu yang memilih.\n\nSERI PENUH\n• Seri penuh = 2–As atau As–K, total 13 kartu. Khusus sekop penuhnya 2–K, total 12 kartu.\n• Seri penuh terkunci, tidak bisa disambung lagi.\n• Tampil ter-flip jadi satu tumpukan ×13 (sekop ×12) beserta rentangnya.\n• Ketuk untuk mengintip, ketuk lagi untuk melipat.\n\nPOIN & MENANG\n• Kartu tersisa mengurangi poin: joker dan As Sekop A♠★ −50, As biasa −15, J/Q/K −10, lainnya sesuai angka.\n• Mati di awal (tidak pernah turun kartu sepanjang ronde): sisa kartu dikenakan maksimal −100. Pernah turun walau sekali, sisa kartu dihitung apa adanya.\n• Habis dengan sambungan: LENG +50.\n• Habis dengan kelompok baru: SONG +100.\n• Semua 20 kartu habis pada giliran pertama: SONG awal +150.\n• Pemenang ronde: poin tertinggi ronde itu, sesudah bonus dan batas mati di awal. Sama berarti seri.\n\nMAIN ONLINE\n• Ruang Umum tampil di daftar dan siapa pun bisa gabung; ruang Private hanya lewat kode/link.\n• Di lobby tekan Siap; host memulai setelah 5 pemain dan semua siap. Host bisa mengeluarkan pemain di lobby.\n• Pemain tidak aktif 60 detik atau belum Siap dalam 3 menit dikeluarkan otomatis; host yang hilang digantikan pemain tertua.\n• Khusus pemain yang sedang giliran ada batas 2 menit. Timer baru muncul kalau 1 menit tidak ada pergerakan, lalu hitung mundur 1 menit terakhir; habis berarti PASS otomatis. Pemain lain tidak ada timer.\n• Pemain putus lebih dari 10 detik ditandai putus…; kursinya terkunci selama ronde dan tidak bisa diambil orang lain.\n• Balik sebelum timer habis: lanjut main ronde berjalan. Sudah kena PASS otomatis: tetap bisa masuk lagi ke kursi yang sama, tapi menunggu ronde berikutnya.\n• Sesi kursi tersimpan di perangkat; tutup aplikasi lalu buka lagi untuk masuk lagi. Keluar menghapus sesi tersimpan.\n• Ronde berikutnya dibuka pemain berpoin tertinggi ronde sebelumnya.\n• Rekap per ronde tampil sebagai tabel pemain × ronde plus Total.\n• Hasil ronde bisa disimpan jadi gambar dan dibagikan.\n\nTEMA & SUARA\n• Empat tema meja bisa dipilih dan tersimpan di perangkat.\n• Tombol Suara/Senyap mengatur bunyi dan getar.\n\nSemua kartu tangan tampil terang. Petunjuk memilihkan langkah: kartu sarannya menyala dan naik, kartu lain meredup selama mode Petunjuk. Ketuk kartu sendiri atau Batal untuk kembali normal.")
            .setPositiveButton("Mengerti", null).show();
    }

    private void menu() {
        new AlertDialog.Builder(this).setTitle("Kembali ke awal?")
            .setMessage(room == null ? "Permainan ini akan berakhir." :
                    game == null && room.state != null && me() != 0 ? "Kursimu akan dikosongkan." :
                    "Ruang akan ditutup untuk semua pemain.")
            .setNegativeButton("Lanjut bermain", null)
            .setPositiveButton("Keluar", (d, i) -> exitRoom()).show();
    }

    // Paket 1 avatar: gold initial circle, red card-count badge, gold
    // ring on the player whose turn it is.
    private FrameLayout avatar(int p, boolean active, boolean down) {
        int size = dp(compact ? 34 : 44);
        FrameLayout wrap = new FrameLayout(this);
        String name = game.name(p).trim();
        TextView circle = label(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(),
                compact ? 15 : 19, themeColor(9));
        circle.setTypeface(Typeface.SERIF, Typeface.BOLD);
        GradientDrawable disc = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                down ? new int[]{0xff9ca3af, 0xff4b5563}
                        : new int[]{themeColor(1), themeColor(2)});
        disc.setShape(GradientDrawable.OVAL);
        disc.setStroke(dp(active ? 3 : 2), active ? themeColor(3) : 0x66ffffff);
        circle.setBackground(disc);
        circle.setElevation(dp(active ? 8 : 3));
        wrap.addView(circle, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        TextView badge = label(String.valueOf(game.hands.get(p).size()), 10, 0xffffffff);
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.OVAL);
        pill.setColor(0xff7f1d1d);
        pill.setStroke(dp(1), 0xfff5e6c4);
        badge.setBackground(pill);
        badge.setPadding(dp(4), 0, dp(4), 0);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(AUTO, AUTO,
                Gravity.TOP | Gravity.END);
        wrap.addView(badge, at);
        if (active && !down && motionEnabled()) {
            for (String axis : new String[]{"scaleX", "scaleY"}) {
                ObjectAnimator pulse = ObjectAnimator.ofFloat(circle, axis, 1f, 1.08f);
                pulse.setDuration(800);
                pulse.setRepeatMode(ValueAnimator.REVERSE);
                pulse.setRepeatCount(ValueAnimator.INFINITE);
                pulse.start();
            }
        }
        wrap.setContentDescription(game.name(p) + ", " + game.hands.get(p).size() + " kartu"
                + (active ? ", sedang giliran" : "") + (down ? ", putus" : ""));
        return wrap;
    }

    private void render() {
        timer.removeCallbacks(bot);
        motion.beforeRender(root, tableView, game, game == null ? 0 : game.hands.get(me()).size());
        int previousScroll = tableView == null ? 0 : tableView.getScrollY();
        tableView = null;
        root.removeAllViews();
        screen = root;
        nextPanel();
        tablePanel = screen;
        if (game == null) {
            if (room == null) home();
            else lobby();
            return;
        }
        LinearLayout top = row(compact ? 36 : 50);
        TextView logo = label("SONG LENG", compact || landscape ? 16 : 19, GOLD);
        logo.setTypeface(Typeface.SERIF, Typeface.BOLD);
        cell(top, logo, 2);
        button(top, "Tema", false, .8f, this::settings);
        button(top, "Aturan", false, 1, this::rules);
        button(top, "Menu", false, 1, this::menu);
        if (game.over) {
            finishScreen();
            return;
        }
        boolean mine = game.turn == me() && (room == null || (!room.sending && !room.offline));
        options = mine ? game.moves() : Collections.emptyList();
        String turnKey = game.matchId + ":" + game.round + ":" + game.turn;
        if (mine && !lastTurnCue.equals(turnKey)) {
            boolean firstCue = lastTurnCue.isEmpty();
            lastTurnCue = turnKey;
            if (!firstCue) { playSound("giliran"); vibrate(35); }
        }
        LinearLayout opponents = row(compact ? 76 : 96);
        for (int p = 0; p < PLAYERS; p++) {
            if (p == me()) continue;
            LinearLayout player = column();
            boolean active = p == game.turn;
            player.setBackground(box(0x2e000000, active ? themeColor(3) : 0x1fffffff, 12));
            boolean down = room != null && room.state != null && room.state.disconnected[p];
            boolean wait = room != null && room.state != null && room.state.waiting[p];
            FrameLayout face = avatar(p, active, down);
            LinearLayout.LayoutParams faceAt = new LinearLayout.LayoutParams(
                    dp(compact ? 46 : 58), dp(compact ? 40 : 50));
            faceAt.gravity = Gravity.CENTER_HORIZONTAL;
            player.addView(face, faceAt);
            TextView who = label(game.name(p), compact || landscape ? 12 : 13, IVORY);
            who.setSingleLine();
            who.setEllipsize(TextUtils.TruncateAt.END);
            player.addView(who, FILL, AUTO);
            TextView status = label(wait ? "menunggu ronde berikut"
                    : down ? "putus…" : active ? "giliran"
                    : game.last[p].isEmpty() ? "Siap" : game.last[p],
                    11, down ? 0xfffca5a5 : active ? themeColor(3) : MINT);
            if (!active && !down && !wait && game.last[p].startsWith("+") && !game.last[p].endsWith("kartu"))
                cardStrip(status);
            player.addView(status);
            cell(opponents, player, 1);
        }
        List<Integer> values = new ArrayList<>();
        for (int index : selected) values.add(game.hands.get(me()).get(index));
        Collections.sort(values);
        Move choice = match(values);
        int focus = choice != null ? choice.target : target;
        if (focus < 0 && selected.isEmpty()) focus = lastExtension;
        String progress = room != null && room.state.rounds > 1 ?
                "RONDE " + room.state.roundNumber() + "/" + room.state.rounds : "PUTARAN " + game.round;
        String heading = progress + (focus < 0 ? "   •   MEJA"
                : selected.isEmpty() && target < 0 ? "   •   SAMBUNGANMU #" + (focus + 1)
                : "   •   TUJUAN #" + (focus + 1));
        // Only the player whose turn it is has a timer, shown after
        // 60 seconds without a move (server sends -1 while hidden).
        timer.removeCallbacks(turnTick);
        turnDeadlineMs = 0;
        if (room != null && room.state != null && room.state.turnSecondsLeft >= 0) {
            heading += "   •   GILIRAN " + game.name(game.turn).toUpperCase();
            turnDeadlineMs = System.currentTimeMillis()
                    + room.state.turnSecondsLeft * 1000L;
        }
        headingBase = heading;
        headingView = label(heading, 11, themeColor(0));
        headingView.setBackground(box(0x26000000, themeColor(2), 999));
        screen.addView(headingView, FILL, dp(compact ? 20 : 28));
        if (turnDeadlineMs > 0) timer.post(turnTick);
        showTable(mine, focus, previousScroll);
        nextPanel();
        String message;
        if (room != null && room.offline) message = "Menyambungkan kembali…";
        else if (room != null && room.sending) message = "Mengirim…";
        else if (room != null && room.state != null && room.state.waiting[me()])
            message = "Kamu sudah dilewatkan otomatis ronde ini. Menunggu ronde berikutnya — kursimu tetap milikmu.";
        else if (game.passed[me()]) message = "Sudah lewat. Tunggu ronde berikutnya.";
        else if (!mine) message = "Giliran " + game.name(game.turn);
        else if (options.isEmpty()) {
            String pok = Game.pokGuide(values);
            message = pok.isEmpty() ? "Tidak ada langkah. Tekan Lewat."
                    : pok + " Tekan Lewat.";
        }
        else if (choice != null && choice.openingSong()) message = "SONG awal +150 · Turunkan semua 20 kartu";
        else if (choice != null) message = choice.group == null ? "Sambung ke kelompok " + (choice.target + 1)
                : choice.group.label();
        else message = game.guidance(values, target, options);
        TextView feedback = label(message, compact ? 12 : 14, GOLD);
        if (message.matches(".*[♠♥♣♦★].*")) cardStrip(feedback);
        screen.addView(feedback, FILL, dp(compact ? 36 : landscape ? 40 : 46));
        LinearLayout controls = row(compact ? 36 : landscape ? 44 : 49);
        cell(controls, playerLabel(me(), 16), 1);
        button(controls, rankOrder ? "Urut: nilai" : "Urut: jenis", false, 1, () -> {
            rankOrder = !rankOrder;
            render();
        });
        button(controls, "Batal", false, .7f,
                selected.isEmpty() && target < 0 && !hintMode ? null : () -> {
            clear();
            render();
        });
        hand(mine);
        LinearLayout actions = row(compact ? 46 : landscape ? 50 : 60);
        button(actions, "Petunjuk", false, 1, options.isEmpty() ? null : () -> suggest(hint(options)));
        boolean pass = mine && options.isEmpty();
        String verb = choice != null && choice.target >= 0 ? "Sambung" : "Turunkan";
        String step = pass ? "Lewat" : choice == null ? verb
                : choice.cards.size() >= HAND_SIZE ? verb + " semua 20 kartu"
                : verb + " " + cardsLabel(choice.cards);
        button(actions, step, true, 1.6f,
                !pass && choice == null ? null : () -> confirmMove(choice));
        if (!mine && room == null) timer.postDelayed(bot, 650);
    }

    private void confirmMove(Move choice) {
        // Ambiguous placement (joker anywhere, a lone card facing two
        // poks of its rank, open-new vs fill): the player picks.
        if (choice != null) {
            List<Move> placements = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (Move move : options) {
                if ((target < 0 || move.target == target) && move.cards.equals(choice.cards)) {
                    String label = move.target < 0 ? move.group.label()
                            : "#" + (move.target + 1) + " · " + move.extended.label();
                    if (labels.contains(label)) continue;
                    placements.add(move);
                    labels.add(label);
                }
            }
            if (placements.size() > 1) {
                Game current = game;
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
                        .setTitle("Pilih sambungan")
                        .setItems(labels.toArray(new String[0]), (d, i) -> {
                            if (current == game) play(placements.get(i));
                        })
                        .setNegativeButton("Batal", null).show();
                return;
            }
        }
        play(choice);
    }

    private void play(Move choice) {
        hintMode = false;
        playSound(moveSound(choice));
        lastOwnMoveAt = System.currentTimeMillis();
        if (room != null) {
            int move = options.indexOf(choice);
            if (choice != null && move < 0) return;
            lastExtension = choice == null ? -1 : choice.target;
            room.send(RoomApi.PLAY, "", "", move);
            return;
        }
        lastExtension = choice == null ? -1 : choice.target;
        if (choice != null && choice.group != null) tableView.scrollTo(0, 0);
        game.play(choice);
        clear();
        render();
    }

    private String cardsLabel(List<Integer> cards) {
        StringBuilder s = new StringBuilder();
        for (int card : cards) {
            if (s.length() > 0) s.append(' ');
            s.append(face(card));
        }
        return s.toString();
    }

    // Chip above a table group, same words as the web client.
    private String groupChip(Game.Group group, boolean stack) {
        if (stack) {
            String[] faces = group.label().split("\\s+");
            return "★ PENUH ×" + faces.length + " · "
                    + faces[0] + "–" + faces[faces.length - 1];
        }
        int first = group.faces.get(0);
        if (group.run) return "SERI " + SUITS.charAt(first / 13);
        for (int face : group.faces)
            if (face < Game.JOKER) return "POK " + RANKS[face % 13];
        return "POK ★";
    }

    private void cardStrip(TextView text) {
        text.setTextColor(INK);
        text.setBackground(box(IVORY, INK, 9));
        text.setPadding(dp(6), dp(2), dp(6), dp(2));
    }

    private void showTable(boolean mine, int focus, int previousScroll) {
        ScrollView scroll = new ScrollView(this);
        GradientDrawable felt = new GradientDrawable();
        felt.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        felt.setGradientCenter(.5f, .38f);
        felt.setGradientRadius(dp(520));
        felt.setColors(new int[]{themeColor(5), themeColor(6), themeColor(7)});
        felt.setCornerRadius(dp(18));
        felt.setStroke(dp(1), themeColor(2));
        scroll.setBackground(felt);
        scroll.setPadding(dp(4), dp(4), dp(4), dp(4));
        scroll.setFillViewport(true);
        scroll.setNestedScrollingEnabled(true);
        LinearLayout rows = column();
        scroll.addView(rows);
        tableView = scroll;
        screen.addView(scroll, FILL, dp(compact ? 48 : 88));
        if (game.table.isEmpty()) {
            TextView suits = label("♠    ♥    ♣    ♦", compact ? 16 : 24, INK);
            cardStrip(suits);
            rows.addView(suits);
            rows.addView(label(mine ? "Giliranmu membuka meja" : "Menunggu pembuka", compact ? 12 : 14, IVORY), FILL, dp(compact ? 20 : 40));
        }
        for (int i = game.table.size() - 1; i >= 0; i--) {
            int index = i;
            Game.Group group = game.table.get(i);
            String cards = group.label();
            // Full run (2..Ace or Ace..K, 13 ranks; spades 2..K, 12) locked and
            // flips shut into one stacked card so the table stays readable;
            // tap to peek at its cards, tap again to fold it back.
            boolean stack = group.fullRun();
            String stackKey = i + ":" + cards;
            boolean peeked = peekedStacks.contains(stackKey);
            // Printed jokers on the table carry the joker glyph plus
            // their represented value (🃏★8♥ warna, 🃏☆8♥ hitam);
            // A♠★ keeps its ace face untouched.
            String shown = cards.replace("JOKER★", "🃏JOKER★")
                    .replace("JOKER☆", "🃏JOKER☆")
                    .replaceAll("(^| )★", "$1🃏★")
                    .replaceAll("(^| )☆", "$1🃏☆");
            if (stack && !peeked) {
                String[] faces = cards.split("\\s+");
                shown = faces[faces.length - 1] + "  ×" + faces.length + " · "
                        + faces[0] + "–" + faces[faces.length - 1] + " · penuh";
            } else if (stack) {
                shown = cards + "  (ketuk untuk lipat)";
            }
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setContentDescription("Kelompok " + (i + 1) + ": " + cards);
            TextView number = label(String.valueOf(i + 1), 14, 0xffffffff);
            GradientDrawable badge = new GradientDrawable();
            badge.setShape(GradientDrawable.OVAL);
            badge.setColor(0xff103975);
            badge.setStroke(dp(1), i == focus ? GOLD : 0xff82b9f5);
            number.setBackground(badge);
            LinearLayout.LayoutParams circle = new LinearLayout.LayoutParams(dp(34), dp(34));
            circle.setMargins(dp(3), 0, dp(6), 0);
            line.addView(number, circle);
            LinearLayout stackColumn = column();
            TextView chip = label(groupChip(group, stack), 10,
                    stack ? themeColor(9) : themeColor(0));
            chip.setBackground(box(stack ? themeColor(2) : 0x59000000, themeColor(2), 999));
            chip.setPadding(dp(8), dp(1), dp(8), dp(1));
            LinearLayout.LayoutParams chipAt = new LinearLayout.LayoutParams(AUTO, AUTO);
            chipAt.gravity = Gravity.START;
            chipAt.setMargins(0, dp(3), 0, dp(3));
            stackColumn.addView(chip, chipAt);
            TextView sequence = label(shown, shown.length() > 30 ? 13 : 17, INK);
            sequence.setPadding(dp(6), dp(6), dp(6), dp(6));
            sequence.setMinHeight(dp(46));
            sequence.setBackground(box(i == focus ? GOLD : IVORY, stack ? GOLD : INK, 10));
            stackColumn.addView(sequence, new LinearLayout.LayoutParams(FILL, AUTO));
            line.addView(stackColumn, new LinearLayout.LayoutParams(0, AUTO, 1));
            if (stack) line.setOnClickListener(v -> {
                if (!peekedStacks.remove(stackKey)) peekedStacks.add(stackKey);
                if (target == index) target = -1;
                render();
            });
            else if (mine && game.opened[me()]) line.setOnClickListener(v -> {
                hintMode = false;
                target = target == index ? -1 : index;
                render();
            });
            rows.addView(line, FILL, AUTO);
            if (stack && !peeked && motionEnabled()) {
                line.setRotationY(88f);
                line.animate().rotationY(0).setDuration(480).start();
            }
            if (focus == i) scroll.post(() -> scroll.scrollTo(0, line.getTop()));
        }
        if (focus < 0) scroll.post(() -> scroll.scrollTo(0, previousScroll));
    }

    private TextView handCard(int c, boolean chosen) {
        // Printed jokers carry a real joker picture: JOKER WARNA (52)
        // coloured, JOKER HITAM (54) black. A♠★ keeps its ace face.
        boolean printed = isPrintedJoker(c);
        String caption = printed ? "JOKER" + (c == JOKER_BLACK ? "☆" : "★")
                : c == WILD_ACE ? "A♠\n★"
                : RANKS[c % 13] + "\n" + SUITS.charAt(c / 13);
        TextView card = label(caption, compact ? 18 : 21,
                printed ? (c == JOKER_BLACK ? 0xff22262b : 0xff8a1c34)
                        : c < JOKER && c / 13 % 2 == 1 ? RED : INK);
        if (printed) {
            JokerDrawable art = new JokerDrawable(c == JOKER_BLACK);
            // Jester Klasik art is portrait 100x140 like a real card face.
            art.setBounds(0, 0, dp(compact ? 30 : 38), dp(compact ? 42 : 53));
            card.setCompoundDrawables(null, art, null, null);
            card.setCompoundDrawablePadding(dp(1));
        }
        card.setPadding(0, 0, 0, dp(2));
        card.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
            // A♠ uses a wide emoji glyph on some Android versions.
            float width = (right - left) * (c == WILD_ACE ? .46f : .69f);
            float size = Math.min((bottom - top - dp(4)) * .39f, width);
            // "JOKER★" is six glyphs: keep it inside the compact card width.
            card.setTextSize(TypedValue.COMPLEX_UNIT_PX, isPrintedJoker(c) ? size * .38f : size);
        });
        GradientDrawable paper = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                chosen ? new int[]{0xfffff6b5, GOLD, 0xffffaf35}
                        : c == JOKER ? new int[]{0xfffff3d6, 0xffffd9a8}
                        : c == JOKER_BLACK ? new int[]{0xfff4f1ea, 0xffd8d3c8}
                        : new int[]{0xffffffff, 0xfffffdf5, 0xffe6dfcf});
        paper.setCornerRadius(dp(5));
        paper.setStroke(dp(1), chosen ? 0xffffe48d : 0xfffcf8ee);
        int edge = chosen ? 0xffb57313 : 0xffa89e86;
        LayerDrawable layers = new LayerDrawable(new GradientDrawable[]{box(edge, edge, 5), paper});
        layers.setLayerInset(1, 0, 0, 0, dp(2));
        card.setBackground(layers);
        card.setElevation(dp(chosen ? 7 : 2));
        // Normal hand: every card stays bright. Only Petunjuk mode dims
        // the cards it did not suggest (BangBoss, 28 Dec 2026 14:53 WIB).
        if (hintMode && !chosen) card.setAlpha(.55f);
        card.setContentDescription((printed ? (c == JOKER_BLACK ? "JOKER HITAM" : "JOKER WARNA") : face(c))
                + (chosen ? hintMode ? " disarankan Petunjuk" : " dipilih" : ""));
        return card;
    }

    private void hand(boolean mine) {
        screen.setClipChildren(false);
        List<Integer> cards = game.hands.get(me());
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) order.add(i);
        if (rankOrder) Collections.sort(order, (a,b) -> Integer.compare(
                cards.get(a) >= JOKER ? 13 : cards.get(a) % 13,
                cards.get(b) >= JOKER ? 13 : cards.get(b) % 13));
        int columns = HAND_SIZE / 2;
        for (int start = 0; start < cards.size(); start += columns) {
            LinearLayout bar = row(compact ? 66 : landscape ? 74 : 84);
            bar.setClipChildren(false);
            bar.setWeightSum(columns);
            for (int j = start; j < Math.min(cards.size(), start + columns); j++) {
                int index = order.get(j);
                TextView card = handCard(cards.get(index), selected.contains(index));
                if (mine) card.setOnClickListener(v -> {
                    hintMode = false;
                    if (!selected.remove((Integer) index)) selected.add(index);
                    if (selected.isEmpty() || selected.size() >= 3) target = -1;
                    render();
                });
                LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, FILL, 1);
                slot.setMargins(dp(1), dp(10), dp(1), dp(4));
                bar.addView(card, slot);
                motion.show(card, index, j, selected.contains(index), dp(7), landscape);
            }
        }
    }

    private Move match(List<Integer> values) {
        for (Move move : options) {
            if ((target == -1 || move.target == target) && move.cards.equals(values)) return move;
        }
        // Redirect like the web client: a tapped group that cannot take
        // these cards (e.g. a lone 5♠ that must enter the pok instead
        // of sambung the tapped run) must not be a dead end.
        for (Move move : options) {
            if (move.cards.equals(values)) return move;
        }
        return null;
    }

    private void suggest(Move move) {
        clear();
        target = move.target;
        if (move.openingSong()) {
            for (int i = 0; i < HAND_SIZE; i++) selected.add(i);
        } else {
            List<Integer> hand = game.hands.get(me());
            for (int card : move.cards) {
                for (int i = 0; i < hand.size(); i++) {
                    if (hand.get(i) == card && !selected.contains(i)) {
                        selected.add(i);
                        break;
                    }
                }
            }
        }
        hintMode = true;
        render();
    }

    // Rekap per ronde as a real table (BangBoss, 28 Dec 2026): one row
    // per player in total-points ranking order, one column per round
    // plus Total; unplayed rounds are an em dash. The table scrolls
    // sideways on small screens instead of squeezing the font.
    private HorizontalScrollView recapTableView(String[] names, int[][] scores, int rounds) {
        int totalRounds = Math.max(rounds, scores.length);
        int[] totals = new int[PLAYERS];
        for (int[] row : scores) for (int i = 0; i < PLAYERS; i++) totals[i] += row[i];
        Integer[] order = new Integer[PLAYERS];
        for (int i = 0; i < PLAYERS; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> totals[b] != totals[a]
                ? Integer.compare(totals[b], totals[a]) : Integer.compare(a, b));
        LinearLayout table = column();
        table.setGravity(Gravity.START);
        LinearLayout header = new LinearLayout(this);
        header.addView(recapCell("Pemain", 110, true));
        for (int r = 0; r < totalRounds; r++)
            header.addView(recapCell("Ronde " + (r + 1), 64, true));
        header.addView(recapCell("Total", 64, true));
        table.addView(header);
        for (int seat : order) {
            LinearLayout row = new LinearLayout(this);
            row.addView(recapCell(names[seat], 110, false));
            for (int r = 0; r < totalRounds; r++)
                row.addView(recapCell(r < scores.length
                        ? TableRecap.signed(scores[r][seat]) : "—", 64, false));
            row.addView(recapCell(TableRecap.signed(totals[seat]), 64, true));
            table.addView(row);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(table);
        return scroll;
    }

    private TextView recapCell(String text, int widthDp, boolean bold) {
        TextView cell = label(text, 14, bold ? GOLD : IVORY);
        cell.setPadding(dp(8), dp(6), dp(8), dp(6));
        cell.setBackground(box(0x59000000, themeColor(2), 4));
        cell.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), AUTO));
        return cell;
    }

    // Result image data: ranking/recap/details plus room detail, play
    // time and duration (BangBoss, 28 Dec 2026). PvP timing comes from
    // the room server; solo timing is recorded on this device.
    private ResultImage resultImageModel() {
        RoomApi.State table = room == null ? null : room.state;
        String[] names = new String[PLAYERS];
        for (int p = 0; p < PLAYERS; p++) names[p] = game.name(p);
        int[][] scores;
        int totalRounds;
        if (table != null && table.scores.length > 0) {
            scores = table.scores;
            totalRounds = table.rounds;
        } else {
            int[] row = new int[PLAYERS];
            for (int p = 0; p < PLAYERS; p++) row[p] = game.hasPoints(p) ? game.points(p) : 0;
            scores = new int[][]{row};
            totalRounds = table != null ? table.rounds : 1;
        }
        String[] details = new String[PLAYERS];
        for (int p = 0; p < PLAYERS; p++)
            details[p] = game.hasPoints(p) ? game.pointDetails(p) : "poin tidak tersedia";
        boolean finished = table == null || table.finished();
        String title = finished ? "Peringkat akhir"
                : "Hasil ronde " + table.roundNumber();
        if (table != null)
            return new ResultImage(title, game.result(),
                    ResultImage.roomDetail(table.code, names),
                    table.startedAt, table.roundStartedAt,
                    table.finishedAt > 0 ? table.finishedAt : System.currentTimeMillis(),
                    names, scores, totalRounds, details);
        if (!game.matchId.equals(soloFinishedMatch)) {
            soloFinishedMatch = game.matchId;
            soloFinishedAt = System.currentTimeMillis();
        }
        return new ResultImage(title, game.result(),
                ResultImage.roomDetail("", names),
                soloStartedAt, soloStartedAt, soloFinishedAt,
                names, scores, totalRounds, details);
    }

    private void finishScreen() {
        String result = ResultLog.save(this, game, room != null);
        RoomApi.State table = room == null ? null : room.state;
        boolean finalRound = table != null && table.rounds > 1 && table.finished();
        ResultImage imageModel = resultImageModel();
        boolean iWon = game.result().startsWith(game.name(me()) + " menang");
        if (iWon) {
            TextView crown = label("♛", 54, themeColor(3));
            screen.addView(crown, FILL, AUTO);
            if (motionEnabled()) {
                crown.setScaleX(.4f);
                crown.setScaleY(.4f);
                crown.setRotation(-10f);
                crown.animate().scaleX(1).scaleY(1).rotation(0).setDuration(550).start();
                FrameLayout confetti = new FrameLayout(this);
                java.util.Random random = new java.util.Random(28);
                int[] confettiColors = {themeColor(0), themeColor(2), themeColor(3), MINT};
                for (int i = 0; i < 42; i++) {
                    TextView piece = label("", 8, IVORY);
                    piece.setBackground(box(confettiColors[i % confettiColors.length],
                            confettiColors[i % confettiColors.length], 2));
                    FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(dp(8), dp(13));
                    at.leftMargin = dp(random.nextInt(340));
                    at.topMargin = -dp(16);
                    confetti.addView(piece, at);
                    piece.animate().translationY(dp(560)).rotation(680)
                            .setStartDelay(random.nextInt(900))
                            .setDuration(1900 + random.nextInt(1300)).start();
                }
                screen.addView(confetti, FILL, dp(1));
            }
            String winKey = game.matchId + ":" + game.round + ":"
                    + (table != null && table.finished());
            if (!lastWinCue.equals(winKey)) {
                lastWinCue = winKey;
                playSound("menang");
                vibrate(45, 60, 90);
            }
        }
        LinearLayout images = row(55);
        button(images, "Simpan gambar", false, 1, () -> ResultLog.saveResultImage(this, imageModel));
        button(images, "Bagikan", true, 1, () -> ResultLog.shareResultImage(this, imageModel));
        if (table != null && table.rounds > 1) {
            if (finalRound) {
                String recap = ResultLog.saveTable(this, table.tableId, table.names, table.scores);
                TableRecap standings = new TableRecap(recap);
                screen.addView(label(standings.championTitle(), 26, GOLD), FILL, AUTO);
                screen.addView(label(standings.summary(), 15, IVORY), FILL, AUTO);
            } else {
                screen.addView(label("RONDE " + table.roundNumber() + " / " + table.rounds, 16, MINT), FILL, AUTO);
                screen.addView(label(room.offline ? "Menyambungkan kembali…" :
                        "Kartu dibagikan otomatis " + RoomApi.BREAK_SECONDS + " detik setelah ronde selesai.",
                        15, IVORY), FILL, AUTO);
            }
        }
        if (table != null && table.rounds > 1 && table.scores.length > 0) {
            screen.addView(label("Rekap per ronde", 18, MINT), FILL, AUTO);
            screen.addView(recapTableView(table.names, table.scores, table.rounds), FILL, AUTO);
            if (!table.finished()) {
                screen.addView(label("Ronde berikutnya: "
                        + table.names[Game.nextFirstPlayer(table.scores)]
                        + " turun pertama (poin tertinggi ronde ini).", 15, MINT), FILL, AUTO);
            }
        }
        if (finalRound) {
            screen.addView(label("Ronde terakhir (R" + table.rounds + "): " + game.result(), 18, MINT), FILL, AUTO);
        } else {
            screen.addView(label(game.result(), 28, GOLD), FILL, dp(compact ? 52 : 90));
        }
        screen.addView(label(game.passes == PLAYERS ? "Semua lewat • Poin tertinggi menang" : "Kartu habis",
                16, MINT), FILL, dp(compact ? 36 : 48));
        if (room == null) screen.addView(label(TableRecap.offlineRanking(game), 16, IVORY), FILL, AUTO);
        nextPanel();
        if (room == null) screen.addView(label("Rekap akhir", 18, MINT), FILL, AUTO);
        for (int p = 0; p < PLAYERS; p++) {
            boolean available = game.hasPoints(p);
            String score = "poin tidak tersedia";
            if (available) {
                int points = game.points(p);
                score = (points > 0 ? "+" : "") + points + " poin";
            }
            TextView summary = label(game.name(p) + " · " + game.hands.get(p).size()
                    + " kartu · " + score, 16, GOLD);
            summary.setPadding(0, dp(10), 0, dp(3));
            screen.addView(summary, FILL, AUTO);
            if (available) {
                TextView details = label(game.pointDetails(p), 14, INK);
                cardStrip(details);
                screen.addView(details, FILL, AUTO);
            }
        }
        if (table != null && !table.finished()) return;
        LinearLayout actions = row(55);
        button(actions, "Bagikan teks", false, 1, () -> ResultLog.share(this, result));
        if (room == null) button(actions, "Main lagi", true, 1, this::start);
        button(row(50), "Kembali ke awal", false, 1, this::exitRoom);
    }
}
