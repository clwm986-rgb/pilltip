package com.example.pillmasterapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import androidx.core.content.res.ResourcesCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 약 목록을 A4 PDF로 그림 */
class VisitPdf {

    private static final int WIDTH = 595, HEIGHT = 842, MARGIN = 44, BOTTOM = HEIGHT - 60;

    private final Context context;

    private VisitPdf(Context context) {
        this.context = context;
    }

    static void write(Context context, List<VisitList.Row> rows, File file) throws IOException {
        new VisitPdf(context).draw(rows, file);
    }

    private void draw(List<VisitList.Row> rows, File file) throws IOException {
        // 전체 쪽수를 적기 위해 먼저 쪽을 나눔
        List<List<VisitList.Row>> pages = new ArrayList<>();
        float y = BOTTOM;
        for (int i = 0; i < rows.size(); i++) {
            float need = draw(null, rows.get(i), 0);
            // 제목만 쪽 끝에 남지 않게 다음 줄까지 들어갈 때만 이어 적음
            if (rows.get(i).kind == VisitList.Kind.HEAD && i + 1 < rows.size()) need += draw(null, rows.get(i + 1), 0);
            if (y + need > BOTTOM) {
                pages.add(new ArrayList<>());
                y = MARGIN;
            }
            pages.get(pages.size() - 1).add(rows.get(i));
            y += draw(null, rows.get(i), 0);
        }

        PdfDocument pdf = new PdfDocument();
        try (FileOutputStream out = new FileOutputStream(file)) {
            for (int i = 0; i < pages.size(); i++) {
                PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, i + 1).create());
                y = MARGIN;
                for (VisitList.Row row : pages.get(i)) y += draw(page.getCanvas(), row, y);
                text(page.getCanvas(), "약팁  " + (i + 1) + " / " + pages.size(), 9, false, R.color.text_sub, BOTTOM + 20);
                pdf.finishPage(page);
            }
            pdf.writeTo(out);
        } finally {
            pdf.close();
        }
    }

    /** 차지하는 높이를 돌려줌. canvas가 null이면 재기만 함 */
    private float draw(Canvas canvas, VisitList.Row row, float top) {
        float y = top;
        switch (row.kind) {
            case TITLE:
                y += text(canvas, row.text, 22, true, R.color.text, y) + 4;
                y += text(canvas, row.sub, 11, false, R.color.text_sub, y) + 8;
                break;
            case HEAD:
                y += 12;
                y += text(canvas, row.text, 14, true, R.color.secondary_text, y) + 6;
                line(canvas, y);
                break;
            case PILL:
                y += 9;
                y += text(canvas, row.text, 13, true, R.color.text, y) + 3;
                // 한 장에 많이 담기게 줄을 이어 적음
                y += text(canvas, row.sub.replace("\n", "   /   "), 11, false, R.color.text_deep, y) + 9;
                line(canvas, y);
                break;
            case NOTE:
                y += 10;
                y += text(canvas, row.text, 10, false, R.color.text_sub, y);
        }
        return y - top;
    }

    private float text(Canvas canvas, String text, int size, boolean bold, int color, float y) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(ResourcesCompat.getFont(context, bold ? R.font.nanumbold : R.font.nanumregular));
        paint.setTextSize(size);
        paint.setColor(context.getResources().getColor(color));
        StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), paint, WIDTH - 2 * MARGIN)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2, 1).build();
        if (canvas != null) {
            canvas.save();
            canvas.translate(MARGIN, y);
            layout.draw(canvas);
            canvas.restore();
        }
        return layout.getHeight();
    }

    private void line(Canvas canvas, float y) {
        if (canvas == null) return;
        Paint paint = new Paint();
        paint.setColor(context.getResources().getColor(R.color.field_line));
        canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, paint);
    }
}
