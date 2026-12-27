package id.febby.songleng;

import java.util.Arrays;
import java.util.Random;

public class ResultLogTest {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) {
        Game game = new Game(new Random(1), new String[]{"Raka", "Sari", "Wira", "Nisa", "Tono"});
        game.hands.set(0, Arrays.asList(Game.JOKER, 12, 6));
        game.hands.get(1).clear();
        game.bonus[1] = 50;
        game.over = true;
        String result = ResultLog.format(game, false, "2026-12-27 16:00:00");
        check(result.startsWith("2026-12-27 16:00:00 • Luring\n" + game.result()));
        check(result.contains("Raka · 3 kartu · -67 poin\n" + game.pointDetails(0)));
        check(result.contains("Sari · 0 kartu · 50 poin\nLENG (+50)"));
        for (int p = 0; p < Game.PLAYERS; p++) check(result.contains(game.name(p) + " · "));

        game.hands.set(2, Arrays.asList(-1, -1));
        game.legacyServer = true;
        String online = ResultLog.format(game, true, "2026-12-27 16:00:00");
        check(online.contains("• Daring"));
        check(online.contains("Wira · 2 kartu · poin tidak tersedia"));
        check(online.contains("Sari · 0 kartu · poin tidak tersedia"));
        System.out.println("Ringkasan Log dan Bagikan lulus.");
    }
}
