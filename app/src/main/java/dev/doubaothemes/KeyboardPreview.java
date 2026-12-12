package dev.doubaothemes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

final class KeyboardPreview extends View {
    private static final String[][] ROWS = {
            {"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"},
            {"A", "S", "D", "F", "G", "H", "J", "K", "L"},
            {"⇧", "Z", "X", "C", "V", "B", "N", "M", "⌫"},
            {"123", "中英", "空格", "确定"}
    };
    private static final float[] BOTTOM_WEIGHTS = {1.4f, 1.7f, 4.8f, 2.1f};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final KeyboardTheme theme;
    private final float cornerRadius;
    private KeyboardTheme.Palette palette;

    KeyboardPreview(Context context, KeyboardTheme theme) {
        super(context);
        this.theme = theme;
        cornerRadius = 8 * getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.DEFAULT);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setDark(false);
    }

    void setDark(boolean dark) {
        palette = theme.palette(dark);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, resolveSize(Math.round(width * 0.61f), heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float gap = width * 0.012f;
        float padding = gap * 1.8f;
        float candidateHeight = height * 0.22f;
        float rowHeight = (height - candidateHeight - padding - gap * 3) / ROWS.length;
        float fontSize = Math.min(rowHeight * 0.58f, width * 0.052f);
        float unitWidth = (width - padding * 2 - gap * 9) / 10;

        fill(canvas, 0, 0, width, height, cornerRadius, palette.background);
        text(canvas, "你", width * 0.15f, candidateHeight * 0.50f, fontSize * 1.25f, palette.accent);
        text(canvas, "你好", width * 0.34f, candidateHeight * 0.50f, fontSize * 1.25f, palette.text);
        text(canvas, "你们", width * 0.55f, candidateHeight * 0.50f, fontSize * 1.25f, palette.text);

        text(canvas, "好的", width * 0.77f, candidateHeight * 0.50f, fontSize * 1.25f, palette.text);
        text(canvas, "⌄", width * 0.93f, candidateHeight * 0.46f, fontSize * 1.35f, palette.text);

        for (int row = 0; row < ROWS.length; row++) {
            boolean bottom = row == ROWS.length - 1;
            String[] labels = ROWS[row];
            float x = row == 1 ? padding + (unitWidth + gap) / 2 : padding;
            float y = candidateHeight + row * (rowHeight + gap);
            for (int column = 0; column < labels.length; column++) {
                float keyWidth = bottom ? (width - padding * 2 - gap * 3) * BOTTOM_WEIGHTS[column] / 10 : unitWidth;
                boolean isEnter = bottom && column == labels.length - 1;
                boolean isFunction = (bottom && column < 2) || (row == 2 && (column == 0 || column == 8));
                if (row == 2 && isFunction) {
                    keyWidth += (unitWidth + gap) / 2;
                }
                int fillColor = isEnter ? palette.enter : isFunction ? palette.function : palette.key;
                fill(canvas, x, y, x + keyWidth, y + rowHeight, gap * 1.25f, fillColor);
                text(canvas, labels[column], x + keyWidth / 2, y + rowHeight / 2, fontSize,
                        isEnter ? palette.enterText : palette.text);
                x += keyWidth + gap;
            }
        }
    }

    private void fill(Canvas canvas, float left, float top, float right, float bottom, float radius, int color) {
        paint.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
    }

    private void text(Canvas canvas, String label, float x, float centerY, float size, int color) {
        paint.setColor(color);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        canvas.drawText(label, x, centerY - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
