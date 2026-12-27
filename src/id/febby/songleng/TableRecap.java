package id.febby.songleng;

final class TableRecap {
    private static final String TITLE = " • Rekap akhir";
    final String date;
    final String[] names = new String[Game.PLAYERS];
    final int[][] scores;
    final int[] totals = new int[Game.PLAYERS];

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
    }

    static String signed(int points) {
        return points > 0 ? "+" + points : Integer.toString(points);
    }

    String summary() {
        StringBuilder text = new StringBuilder("Rekap akhir • ").append(scores.length).append(" ronde");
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
