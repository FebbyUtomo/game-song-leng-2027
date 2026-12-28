package id.febby.songleng;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class ResultLog {
    private static SharedPreferences storage(Context context) {
        return context.getSharedPreferences("results", Context.MODE_PRIVATE);
    }

    static String save(Context context, Game game, boolean online) {
        SharedPreferences log = storage(context);
        String key = (online ? "online:" : "offline:") + game.matchId;
        String previous = log.getString(key, null);
        if (previous != null) return previous;

        return store(context, key, format(game, online, timestamp()));
    }

    static String saveTable(Context context, String tableId, String[] names, int[][] scores) {
        String key = "table:" + tableId;
        String previous = storage(context).getString(key, null);
        if (previous != null) return previous;
        return store(context, key, TableRecap.encode(timestamp(), names, scores));
    }

    static String tableText(String result) {
        return new TableRecap(result).summary();
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
    }

    private static String store(Context context, String key, String result) {
        SharedPreferences log = storage(context);
        if (!log.edit().putString(key, result).commit()) {
            // A failed commit still updates the in-memory preferences.
            log.edit().remove(key).apply();
            Toast.makeText(context, "Log gagal disimpan. Hasil masih bisa dibagikan.",
                    Toast.LENGTH_LONG).show();
        }
        return result;
    }

    static String format(Game game, boolean online, String date) {
        StringBuilder text = new StringBuilder(date).append(online ? " • Daring" : " • Luring")
                .append('\n').append(game.result())
                .append("\nPutaran ").append(game.round)
                .append(game.passes == Game.PLAYERS ? " • Semua lewat" : " • Kartu habis");
        if (!online) text.append("\n\n").append(TableRecap.offlineRanking(game)).append("\n\nRekap akhir");
        for (int p = 0; p < Game.PLAYERS; p++) {
            List<Integer> hand = game.hands.get(p);
            text.append("\n\n").append(game.name(p)).append(" · ").append(hand.size()).append(" kartu · ");
            if (!game.hasPoints(p)) {
                text.append("poin tidak tersedia");
            } else {
                text.append(TableRecap.signed(game.points(p))).append(" poin\n").append(game.pointDetails(p));
            }
        }
        return text.toString();
    }

    static void show(Activity activity) {
        List<String> results = new ArrayList<>();
        for (Object value : storage(activity).getAll().values()) results.add((String) value);
        Collections.sort(results, Collections.reverseOrder());
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle("Log hasil").setNegativeButton("Tutup", null);
        if (results.isEmpty()) {
            dialog.setMessage("Belum ada permainan yang selesai.");
        } else {
            String[] labels = new String[results.size()];
            for (int i = 0; i < labels.length; i++) {
                String result = results.get(i);
                String[] lines = result.split("\n", 3);
                labels[i] = lines[0] + "\n" + lines[1];
            }
            dialog.setItems(labels, (d, i) -> {
                String result = results.get(i);
                boolean table = TableRecap.isTable(result);
                AlertDialog.Builder detailDialog = new AlertDialog.Builder(activity,
                        android.R.style.Theme_Material_Light_Dialog_Alert)
                        .setTitle(table ? "Rekap akhir" : "Hasil permainan")
                        .setMessage(table ? tableText(result) : result)
                        .setNegativeButton("Kembali", (detail, which) -> show(activity))
                        .setPositiveButton("Bagikan", (detail, which) -> share(activity, result));
                if (table) detailDialog.setNeutralButton("Simpan", (detail, which) -> saveImage(activity, result));
                detailDialog.show();
            });
        }
        dialog.show();
    }

    static void saveImage(Activity activity, String result) {
        RecapActivity.open(activity, result, false);
    }

    static void saveResultImage(Activity activity, ResultImage model) {
        RecapActivity.openImage(activity, model, false);
    }

    static void shareResultImage(Activity activity, ResultImage model) {
        RecapActivity.openImage(activity, model, true);
    }

    static void share(Activity activity, String result) {
        if (TableRecap.isTable(result)) {
            RecapActivity.open(activity, result, true);
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "SONG LENG\n" + result);
        try {
            activity.startActivity(Intent.createChooser(send, "Bagikan hasil"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "Tidak ada aplikasi untuk berbagi.", Toast.LENGTH_SHORT).show();
        }
    }
}
