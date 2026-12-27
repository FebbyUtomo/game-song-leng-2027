package id.febby.songleng;

import java.util.Arrays;
import java.util.Random;

public class ResultLogTest {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) {
        tableRecaps();
        Game game = new Game(new Random(1), new String[]{"Raka", "Sari", "Wira", "Nisa", "Tono"});
        game.hands.set(0, Arrays.asList(Game.JOKER, 12, 6));
        game.hands.get(1).clear();
        game.bonus[1] = 50;
        game.hands.set(2, Arrays.asList(2, 3));
        game.hands.set(3, Arrays.asList(1, 4));
        game.hands.set(4, Arrays.asList(12, 10));
        game.over = true;
        String result = ResultLog.format(game, false, "2026-12-27 16:00:00");
        check(result.startsWith("2026-12-27 16:00:00 • Luring\n" + game.result()));
        check(result.contains("Peringkat akhir\n1. Sari · +50 poin\n2. Wira · -7 poin"
                + "\n2. Nisa · -7 poin\n4. Tono · -20 poin\n5. Raka · -67 poin"
                + "\n\nRekap akhir\n\nRaka · 3 kartu"));
        check(result.contains("Raka · 3 kartu · -67 poin\n" + game.pointDetails(0)));
        check(result.contains("Sari · 0 kartu · +50 poin\nLENG (+50)"));
        game.bonus[1] = 100;
        check(ResultLog.format(game, true, "2026-12-27 16:00:00")
                .contains("Sari · 0 kartu · +100 poin\nSONG (+100)"));
        game.bonus[1] = 150;
        check(ResultLog.format(game, true, "2026-12-27 16:00:00")
                .contains("Sari · 0 kartu · +150 poin\nSONG awal (+150)"));
        for (int p = 0; p < Game.PLAYERS; p++) check(result.contains(game.name(p) + " · "));

        game.hands.set(2, Arrays.asList(-1, -1));
        game.legacyServer = true;
        String online = ResultLog.format(game, true, "2026-12-27 16:00:00");
        check(online.contains("• Daring"));
        check(!online.contains("Peringkat akhir"));
        check(online.contains("Wira · 2 kartu · poin tidak tersedia"));
        check(online.contains("Sari · 0 kartu · poin tidak tersedia"));
        game.legacyServer = false;
        game.passes = Game.PLAYERS;
        game.bonus[1] = 0;
        game.hands.set(1, Arrays.asList(Game.JOKER));
        game.hands.set(2, Arrays.asList(2, 3));
        String passed = ResultLog.format(game, false, "2026-12-27 16:00:00");
        check(passed.contains("Sari menang!"));
        check(passed.contains("Peringkat akhir\n1. Wira · -7 poin\n1. Nisa · -7 poin"
                + "\n3. Tono · -20 poin\n4. Sari · -50 poin\n5. Raka · -67 poin"));
        System.out.println("Ringkasan Log dan Bagikan lulus.");
    }

    private static void tableRecaps() {
        String[] names = {"Raka", "Sari", "Wira", "Nisa", "Tono"};
        String date = "2026-12-27 16:00:00";
        check(!TableRecap.isTable(date + " • Daring\nRaka menang!"));
        for (int rounds : new int[]{3, 5, 10}) {
            int[][] scores = new int[rounds][Game.PLAYERS];
            scores[0] = new int[]{50, -67, 0, -10, -2};
            scores[rounds - 1] = new int[]{-10, 150, 0, -50, 100};
            String encoded = TableRecap.encode(date, names, scores);
            check(TableRecap.isTable(encoded));
            TableRecap recap = new TableRecap(encoded);
            check(recap.date.equals(date) && Arrays.equals(names, recap.names));
            check(Arrays.deepEquals(scores, recap.scores));
            check(Arrays.equals(recap.totals, new int[]{40, 83, 0, -60, 98}));
            check(Arrays.equals(recap.standings, new Integer[]{4, 1, 0, 2, 3}));
            check(recap.championTitle().equals("Juara pertandingan\nTono"));
            check(recap.summary().startsWith("Peringkat akhir\n1. Tono · +98 poin"));
            check(recap.summary().contains("5. Nisa · -60 poin\n\nRekap akhir"));
            check(ResultLog.tableText(encoded).contains("Sari · Total +83"));
            check(ResultLog.tableText(encoded).contains("R" + rounds + ": +100"));
        }
        int[][] tied = {{-10, 0, -10, -5, -5}, {0, -5, 0, 0, 0}, {0, 0, 0, -5, 0}};
        TableRecap recap = new TableRecap(TableRecap.encode(date, names, tied));
        check(Arrays.equals(recap.standings, new Integer[]{1, 4, 0, 2, 3}));
        check(Arrays.equals(recap.ranks, new int[]{3, 1, 3, 3, 1}));
        check(recap.championTitle().equals("Juara bersama\nSari, Tono"));
        for (int rounds : new int[]{2, 11}) {
            try {
                TableRecap.encode(date, names, new int[rounds][Game.PLAYERS]);
                throw new AssertionError();
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("3–10"));
            }
        }
    }
}
