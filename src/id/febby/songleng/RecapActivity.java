package id.febby.songleng;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Preview + export of the result image (BangBoss, 28 Dec 2026): ranking,
 * per-round recap, last-round point details, room detail, play time and
 * duration on one green-gold PNG. Save goes through the system document
 * picker (Downloads/gallery, no storage permission); share sends the PNG
 * through RecapProvider with the text summary attached.
 */
public final class RecapActivity extends Activity {
    private static final int PNG = 1, JPEG = 2;
    private static final int INK = 0xff06231c, GOLD = 0xffffda89, IVORY = 0xfffff8e8;
    private static final int MINT = 0xffa2debf, PANEL = 0x1affffff;
    private Bitmap image;
    private ResultImage model;
    private LinearLayout actions;
    private boolean sharing;

    static void open(Activity activity, String result, boolean sharing) {
        activity.startActivity(new Intent(activity, RecapActivity.class)
                .putExtra("result", result).putExtra("sharing", sharing));
    }

    static void openImage(Activity activity, ResultImage model, boolean sharing) {
        activity.startActivity(new Intent(activity, RecapActivity.class)
                .putExtra("image", model.encode()).putExtra("sharing", sharing));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        sharing = getIntent().getBooleanExtra("sharing", false);
        String encoded = getIntent().getStringExtra("image");
        model = encoded != null ? ResultImage.decode(encoded)
                : ResultImage.fromTableRecap(new TableRecap(getIntent().getStringExtra("result")));
        image = draw(model);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(INK);
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        ImageView preview = new ImageView(this);
        preview.setImageBitmap(image);
        preview.setContentDescription(model.summary());
        page.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        actions = new LinearLayout(this);
        for (int type : new int[]{PNG, JPEG}) {
            Button button = new Button(this);
            button.setText((sharing ? "Bagikan " : "Simpan ") + (type == PNG ? "PNG" : "JPEG"));
            button.setOnClickListener(v -> export(type));
            actions.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        }
        page.addView(actions);
        setContentView(page);
    }

    private static List<String> wrap(Paint paint, String text, float maxWidth) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split("\\s+")) {
            if (!line.isEmpty() && paint.measureText(line + " " + word) > maxWidth) {
                lines.add(line);
                line = word;
            } else line = line.isEmpty() ? word : line + " " + word;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    private static Bitmap draw(ResultImage model) {
        int W = 1080, M = 56, width = W - 2 * M;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(30);
        List<String> meta = new ArrayList<>();
        for (String line : model.metaLines()) meta.addAll(wrap(paint, line, width));
        paint.setTextSize(28);
        List<String> details = new ArrayList<>();
        for (int p = 0; p < model.details.length; p++)
            details.addAll(wrap(paint, model.names[p] + ": " + model.details[p], width));
        int recapRows = model.names.length + 1;
        int height = 300 + meta.size() * 42 + 70 + model.names.length * 60
                + 80 + recapRows * 54 + (details.isEmpty() ? 40 : 80 + details.size() * 40) + 70;
        Bitmap bitmap = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xff0d3b2e);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4);
        paint.setColor(0xffc9a24b);
        canvas.drawRect(18, 18, W - 18, height - 18, paint);
        paint.setStyle(Paint.Style.FILL);
        int y = 104;
        paint.setColor(GOLD);
        paint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        paint.setTextSize(58);
        canvas.drawText("♠ SONG LENG", M, y, paint);
        y += 76;
        paint.setColor(IVORY);
        paint.setTextSize(46);
        canvas.drawText(model.title, M, y, paint);
        y += 56;
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(34);
        paint.setColor(MINT);
        canvas.drawText(model.result, M, y, paint);
        y += 58;
        paint.setTextSize(30);
        paint.setColor(0xffe8f2e4);
        for (String line : meta) { canvas.drawText(line, M, y, paint); y += 42; }
        y += 28;
        paint.setColor(GOLD);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(36);
        canvas.drawText("Peringkat berdasarkan total poin", M, y, paint);
        y += 24;
        for (int p : model.standings) {
            y += 60;
            boolean first = model.ranks[p] == 1;
            paint.setColor(first ? 0xffc9a24b : PANEL);
            canvas.drawRoundRect(M, y - 44, W - M, y + 10, 12, 12, paint);
            paint.setColor(first ? INK : IVORY);
            paint.setTextSize(34);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(model.ranks[p] + ". " + model.names[p], M + 22, y - 6, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(TableRecap.signed(model.totals[p]), W - M - 22, y - 6, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
        y += 76;
        paint.setColor(GOLD);
        paint.setTextSize(36);
        canvas.drawText("Rekap per ronde", M, y, paint);
        y += 24;
        int cols = model.totalRounds + 2;
        float nameW = Math.min(280, width * .3f);
        float colW = (width - nameW) / (cols - 1);
        paint.setTextSize(cols > 8 ? 24 : 28);
        int rowH = 54, tableTop = y + 14;
        y += rowH;
        tableRow(canvas, paint, model, null, y, M, W, nameW, colW, 0);
        int index = 0;
        for (int p : model.standings) {
            y += rowH;
            tableRow(canvas, paint, model, p, y, M, W, nameW, colW, index++);
        }
        // Full grid over the row fills, like .recap-table on the web
        // result screen: inner lines pale, outer border gold.
        int tableBottom = tableTop + rowH * recapRows;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setColor(0x47ffffff);
        for (int r = 1; r < recapRows; r++)
            canvas.drawLine(M, tableTop + rowH * r, W - M, tableTop + rowH * r, paint);
        for (int c = 1; c < cols; c++) {
            float x = M + nameW + colW * (c - 1);
            canvas.drawLine(x, tableTop, x, tableBottom, paint);
        }
        paint.setStrokeWidth(3);
        paint.setColor(0xa6ffda89);
        canvas.drawRect(M, tableTop, W - M, tableBottom, paint);
        paint.setStyle(Paint.Style.FILL);
        if (!details.isEmpty()) {
            y += 76;
            paint.setColor(GOLD);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(36);
            canvas.drawText("Rincian poin ronde " + Math.max(1, model.scores.length), M, y, paint);
            y += 52;
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(28);
            paint.setColor(0xffe8f2e4);
            for (String line : details) { canvas.drawText(line, M, y, paint); y += 40; }
        }
        return bitmap;
    }

    private static void tableRow(Canvas canvas, Paint paint, ResultImage model, Integer player,
                                 int y, int M, int W, float nameW, float colW, int index) {
        boolean head = player == null;
        // Dark gold header, alternating player rows, gold Total column;
        // the grid lines are stroked over these fills in draw().
        paint.setColor(head ? 0xff061d20 : index % 2 == 1 ? PANEL : 0x24000000);
        canvas.drawRect(M, y - 40, W - M, y + 14, paint);
        if (!head) {
            paint.setColor(0x29c9a24b);
            canvas.drawRect(M + nameW + colW * model.totalRounds, y - 40, W - M, y + 14, paint);
        }
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(head ? GOLD : IVORY);
        String name = head ? "Pemain" : model.names[player];
        while (name.length() > 1 && paint.measureText(name) > nameW - 32)
            name = name.substring(0, name.length() - 2) + "…";
        canvas.drawText(name, M + 16, y, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        for (int r = 0; r <= model.totalRounds; r++) {
            boolean total = r == model.totalRounds;
            String text = head ? (total ? "Total" : "Ronde " + (r + 1))
                    : total ? TableRecap.signed(model.totals[player])
                    : r < model.scores.length ? TableRecap.signed(model.scores[r][player]) : "—";
            paint.setColor(head || total ? GOLD : IVORY);
            canvas.drawText(text, M + nameW + colW * (r + 1) - 14, y, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private void export(int type) {
        if (sharing) {
            write(type, null);
            return;
        }
        String name = model.fileName();
        if (type == JPEG) name = name.replace(".png", ".jpg");
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(type == PNG ? "image/png" : "image/jpeg")
                .putExtra(Intent.EXTRA_TITLE, name);
        try {
            startActivityForResult(intent, type);
        } catch (ActivityNotFoundException e) {
            message("Pemilih berkas tidak tersedia.");
        }
    }

    @Override protected void onActivityResult(int type, int code, Intent data) {
        super.onActivityResult(type, code, data);
        if (code == RESULT_OK && data != null && data.getData() != null) write(type, data.getData());
    }

    private void write(int type, Uri target) {
        actions.setVisibility(LinearLayout.INVISIBLE);
        new Thread(() -> {
            try {
                Uri uri = target != null ? target : RecapProvider.create(this, type == PNG ? ".png" : ".jpg");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    Bitmap.CompressFormat format = type == PNG ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG;
                    if (out == null || !image.compress(format, 95, out)) throw new IOException();
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (sharing) share(uri, type);
                    else message("Gambar hasil tersimpan.");
                });
            } catch (IOException | SecurityException e) {
                runOnUiThread(() -> message("Gagal menyimpan gambar. Coba lagi."));
            } finally {
                runOnUiThread(() -> actions.setVisibility(LinearLayout.VISIBLE));
            }
        }).start();
    }

    private void share(Uri uri, int type) {
        Intent intent = new Intent(Intent.ACTION_SEND).setType(type == PNG ? "image/png" : "image/jpeg")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, model.summary())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Hasil SONG LENG", uri));
        try {
            startActivity(Intent.createChooser(intent, "Bagikan hasil"));
        } catch (ActivityNotFoundException e) {
            message("Tidak ada aplikasi untuk berbagi.");
        }
    }

    private void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
