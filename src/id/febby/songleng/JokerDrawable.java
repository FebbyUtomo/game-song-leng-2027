package id.febby.songleng;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * Printed-joker face art, "Jester Klasik" (BangBoss's pick, 28 Dec 2026
 * 14:29 WIB): a detailed classic playing-card jester in a 100x140
 * portrait frame — three curled hat points with gold bells, white clown
 * face, ruffle collar, diamond costume, vertical JOKER lettering on
 * both edges like a real joker card, plus the wild star. Drawn as
 * native vector shapes, no external assets, mirroring the web SVG.
 * Two palettes: JOKER WARNA (red/teal/gold) and JOKER HITAM
 * (black/grey/silver). The wild ace A♠★ never uses this art.
 */
final class JokerDrawable extends Drawable {
    private final boolean black;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    JokerDrawable(boolean black) {
        this.black = black;
    }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        float u = Math.min(w / 100f, h / 140f);
        float ox = b.left + (w - 100 * u) / 2, oy = b.top + (h - 140 * u) / 2;
        int hatA = black ? 0xff22262b : 0xffc32044;
        int hatB = black ? 0xff565d66 : 0xff0e7a6d;
        int hatC = black ? 0xff3a3f46 : 0xff7b2d8b;
        int bell = black ? 0xffc7ccd1 : 0xfff2c14e;
        int skin = black ? 0xfff2efe8 : 0xfffff1dc;
        int cheek = black ? 0xffb9bec4 : 0xfff6a6a6;
        int nose = black ? 0xff22262b : 0xffe2543e;
        int hair = black ? 0xff454b53 : 0xffe07b2a;
        int frame = black ? 0xff565d66 : 0xffb57313;
        int costume = black ? 0xff2b2f36 : 0xff14532d;
        int ink = 0xff22262b;
        int white = 0xffffffff;

        // Ornate double frame with corner suit ornaments.
        stroke(canvas, frame, 2f * u);
        canvas.drawRoundRect(rect(ox, oy, u, 3, 3, 97, 137), 8 * u, 8 * u, paint);
        paint.setStrokeWidth(.8f * u);
        canvas.drawRoundRect(rect(ox, oy, u, 7, 7, 93, 133), 6 * u, 6 * u, paint);
        text(canvas, hatA, ox, oy, u, "♠", 17.5f, 17, 9);
        text(canvas, hatB, ox, oy, u, "♥", 83.5f, 17, 9);
        text(canvas, hatB, ox, oy, u, "♣", 17.5f, 131, 9);
        text(canvas, hatA, ox, oy, u, "♦", 83.5f, 131, 9);
        // Vertical JOKER lettering on both edges, like a real joker card.
        verticalText(canvas, hatA, ox, oy, u, 13, -90);
        verticalText(canvas, hatA, ox, oy, u, 87, 90);

        // Costume shoulders with diamond pattern (behind collar).
        Path shoulders = new Path();
        shoulders.moveTo(ox + 24 * u, oy + 138 * u);
        shoulders.cubicTo(ox + 27 * u, oy + 119 * u, ox + 38 * u, oy + 111 * u,
                ox + 50 * u, oy + 111 * u);
        shoulders.cubicTo(ox + 62 * u, oy + 111 * u, ox + 73 * u, oy + 119 * u,
                ox + 76 * u, oy + 138 * u);
        shoulders.close();
        fill(canvas, costume, shoulders);
        diamond(canvas, hatA, ox, oy, u, 38, 128);
        diamond(canvas, hatB, ox, oy, u, 62, 128);
        diamond(canvas, bell, ox, oy, u, 50, 132);

        // Three curled hat points.
        fill(canvas, hatA, curve(ox, oy, u,
                42, 44, 30, 36, 17, 38, 11, 27, 19, 25, 23, 19, 21, 10,
                31, 16, 39, 27, 43, 38));
        fill(canvas, hatB, curve(ox, oy, u,
                58, 44, 70, 36, 83, 38, 89, 27, 81, 25, 77, 19, 79, 10,
                69, 16, 61, 27, 57, 38));
        fill(canvas, hatC, curve(ox, oy, u,
                39, 42, 41, 26, 45, 15, 50, 7, 55, 15, 59, 26, 61, 42,
                54, 37, 46, 37, 39, 42));
        circle(canvas, bell, ox, oy, u, 28, 30, 2.4f);
        circle(canvas, bell, ox, oy, u, 72, 30, 2.4f);
        circle(canvas, bell, ox, oy, u, 50, 24, 2.4f);
        // Gold bells with highlights at every point tip.
        bell(canvas, bell, frame, ox, oy, u, 21, 10);
        bell(canvas, bell, frame, ox, oy, u, 79, 10);
        bell(canvas, bell, frame, ox, oy, u, 50, 7);

        // Hair tufts and ears.
        circle(canvas, hair, ox, oy, u, 30, 60, 6);
        circle(canvas, hair, ox, oy, u, 70, 60, 6);
        circle(canvas, skin, ox, oy, u, 31, 70, 4);
        circle(canvas, skin, ox, oy, u, 69, 70, 4);
        // White clown face.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(skin);
        canvas.drawOval(rect(ox, oy, u, 31, 46, 69, 92), paint);
        stroke(canvas, ink, .8f * u);
        canvas.drawOval(rect(ox, oy, u, 31, 46, 69, 92), paint);
        // Hat band over the forehead, dotted.
        fill(canvas, hatC, curve(ox, oy, u,
                32, 50, 41, 45.5f, 59, 45.5f, 68, 50, 67, 54, 66, 58, 66, 58,
                59, 54, 41, 54, 34, 58, 33, 54, 32, 50, 32, 50));
        circle(canvas, bell, ox, oy, u, 41, 51, 1.8f);
        circle(canvas, bell, ox, oy, u, 50, 49, 1.8f);
        circle(canvas, bell, ox, oy, u, 59, 51, 1.8f);
        // Brows, eyes with highlights.
        stroke(canvas, ink, 1.8f * u);
        paint.setStrokeCap(Paint.Cap.ROUND);
        arc(canvas, ox, oy, u, 38, 62, 42.5f, 59, 47, 62);
        arc(canvas, ox, oy, u, 53, 62, 57.5f, 59, 62, 62);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(white);
        canvas.drawOval(rect(ox, oy, u, 39.1f, 63, 45.9f, 71), paint);
        canvas.drawOval(rect(ox, oy, u, 54.1f, 63, 60.9f, 71), paint);
        circle(canvas, ink, ox, oy, u, 42.5f, 67.5f, 1.9f);
        circle(canvas, ink, ox, oy, u, 57.5f, 67.5f, 1.9f);
        circle(canvas, white, ox, oy, u, 43.2f, 66.7f, .7f);
        circle(canvas, white, ox, oy, u, 58.2f, 66.7f, .7f);
        // Rosy cheeks and the red nose.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(cheek);
        canvas.drawOval(rect(ox, oy, u, 32.4f, 72.8f, 41.6f, 79.2f), paint);
        canvas.drawOval(rect(ox, oy, u, 58.4f, 72.8f, 67.6f, 79.2f), paint);
        circle(canvas, nose, ox, oy, u, 50, 73, 5);
        circle(canvas, white, ox, oy, u, 48.3f, 71.3f, 1.6f);
        // Wide grin with teeth.
        fill(canvas, 0xff7f1d1d, curve(ox, oy, u,
                38, 82, 44, 88.5f, 56, 88.5f, 62, 82, 56, 85, 44, 85, 38, 82));
        fill(canvas, white, curve(ox, oy, u,
                41, 83.5f, 45.5f, 85.75f, 54.5f, 85.75f, 59, 83.5f,
                58.25f, 85, 57.5f, 86.5f, 57.5f, 86.5f,
                53.75f, 88.25f, 46.25f, 88.25f, 42.5f, 86.5f,
                41.75f, 85, 41, 83.5f, 41, 83.5f));
        stroke(canvas, ink, 1.6f * u);
        arc(canvas, ox, oy, u, 38, 82, 50, 95, 62, 82);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(skin);
        canvas.drawRect(rect(ox, oy, u, 44, 88, 56, 105), paint);
        // Layered ruffle collar with the wild-star medallion.
        circle(canvas, hatB, ox, oy, u, 33, 103, 7);
        circle(canvas, hatA, ox, oy, u, 67, 103, 7);
        circle(canvas, hatA, ox, oy, u, 41, 108, 7.5f);
        circle(canvas, hatB, ox, oy, u, 59, 108, 7.5f);
        circle(canvas, bell, ox, oy, u, 50, 110, 8);
        stroke(canvas, frame, 1f * u);
        canvas.drawCircle(ox + 50 * u, oy + 110 * u, 8 * u, paint);
        text(canvas, ink, ox, oy, u, black ? "☆" : "★", 50, 114.5f, 11);
    }

    private RectF rect(float ox, float oy, float u,
                       float left, float top, float right, float bottom) {
        return new RectF(ox + left * u, oy + top * u, ox + right * u, oy + bottom * u);
    }

    /** Closed path: start point, then cubic segments of 6 coordinates. */
    private Path curve(float ox, float oy, float u, float... p) {
        Path path = new Path();
        path.moveTo(ox + p[0] * u, oy + p[1] * u);
        for (int i = 2; i + 5 < p.length; i += 6)
            path.cubicTo(ox + p[i] * u, oy + p[i + 1] * u,
                    ox + p[i + 2] * u, oy + p[i + 3] * u,
                    ox + p[i + 4] * u, oy + p[i + 5] * u);
        path.close();
        return path;
    }

    private void fill(Canvas canvas, int color, Path path) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }

    private void stroke(Canvas canvas, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setStrokeWidth(width);
    }

    private void arc(Canvas canvas, float ox, float oy, float u,
                     float x1, float y1, float cx, float cy, float x2, float y2) {
        Path path = new Path();
        path.moveTo(ox + x1 * u, oy + y1 * u);
        path.quadTo(ox + cx * u, oy + cy * u, ox + x2 * u, oy + y2 * u);
        canvas.drawPath(path, paint);
    }

    private void circle(Canvas canvas, int color, float ox, float oy, float u,
                        float cx, float cy, float r) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawCircle(ox + cx * u, oy + cy * u, r * u, paint);
    }

    private void bell(Canvas canvas, int bell, int frame, float ox, float oy, float u,
                      float cx, float cy) {
        circle(canvas, bell, ox, oy, u, cx, cy, 5);
        stroke(canvas, frame, 1f * u);
        canvas.drawCircle(ox + cx * u, oy + cy * u, 5 * u, paint);
        circle(canvas, 0xffffffff, ox, oy, u, cx - 1.5f, cy - 1.5f, 1.6f);
    }

    private void diamond(Canvas canvas, int color, float ox, float oy, float u,
                         float cx, float cy) {
        Path path = new Path();
        path.moveTo(ox + cx * u, oy + (cy - 6) * u);
        path.lineTo(ox + (cx + 5) * u, oy + cy * u);
        path.lineTo(ox + cx * u, oy + (cy + 6) * u);
        path.lineTo(ox + (cx - 5) * u, oy + cy * u);
        path.close();
        fill(canvas, color, path);
    }

    private void text(Canvas canvas, int color, float ox, float oy, float u,
                      String value, float cx, float baseline, float size) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTypeface(Typeface.SERIF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size * u);
        canvas.drawText(value, ox + cx * u, oy + baseline * u, paint);
    }

    private void verticalText(Canvas canvas, int color, float ox, float oy, float u,
                              float cx, float degrees) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(9 * u);
        paint.setLetterSpacing(.33f);
        canvas.save();
        canvas.translate(ox + cx * u, oy + 70 * u);
        canvas.rotate(degrees);
        canvas.drawText("JOKER", 0, 3 * u, paint);
        canvas.restore();
        paint.setLetterSpacing(0);
    }

    @Override public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
