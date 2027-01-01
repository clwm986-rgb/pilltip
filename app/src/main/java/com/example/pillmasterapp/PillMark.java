package com.example.pillmasterapp;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** fitCenter로 보여 주는 사진 위에 읽은 알약을 네모로 표시 */
class PillMark extends Drawable {

    private final float[] place;
    private final float dp;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    PillMark(float[] place, float dp) {
        this.place = place;
        this.dp = dp;
        paint.setStyle(Paint.Style.STROKE);
    }

    /** 사진 크기를 1로 본 왼쪽, 위, 오른쪽, 아래와 사진의 가로/세로 비율 */
    static float[] place(RectF box, int width, int height) {
        return new float[]{box.left / width, box.top / height, box.right / width, box.bottom / height,
                (float) width / height};
    }

    @Override
    public void draw(Canvas canvas) {
        Rect view = getBounds();
        float w = Math.min(view.width(), view.height() * place[4]), h = w / place[4];
        float x = view.exactCenterX() - w / 2, y = view.exactCenterY() - h / 2;
        RectF box = new RectF(x + w * place[0], y + h * place[1], x + w * place[2], y + h * place[3]);
        box.inset(-3 * dp, -3 * dp);
        // 사진 색이 어떻든 보이게 흰 줄 위에 파란 줄
        for (int i = 0; i < 2; i++) {
            paint.setStrokeWidth((i == 0 ? 5 : 2.5f) * dp);
            paint.setColor(i == 0 ? 0xFFFFFFFF : 0xFF1763D6);
            canvas.drawRoundRect(box, 6 * dp, 6 * dp, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
