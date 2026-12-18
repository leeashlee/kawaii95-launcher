package com.kawaii95.systembar;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;

/**
 * The design's ground: the theme ground with a dot every 16 px (radial-gradient 2 px dots).
 * One 16 px tile is drawn once per theme and repeated by a shader, so a frame of the shade's
 * animation is a single rect fill (drawing each dot every frame made pulling the shade slow).
 */
final class DotsDrawing {
    private static Bitmap tile;
    private static BitmapShader shader;
    private static int tileGround, tileDots;

    private static void ensureTile() {
        if (shader != null && tileGround == Look.ground && tileDots == Look.dots) return;
        int step = Look.px(16);
        Bitmap b = Bitmap.createBitmap(step, step, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Look.ground);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Look.dots);
        c.drawCircle(step / 2f, step / 2f, 2.25f * Look.ui, p);
        if (tile != null) tile.recycle();
        tile = b;
        shader = new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        tileGround = Look.ground;
        tileDots = Look.dots;
    }

    static void draw(Canvas c, Paint p, int w, int h, int alpha) {
        ensureTile();
        p.setColor(0xFF000000);
        p.setShader(shader);
        p.setAlpha(alpha);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    private DotsDrawing() {}
}
