package id.febby.songleng;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Data behind the result image (BangBoss, 28 Dec 2026): the saved/shared
 * PNG carries the room detail, play time and duration next to ranking,
 * per-round recap and last-round point details. Pure data + formatting
 * (no Android imports) so ResultLogTest can verify it on the JVM.
 * Never carries a seat token or any secret.
 */
final class ResultImage {
    final String title;       // "Hasil ronde 1" / "Peringkat akhir"
    final String result;      // "Febby menang!"
    final String roomDetail;  // "PvP · Ruang 12345678 · Host: Febby · Pemain: ..."
    final long startedAt;     // epoch ms, first deal of the match, 0 = unknown
    final long roundStartedAt;
    final long finishedAt;    // epoch ms, this result, 0 = unknown
    final String[] names;
    final int[][] scores;     // completed rounds, may be shorter than totalRounds
    final int totalRounds;
    final String[] details;   // last-round point detail per player, may be empty
    final int[] totals;
    final Integer[] standings;
    final int[] ranks;

    ResultImage(String title, String result, String roomDetail,
                long startedAt, long roundStartedAt, long finishedAt,
                String[] names, int[][] scores, int totalRounds, String[] details) {
        this.title = title;
        this.result = result;
        this.roomDetail = roomDetail;
        this.startedAt = startedAt;
        this.roundStartedAt = roundStartedAt;
        this.finishedAt = finishedAt;
        this.names = names.clone();
        this.scores = scores;
        this.totalRounds = Math.max(totalRounds, scores.length);
        this.details = details == null ? new String[0] : details.clone();
        totals = new int[names.length];
        for (int[] row : scores)
            for (int p = 0; p < names.length; p++) totals[p] += row[p];
        standings = new Integer[names.length];
        ranks = new int[names.length];
        for (int p = 0; p < names.length; p++) standings[p] = p;
        Arrays.sort(standings, (a, b) -> totals[b] != totals[a]
                ? Integer.compare(totals[b], totals[a]) : Integer.compare(a, b));
        for (int i = 0; i < standings.length; i++) {
            int p = standings[i];
            ranks[p] = i > 0 && totals[p] == totals[standings[i - 1]]
                    ? ranks[standings[i - 1]] : i + 1;
        }
    }

    static String roomDetail(String code, String[] names) {
        String players = String.join(", ", names);
        if (code != null && !code.isEmpty())
            return "PvP · Ruang " + code + " · Host: " + names[0] + " · Pemain: " + players;
        return "Lawan komputer · " + names[0] + " vs " + String.join(", ",
                Arrays.copyOfRange(names, 1, names.length));
    }

    /** "12 mnt 34 dtk", "1 j 05 mnt", "45 dtk". */
    static String duration(long ms) {
        long seconds = Math.max(0, ms / 1000);
        long hours = seconds / 3600, minutes = seconds % 3600 / 60, rest = seconds % 60;
        if (hours > 0) return hours + " j " + String.format(Locale.ROOT, "%02d", minutes) + " mnt";
        if (minutes > 0) return minutes + " mnt " + String.format(Locale.ROOT, "%02d", rest) + " dtk";
        return rest + " dtk";
    }

    /** Indonesian local time, e.g. "28 Des 2026, 14:02 WIB". */
    static String dateTime(long epochMs, TimeZone zone) {
        SimpleDateFormat format = new SimpleDateFormat("d MMM yyyy, HH:mm z", new Locale("in", "ID"));
        format.setTimeZone(zone);
        return format.format(new Date(epochMs));
    }

    String dateTime(long epochMs) {
        return dateTime(epochMs, TimeZone.getDefault());
    }

    /** Honest duration line: whole match, this round only, or unrecorded. */
    String durationLine() {
        if (startedAt > 0 && finishedAt >= startedAt)
            return "Durasi permainan: " + duration(finishedAt - startedAt);
        if (roundStartedAt > 0 && finishedAt >= roundStartedAt)
            return "Durasi ronde ini: " + duration(finishedAt - roundStartedAt);
        return "Durasi: tidak tercatat (sesi lama)";
    }

    String timeLine() {
        if (startedAt > 0 && finishedAt > 0)
            return "Mulai " + dateTime(startedAt) + " · Selesai " + dateTime(finishedAt);
        if (finishedAt > 0) return "Selesai " + dateTime(finishedAt);
        return "Waktu main: tidak tercatat (sesi lama)";
    }

    List<String> metaLines() {
        return Arrays.asList(roomDetail, timeLine(), durationLine());
    }

    /** Plain-text twin of the image, for share text / clipboard fallback. */
    String summary() {
        StringBuilder text = new StringBuilder("SONG LENG · ").append(title)
                .append('\n').append(result);
        for (String line : metaLines()) text.append('\n').append(line);
        text.append("\n\nPeringkat berdasarkan total poin");
        for (int p : standings)
            text.append('\n').append(ranks[p]).append(". ").append(names[p])
                    .append("   ").append(TableRecap.signed(totals[p]));
        text.append("\n\nRekap per ronde");
        for (int p : standings) {
            text.append('\n').append(names[p]).append(": ");
            for (int r = 0; r < totalRounds; r++)
                text.append(r == 0 ? "" : " · ")
                        .append(r < scores.length ? TableRecap.signed(scores[r][p]) : "—");
            text.append(" · Total ").append(TableRecap.signed(totals[p]));
        }
        if (details.length == names.length) {
            text.append("\n\nRincian poin ronde ").append(Math.max(1, scores.length));
            for (int p = 0; p < names.length; p++)
                text.append('\n').append(names[p]).append(": ").append(details[p]);
        }
        return text.toString();
    }

    String fileName() {
        long when = finishedAt > 0 ? finishedAt : System.currentTimeMillis();
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date(when));
        String round = title.replaceAll("[^0-9]", "");
        return "song-leng-hasil-" + (round.isEmpty() ? "akhir" : "ronde-" + round)
                + "-" + stamp + ".png";
    }

    // Tab/newline encoding for the RecapActivity intent. Fields escape
    // backslash, tab and newline so names/details survive verbatim.
    String encode() {
        StringBuilder text = new StringBuilder("RESULT-IMAGE-1");
        for (String field : new String[]{title, result, roomDetail})
            text.append('\n').append(escape(field));
        text.append('\n').append(startedAt).append('\t').append(roundStartedAt)
                .append('\t').append(finishedAt).append('\t').append(totalRounds);
        for (String name : names) text.append('\n').append(escape(name));
        text.append('\n').append(scores.length);
        for (int[] row : scores) {
            text.append('\n');
            for (int p = 0; p < row.length; p++)
                text.append(p == 0 ? "" : "\t").append(row[p]);
        }
        text.append('\n').append(details.length);
        for (String detail : details) text.append('\n').append(escape(detail));
        return text.toString();
    }

    static ResultImage decode(String encoded) {
        String[] lines = encoded.split("\n", -1);
        int at = 0;
        if (!lines[at++].equals("RESULT-IMAGE-1")) throw new IllegalArgumentException("Bukan gambar hasil.");
        String title = unescape(lines[at++]), result = unescape(lines[at++]),
                room = unescape(lines[at++]);
        String[] times = lines[at++].split("\t");
        String[] names = new String[Game.PLAYERS];
        for (int p = 0; p < names.length; p++) names[p] = unescape(lines[at++]);
        int[][] scores = new int[Integer.parseInt(lines[at++])][Game.PLAYERS];
        for (int r = 0; r < scores.length; r++) {
            String[] row = lines[at++].split("\t");
            for (int p = 0; p < names.length; p++) scores[r][p] = Integer.parseInt(row[p]);
        }
        String[] details = new String[Integer.parseInt(lines[at++])];
        for (int p = 0; p < details.length; p++) details[p] = unescape(lines[at++]);
        return new ResultImage(title, result, room,
                Long.parseLong(times[0]), Long.parseLong(times[1]), Long.parseLong(times[2]),
                names, scores, Integer.parseInt(times[3]), details);
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
    }

    private static String unescape(String value) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                text.append(next == 't' ? '\t' : next == 'n' ? '\n' : next);
            } else text.append(c);
        }
        return text.toString();
    }

    /** Old final-recap log entries still render as an image. */
    static ResultImage fromTableRecap(TableRecap recap) {
        List<String> names = new ArrayList<>(Arrays.asList(recap.names));
        return new ResultImage("Peringkat akhir", recap.championTitle().replace('\n', ' '),
                "PvP · " + String.join(", ", names), 0, 0, 0,
                recap.names, recap.scores, recap.scores.length, new String[0]);
    }
}
