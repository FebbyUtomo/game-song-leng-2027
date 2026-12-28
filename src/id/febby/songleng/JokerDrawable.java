package id.febby.songleng;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Printed-joker face art (BangBoss, 28 Dec 2026 14:24 WIB): a real
 * joker picture — jester hat with bells, face, collar and star —
 * drawn as native vector shapes, no external assets. Two variants:
 * JOKER WARNA (coloured) and JOKER HITAM (black/grey). The wild ace
 * A♠★ never uses this art; it keeps its ace face.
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
        float u = Math.min(w, h) / 64f;
        float ox = b.left + (w - 64 * u) / 2, oy = b.top + (h - 64 * u) / 2;
        int hat = black ? 0xff2b2f36 : 0xffc32044;
        int hat2 = black ? 0xff565d66 : 0xff0e7a6d;
        int bell = black ? 0xff9aa1a9 : 0xfff2c14e;
        int skin = black ? 0xffe8e4da : 0xffffe3c2;
        int nose = black ? 0xff3a3f46 : 0xffe2543e;
        int collar = black ? 0xff454b53 : 0xff7b2d8b;
        int ink = 0xff22262b;

        // Jester hat: two side points and a centre point.
        paint.setStyle(Paint.Style.FILL);
        path(canvas, hat, ox, oy, u, 14, 26, 4, 8, 16, 6, 20, 16, 24, 22);
        path(canvas, hat2, ox, oy, u, 50, 26, 60, 8, 48, 6, 44, 16, 40, 22);
        path(canvas, hat, ox, oy, u, 24, 22, 32, 4, 40, 22, 32, 27);
        circle(canvas, bell, ox, oy, u, 15, 7, 4);
        circle(canvas, bell, ox, oy, u, 49, 7, 4);
        circle(canvas, bell, ox, oy, u, 32, 5, 4);
        // Face.
        paint.setColor(skin);
        canvas.drawOval(ox + 18 * u, oy + 21 * u, ox + 46 * u, oy + 51 * u, paint);
        circle(canvas, ink, ox, oy, u, 26, 33, 2.2f);
        circle(canvas, ink, ox, oy, u, 38, 33, 2.2f);
        circle(canvas, nose, ox, oy, u, 32, 39, 3.4f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(ink);
        paint.setStrokeWidth(2.4f * u);
        paint.setStrokeCap(Paint.Cap.ROUND);
        Path smile = new Path();
        smile.moveTo(ox + 24 * u, oy + 44 * u);
        smile.quadTo(ox + 32 * u, oy + 51 * u, ox + 40 * u, oy + 44 * u);
        canvas.drawPath(smile, paint);
        // Collar with the wild star.
        paint.setStyle(Paint.Style.FILL);
        path(canvas, collar, ox, oy, u,
                14, 62, 22, 52, 28, 60, 32, 52, 36, 60, 42, 52, 50, 62);
        paint.setColor(black ? 0xff22262b : 0xffb57313);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(10 * u);
        canvas.drawText("★", ox + 32 * u, oy + 62 * u, paint);
    }

    private void path(Canvas canvas, int color, float ox, float oy, float u,
                      float... points) {
        paint.setColor(color);
        Path path = new Path();
        path.moveTo(ox + points[0] * u, oy + points[1] * u);
        for (int i = 2; i + 1 < points.length; i += 2)
            path.lineTo(ox + points[i] * u, oy + points[i + 1] * u);
        path.close();
        canvas.drawPath(path, paint);
    }

    private void circle(Canvas canvas, int color, float ox, float oy, float u,
                        float cx, float cy, float r) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawCircle(ox + cx * u, oy + cy * u, r * u, paint);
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
