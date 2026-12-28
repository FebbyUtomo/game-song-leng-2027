package id.febby.songleng;

import java.util.Arrays;

final class TableRecap {
    private static final String TITLE = " • Rekap akhir";
    final String date;
    final String[] names = new String[Game.PLAYERS];
    final int[][] scores;
    final int[] totals = new int[Game.PLAYERS];
    final Integer[] standings = new Integer[Game.PLAYERS];
    final int[] ranks = new int[Game.PLAYERS];

    static boolean isTable(String result) {
        int end = result.indexOf('\n');
        return end >= 0 && result.substring(0, end).endsWith(TITLE);
    }

    static String encode(String date, String[] names, int[][] scores) {
        if (names.length != Game.PLAYERS || scores.length < 3 || scores.length > 10)
            throw new IllegalArgumentException("Rekap membutuhkan lima pemain dan 3–10 ronde.");
        StringBuilder text = new StringBuilder(date).append(TITLE)
                .append('\n').append(scores.length).append(" ronde • Daring");
        for (int p = 0; p < names.length; p++) {
            text.append('\n').append(names[p].replaceAll("[\\r\\n\\t]", " "));
            for (int[] round : scores) {
                if (round.length != names.length) throw new IllegalArgumentException("Ronde belum lengkap.");
                text.append('\t').append(round[p]);
            }
        }
        return text.toString();
    }

    TableRecap(String result) {
        String[] lines = result.split("\n");
        date = lines[0].substring(0, lines[0].length() - TITLE.length());
        scores = new int[lines[2].split("\t").length - 1][Game.PLAYERS];
        for (int p = 0; p < names.length; p++) {
            String[] fields = lines[p + 2].split("\t");
            names[p] = fields[0];
            for (int r = 0; r < scores.length; r++) {
                scores[r][p] = Integer.parseInt(fields[r + 1]);
                totals[p] += scores[r][p];
            }
        }
        rank(totals, standings, ranks);
    }

    private static void rank(int[] totals, Integer[] standings, int[] ranks) {
        for (int p = 0; p < standings.length; p++) standings[p] = p;
        Arrays.sort(standings, (a, b) -> Integer.compare(totals[b], totals[a]));
        for (int i = 0; i < standings.length; i++) {
            int p = standings[i];
            ranks[p] = i > 0 && totals[p] == totals[standings[i - 1]]
                    ? ranks[standings[i - 1]] : i + 1;
        }
    }

    static String signed(int points) {
        return points > 0 ? "+" + points : Integer.toString(points);
    }

    String championTitle() {
        StringBuilder winners = new StringBuilder();
        for (int p : standings) {
            if (ranks[p] != 1) break;
            if (winners.length() > 0) winners.append(", ");
            winners.append(names[p]);
        }
        return (ranks[standings[1]] == 1 ? "Juara bersama" : "Juara pertandingan") + "\n" + winners;
    }

    static String offlineRanking(Game game) {
        String[] names = new String[Game.PLAYERS];
        int[] totals = new int[Game.PLAYERS];
        Integer[] standings = new Integer[Game.PLAYERS];
        int[] ranks = new int[Game.PLAYERS];
        for (int p = 0; p < Game.PLAYERS; p++) {
            names[p] = game.name(p);
            totals[p] = game.points(p);
        }
        rank(totals, standings, ranks);
        return ranking(names, totals, standings, ranks);
    }

    private static String ranking(String[] names, int[] totals, Integer[] standings, int[] ranks) {
        StringBuilder text = new StringBuilder("Peringkat akhir");
        for (int p : standings) {
            text.append('\n').append(ranks[p]).append(". ").append(names[p])
                    .append(" · ").append(signed(totals[p])).append(" poin");
        }
        return text.toString();
    }

    String summary() {
        StringBuilder text = new StringBuilder(ranking(names, totals, standings, ranks));
        text.append("\n\nRekap akhir • ").append(scores.length).append(" ronde");
        for (int p = 0; p < names.length; p++) {
            text.append("\n\n").append(names[p]).append(" · Total ").append(signed(totals[p]));
            for (int r = 0; r < scores.length; r++) {
                text.append(r == 0 ? "\n" : "  ·  ").append("R").append(r + 1)
                        .append(": ").append(signed(scores[r][p]));
            }
        }
        return text.toString();
    }
}
