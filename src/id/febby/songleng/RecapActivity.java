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

public final class RecapActivity extends Activity {
    private static final int PNG = 1, JPEG = 2;
    private static final int INK = 0xff082f2b, GOLD = 0xffffcf73, IVORY = 0xfffff8e8;
    private Bitmap image;
    private LinearLayout actions;
    private boolean sharing;

    static void open(Activity activity, String result, boolean sharing) {
        activity.startActivity(new Intent(activity, RecapActivity.class)
                .putExtra("result", result).putExtra("sharing", sharing));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        sharing = getIntent().getBooleanExtra("sharing", false);
        TableRecap recap = new TableRecap(getIntent().getStringExtra("result"));
        image = draw(recap);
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
        preview.setContentDescription(recap.summary());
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

    private static Bitmap draw(TableRecap recap) {
        int rankingHeight = 134 + 66 * recap.standings.length;
        int height = 458 + rankingHeight + 102 * recap.scores.length;
        Bitmap bitmap = Bitmap.createBitmap(1440, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(INK);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(GOLD);
        paint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        paint.setTextSize(68);
        canvas.drawText("SONG LENG", 56, 108, paint);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(36);
        paint.setColor(IVORY);
        canvas.drawText("Rekap akhir  •  " + recap.scores.length + " ronde", 58, 174, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(recap.date, 1384, 174, paint);
        paint.setColor(GOLD);
        canvas.drawText("Total poin", 1340, 270, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Peringkat akhir", 88, 270, paint);
        for (int i = 0; i < recap.standings.length; i++) {
            int p = recap.standings[i];
            int top = 294 + i * 66;
            boolean first = recap.ranks[p] == 1;
            paint.setColor(first ? GOLD : 0xff135644);
            canvas.drawRoundRect(40, top, 1400, top + 60, 14, 14, paint);
            paint.setColor(first ? INK : IVORY);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(recap.ranks[p] + ".", 88, top + 43, paint);
            canvas.drawText(recap.names[p], 200, top + 43, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(TableRecap.signed(recap.totals[p]), 1340, top + 43, paint);
        }
        canvas.translate(0, rankingHeight);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xff226450);
        canvas.drawRoundRect(40, 224, 1400, 322, 18, 18, paint);
        paint.setColor(IVORY);
        canvas.drawText("Ronde", 144, 285, paint);
        for (int p = 0; p < recap.names.length; p++) {
            String name = recap.names[p];
            paint.setTextSize(36);
            paint.setTextSize(36 * Math.min(1, 214 / paint.measureText(name)));
            canvas.drawText(name, 358 + 230 * p, 285, paint);
        }
        paint.setTextSize(42);
        for (int r = 0; r <= recap.scores.length; r++) {
            boolean total = r == recap.scores.length;
            int y = 330 + r * 102;
            paint.setColor(total ? GOLD : r % 2 == 0 ? IVORY : 0xffd9eee5);
            canvas.drawRoundRect(40, y, 1400, y + 94, 16, 16, paint);
            paint.setColor(INK);
            canvas.drawText(total ? "Total" : Integer.toString(r + 1), 144, y + 62, paint);
            for (int p = 0; p < recap.names.length; p++) {
                int points = total ? recap.totals[p] : recap.scores[r][p];
                canvas.drawText(TableRecap.signed(points), 358 + 230 * p, y + 62, paint);
            }
        }
        return bitmap;
    }

    private void export(int type) {
        if (sharing) {
            write(type, null);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(type == PNG ? "image/png" : "image/jpeg")
                .putExtra(Intent.EXTRA_TITLE, "SONG-LENG" + (type == PNG ? ".png" : ".jpg"));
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
                    else message("Rekap tersimpan.");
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
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Rekap SONG LENG", uri));
        try {
            startActivity(Intent.createChooser(intent, "Bagikan rekap"));
        } catch (ActivityNotFoundException e) {
            message("Tidak ada aplikasi untuk berbagi.");
        }
    }

    private void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
