package id.febby.songleng;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static id.febby.songleng.Game.*;

public class MainActivity extends Activity {
    private static final int GOLD = 0xffffcf73, INK = 0xff082f2b, IVORY = 0xfffff8e8;
    private static final int MINT = 0xffa2debf, FELT = 0xff135644, RED = 0xffbc3240;
    private static final int FILL = -1, AUTO = -2;
    private final Handler timer = new Handler();
    private final ArrayList<Integer> selected = new ArrayList<>();
    private Game game;
    private LinearLayout screen;
    private ScrollView tableView;
    private List<Move> options;
    private boolean rankOrder;
    private int target = -1;
    private int lastExtension = -1;
    private final Runnable bot = () -> {
        game.play(hint(game.moves()));
        render();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            game = (Game) state.getSerializable("game");
            rankOrder = state.getBoolean("rank");
            lastExtension = state.getInt("extension", -1);
        }
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{INK, FELT, 0xff062520}));
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        screen = column();
        screen.setPadding(dp(12), dp(8), dp(12), dp(10));
        page.addView(screen);
        page.getViewTreeObserver().addOnGlobalLayoutListener(() -> fitTable(page));
        setContentView(page);
    }

    private void fitTable(ScrollView page) {
        if (tableView == null) return;
        int available = page.getHeight() - page.getPaddingTop() - page.getPaddingBottom()
                - screen.getPaddingTop() - screen.getPaddingBottom();
        for (int i = 0; i < screen.getChildCount(); i++) {
            View child = screen.getChildAt(i);
            if (child != tableView) available -= child.getMeasuredHeight();
        }
        int height = Math.max(dp(88), available);
        if (height != tableView.getLayoutParams().height) {
            tableView.getLayoutParams().height = height;
            tableView.requestLayout();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    @Override protected void onPause() {
        timer.removeCallbacks(bot);
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putSerializable("game", game);
        out.putBoolean("rank", rankOrder);
        out.putInt("extension", lastExtension);
        super.onSaveInstanceState(out);
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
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
        TextView t = label(title, primary ? 16 : 14, primary ? INK : IVORY);
        t.setBackground(box(primary ? GOLD : INK, primary ? GOLD : 0xff42856d, 12));
        if (action == null) t.setAlpha(.5f);
        else t.setOnClickListener(v -> action.run());
        cell(bar, t, weight);
    }

    private void start() {
        game = new Game(new Random());
        lastExtension = -1;
        rankOrder = false;
        clear();
        render();
    }

    private void clear() {
        target = -1;
        selected.clear();
    }

    private void home() {
        TextView title = label("SONG LENG", 42, GOLD);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        screen.addView(title, FILL, dp(76));
        screen.addView(label("M E J A   N U S A N T A R A", 12, MINT));
        LinearLayout fan = row(220);
        for (int i = 0; i < 3; i++) {
            TextView card = label(RANKS[i + 10] + "\n♥", 36, RED);
            card.setBackground(box(IVORY, GOLD, 10));
            card.setRotation((i - 1) * 15);
            card.setTranslationY(i == 1 ? -dp(15) : 0);
            card.setElevation(dp(5));
            fan.addView(card, dp(79), dp(124));
        }
        screen.addView(label("Kamu melawan 3 komputer", 17, IVORY), FILL, dp(32));
        screen.addView(label("Tanpa internet   •   20 kartu per pemain", 14, MINT), FILL, dp(44));
        button(row(62), "Mulai bermain", true, 1, this::start);
        button(row(56), "Cara bermain", false, 1, this::rules);
    }

    private void rules() {
        new AlertDialog.Builder(this).setTitle("Cara bermain")
            .setMessage("Varian Leng empat pemain • Dua pak remi dengan empat joker. Tiap pemain mendapat 20 kartu. Sisanya disisihkan. Tidak ada ambil atau buang.\n\n"
                + "1   Buka dengan seri\nPilih minimal tiga kartu berurutan satu lambang, misalnya 5♥ 6♥ 7♥. As boleh di awal atau akhir, bukan di tengah. Satu joker (★) boleh mengganti satu kartu seri.\n\n"
                + "2   Setelah membuka\nTiap giliran, turunkan satu seri baru, tiga atau empat kartu senilai berlambang berbeda, atau sambung satu kartu biasa ke kelompok mana pun di meja. Ketuk baris meja untuk memilih tujuan.\n\n"
                + "3   Menang\nHabiskan kartumu duluan. Jika tak ada langkah, tekan Lewat. Bila semua lewat berturut-turut, sisa kartu paling sedikit menang. Jumlah sama berarti seri.\n\n"
                + "Petunjuk memilihkan langkah. Ketuk kartu terpilih untuk membatalkan pilihan.")
            .setPositiveButton("Mengerti", null).show();
    }

    private void menu() {
        new AlertDialog.Builder(this).setTitle("Kembali ke awal?")
            .setMessage("Permainan ini akan berakhir.")
            .setNegativeButton("Lanjut bermain", null)
            .setPositiveButton("Keluar", (d, i) -> {
                game = null;
                clear();
                render();
            }).show();
    }

    private void render() {
        timer.removeCallbacks(bot);
        int previousScroll = tableView == null ? 0 : tableView.getScrollY();
        tableView = null;
        screen.removeAllViews();
        if (game == null) {
            home();
            return;
        }
        LinearLayout top = row(50);
        TextView logo = label("SONG LENG", 19, GOLD);
        logo.setTypeface(Typeface.SERIF, Typeface.BOLD);
        cell(top, logo, 2);
        button(top, "Aturan", false, 1, this::rules);
        button(top, "Menu", false, 1, this::menu);
        if (game.over) {
            finishScreen();
            return;
        }
        boolean mine = game.turn == 0;
        options = mine ? game.moves() : Collections.emptyList();
        LinearLayout opponents = row(70);
        for (int p = 1; p < 4; p++) {
            LinearLayout player = column();
            boolean active = p == game.turn;
            player.setBackground(box(active ? FELT : INK, active ? GOLD : 0xff36705c, 12));
            player.addView(label(NAMES[p] + "  •  " + game.hands.get(p).size(), 15, IVORY));
            TextView status = label(active ? "Memilih…" : game.last[p].isEmpty() ? "Siap" : game.last[p],
                    12, active ? GOLD : MINT);
            if (!active && game.last[p].startsWith("+") && !game.last[p].endsWith("kartu"))
                cardStrip(status);
            player.addView(status);
            cell(opponents, player, 1);
        }
        List<Integer> values = new ArrayList<>();
        for (int index : selected) values.add(game.hands.get(0).get(index));
        Collections.sort(values);
        Move choice = match(values);
        int focus = choice != null ? choice.target : target;
        if (focus < 0 && selected.isEmpty()) focus = lastExtension;
        String heading = "PUTARAN " + game.round + (focus < 0 ? "   •   MEJA"
                : selected.isEmpty() && target < 0 ? "   •   SAMBUNGANMU #" + (focus + 1)
                : "   •   TUJUAN #" + (focus + 1));
        screen.addView(label(heading, 12, MINT), FILL, dp(28));
        showTable(mine, focus, previousScroll);
        String message;
        if (!mine) message = "Giliran " + NAMES[game.turn];
        else if (options.isEmpty()) message = "Tidak ada langkah. Tekan Lewat.";
        else if (choice != null) message = choice.group == null ? "Sambung ke kelompok " + (choice.target + 1)
                : choice.group.label();
        else message = game.guidance(values, target, options);
        TextView feedback = label(message, 14, GOLD);
        if (message.matches(".*[♠♥♣♦★].*")) cardStrip(feedback);
        screen.addView(feedback, FILL, dp(46));
        LinearLayout controls = row(49);
        cell(controls, label("Kamu  •  " + game.hands.get(0).size(), 16, IVORY), 1);
        button(controls, rankOrder ? "Urut: nilai" : "Urut: jenis", false, 1, () -> {
            rankOrder = !rankOrder;
            render();
        });
        button(controls, "Batal", false, .7f, selected.isEmpty() && target < 0 ? null : () -> {
            clear();
            render();
        });
        hand(mine);
        LinearLayout actions = row(60);
        button(actions, "Petunjuk", false, 1, options.isEmpty() ? null : () -> suggest(hint(options)));
        boolean pass = mine && options.isEmpty();
        button(actions, pass ? "Lewat" : choice != null && choice.target >= 0 ? "Sambung" : "Turunkan",
                true, 1.6f, !pass && choice == null ? null : () -> confirmMove(choice));
        if (!mine) timer.postDelayed(bot, 650);
    }

    private void confirmMove(Move choice) {
        if (choice != null && choice.cards.contains(JOKER)) {
            List<Move> placements = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (Move move : options) {
                if (move.cards.equals(choice.cards)) {
                    placements.add(move);
                    labels.add(move.group.label());
                }
            }
            if (placements.size() > 1) {
                new AlertDialog.Builder(this).setTitle("Pilih posisi joker")
                        .setItems(labels.toArray(new String[0]), (d, i) -> play(placements.get(i)))
                        .setNegativeButton("Batal", null).show();
                return;
            }
        }
        play(choice);
    }

    private void play(Move choice) {
        lastExtension = choice == null ? -1 : choice.target;
        if (choice != null && choice.group != null) tableView.scrollTo(0, 0);
        game.play(choice);
        clear();
        render();
    }

    private void cardStrip(TextView text) {
        text.setTextColor(INK);
        text.setBackground(box(IVORY, INK, 9));
        text.setPadding(dp(6), dp(2), dp(6), dp(2));
    }

    private void showTable(boolean mine, int focus, int previousScroll) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(box(0x60002520, 0xff528970, 15));
        scroll.setFillViewport(true);
        scroll.setNestedScrollingEnabled(true);
        LinearLayout rows = column();
        scroll.addView(rows);
        tableView = scroll;
        screen.addView(scroll, FILL, dp(88));
        if (game.table.isEmpty()) {
            TextView suits = label("♠    ♥    ♣    ♦", 24, INK);
            cardStrip(suits);
            rows.addView(suits);
            rows.addView(label("Giliranmu membuka meja", 14, IVORY), FILL, dp(40));
        }
        for (int i = game.table.size() - 1; i >= 0; i--) {
            int index = i;
            String cards = game.table.get(i).label();
            TextView line = label((i + 1) + "   │   " + cards, cards.length() > 30 ? 13 : 17, INK);
            line.setPadding(dp(6), dp(6), dp(6), dp(6));
            line.setMinHeight(dp(46));
            line.setBackground(box(i == focus ? GOLD : IVORY, INK, 10));
            if (mine && game.opened[0]) line.setOnClickListener(v -> {
                target = target == index ? -1 : index;
                render();
            });
            rows.addView(line, FILL, AUTO);
            if (focus == i) scroll.post(() -> scroll.scrollTo(0, line.getTop()));
        }
        if (focus < 0) scroll.post(() -> scroll.scrollTo(0, previousScroll));
    }

    private void hand(boolean mine) {
        List<Integer> cards = game.hands.get(0);
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) order.add(i);
        if (rankOrder) Collections.sort(order, (a,b) -> Integer.compare(
                cards.get(a) == JOKER ? 13 : cards.get(a) % 13,
                cards.get(b) == JOKER ? 13 : cards.get(b) % 13));
        for (int start = 0; start < 21; start += 7) {
            LinearLayout bar = row(65);
            for (int j = start; j < start + 7; j++) {
                if (j >= cards.size()) {
                    cell(bar, new View(this), 1);
                    continue;
                }
                int index = order.get(j);
                int c = cards.get(index);
                boolean chosen = selected.contains(index);
                TextView card = label(c == JOKER ? "★" : RANKS[c % 13] + "\n" + SUITS.charAt(c / 13),
                        20, c / 13 % 2 == 1 ? RED : INK);
                card.setBackground(box(chosen ? GOLD : IVORY, chosen ? GOLD : 0xffd8cfb9, 7));
                card.setTranslationY(chosen ? -dp(5) : 0);
                card.setContentDescription((c == JOKER ? "Joker" : face(c)) + (chosen ? " dipilih" : ""));
                if (mine) card.setOnClickListener(v -> {
                    if (!selected.remove((Integer) index)) selected.add(index);
                    if (selected.size() != 1) target = -1;
                    render();
                });
                cell(bar, card, 1);
            }
        }
    }

    private Move match(List<Integer> values) {
        for (Move move : options) {
            if ((target == -1 || move.target == target) && move.cards.equals(values)) return move;
        }
        return null;
    }

    private void suggest(Move move) {
        clear();
        target = move.target;
        for (int card : move.cards) selected.add(game.hands.get(0).indexOf(card));
        render();
    }

    private void finishScreen() {
        screen.addView(label(game.result(), 32, GOLD), FILL, dp(90));
        screen.addView(label(game.passes == 4 ? "Semua lewat • Sisa tersedikit menang" : "Kartu habis",
                16, MINT), FILL, dp(48));
        for (int p = 0; p < 4; p++) {
            LinearLayout line = row(55);
            cell(line, label(NAMES[p], 18, IVORY), 1);
            cell(line, label(game.hands.get(p).size() + " kartu", 18, GOLD), 1);
        }
        button(row(64), "Main lagi", true, 1, this::start);
        button(row(56), "Kembali ke awal", false, 1, () -> {
            game = null;
            render();
        });
    }
}
