package dev.doubaothemes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** A sibling of the host's ConstraintLayout. The host still owns its scrolling buttons. */
final class QuickThemeBar extends FrameLayout {
    interface Controller {
        KeyboardTheme selected();
        boolean dark();
        void select(KeyboardTheme theme);
        void opened(QuickThemeBar bar);
    }

    private static final String TAG = "dev.doubaothemes.quick_bar";
    private final Controller controller;
    private final View scroll;
    private final View content;
    private final Tile button;
    private final int slot;
    private final int[] location = new int[2];
    private LinearLayout choices;
    private boolean editing;
    private int savedAccessibility;

    static QuickThemeBar find(View host) {
        return host.findViewWithTag(TAG);
    }

    static void attach(FrameLayout host, Controller controller, boolean editing) {
        QuickThemeBar existing = find(host);
        if (existing != null) {
            existing.setEditing(editing);
            existing.refresh();
            return;
        }
        View scroll = HostResources.find(host, "middle_scroll");
        if (scroll == null || !(scroll.getParent() instanceof ViewGroup content)
                || content.getParent() != host || !(scroll.getLayoutParams() instanceof MarginLayoutParams)) {
            return;
        }
        QuickThemeBar bar = new QuickThemeBar(host.getContext(), controller, scroll, content, editing);
        host.addView(bar, new LayoutParams(-1, -1));
        // The host reapplies a ConstraintSet when the hide/window button changes.
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> bar.positionButton());
        bar.reserveSlot();
    }

    private QuickThemeBar(Context context, Controller controller, View scroll, View content, boolean editing) {
        super(context);
        this.controller = controller;
        this.scroll = scroll;
        this.content = content;
        this.editing = editing;
        setTag(TAG);
        slot = Math.round(40 * getResources().getDisplayMetrics().density);
        button = new Tile(context, null);
        button.setContentDescription("切换主题");
        button.setOnClickListener(v -> open());
        addView(button, new LayoutParams(slot, -1, Gravity.START));
        button.setVisibility(editing ? GONE : VISIBLE);
    }

    void setEditing(boolean editing) {
        if (this.editing != editing) {
            this.editing = editing;
            close();
            button.setVisibility(editing ? GONE : VISIBLE);
        }
        reserveSlot();
    }

    private void reserveSlot() {
        if (scroll.getLayoutParams() instanceof MarginLayoutParams params) {
            int end = editing ? 0 : slot;
            if (params.getMarginEnd() != end) {
                params.setMarginEnd(end);
                scroll.setLayoutParams(params);
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        positionButton();
    }

    private void positionButton() {
        if (editing) {
            return;
        }
        if (scroll.getLayoutParams() instanceof MarginLayoutParams params && params.getMarginEnd() != slot) {
            post(this::reserveSlot);
        }
        float edge = scroll.getLayoutDirection() == LAYOUT_DIRECTION_RTL
                ? scroll.getLeft() - slot : scroll.getRight();
        button.setX(content.getLeft() + edge - getLeft());
    }

    private void open() {
        if (choices == null) {
            choices = new LinearLayout(getContext());
            choices.setBaselineAligned(false);
            choices.setClickable(true);
            Tile back = new Tile(getContext(), null);
            back.setContentDescription("返回工具栏");
            back.setOnClickListener(v -> close());
            choices.addView(back, new LinearLayout.LayoutParams(0, -1, .8f));
            for (KeyboardTheme theme : KeyboardTheme.values()) {
                Tile tile = new Tile(getContext(), theme);
                tile.setContentDescription(theme.title);
                tile.setOnClickListener(v -> {
                    controller.select(theme);
                    refresh();
                });
                choices.addView(tile, new LinearLayout.LayoutParams(0, -1, 1));
            }
            addView(choices, new LayoutParams(-1, -1));
        }
        savedAccessibility = content.getImportantForAccessibility();
        content.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        button.setVisibility(INVISIBLE);
        choices.setVisibility(VISIBLE);
        controller.opened(this);
        refresh();
    }

    void refresh() {
        button.invalidate();
        if (expanded()) {
            KeyboardTheme current = controller.selected();
            choices.setBackgroundColor(current.palette(controller.dark()).background);
            for (int i = 0; i < choices.getChildCount(); i++) {
                Tile tile = (Tile) choices.getChildAt(i);
                tile.setSelected(tile.theme == current);
                tile.invalidate();
            }
        }
    }

    boolean expanded() {
        return choices != null && choices.getVisibility() == VISIBLE;
    }

    void close() {
        if (expanded()) {
            choices.setVisibility(GONE);
            content.setImportantForAccessibility(savedAccessibility);
            button.setVisibility(editing ? GONE : VISIBLE);
            controller.opened(null);
        }
    }

    void closeIfOutside(MotionEvent event) {
        if (expanded() && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            getLocationOnScreen(location);
            float x = event.getRawX() - location[0];
            float y = event.getRawY() - location[1];
            if (x < 0 || x >= getWidth() || y < 0 || y >= getHeight()) {
                close();
            }
        }
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (!visible) {
            close();
        } else {
            refresh();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        close();
        super.onDetachedFromWindow();
    }

    private final class Tile extends View {
        private final KeyboardTheme theme;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float dp;

        Tile(Context context, KeyboardTheme theme) {
            super(context);
            this.theme = theme;
            dp = getResources().getDisplayMetrics().density;
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            setFocusable(true);
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w < 1 || h < 1) {
                return;
            }
            boolean dark = controller.dark();
            KeyboardTheme.Palette active = controller.selected().palette(dark);
            if (isPressed() || isFocused()) {
                paint.setColor(active.function);
                if (this == button) {
                    canvas.drawCircle(w / 2, h / 2, Math.min(15 * dp, h / 2), paint);
                } else {
                    canvas.drawRoundRect(0, 0, w, h, 7 * dp, 7 * dp, paint);
                }
            }
            if (theme == null) {
                drawIcon(canvas, active, w, h);
                return;
            }
            KeyboardTheme.Palette sample = theme.palette(dark);
            float size = Math.min(10 * dp, Math.min(h * .26f, (w - 2 * dp) / 4));
            float unit = Math.min(1.05f * dp, Math.min(w / 37, (h - size) / 31));
            canvas.save();
            canvas.translate(w / 2, (h - size) * .5f);
            canvas.scale(unit, unit);
            paint.setColor(sample.background);
            canvas.drawRoundRect(-13, -10, 13, 10, 5, 5, paint);
            for (int i = 0; i < 6; i++) {
                float x = -10 + (i % 3) * 7.25f, y = -7 + (i / 3) * 7.75f;
                paint.setColor(i == 5 ? sample.enter : i == 3 ? sample.function : sample.key);
                canvas.drawRoundRect(x, y, x + 5.6f, y + 6.25f, 1.2f, 1.2f, paint);
            }
            stroke(isSelected() ? active.accent : (active.text & 0xffffff) | 0x38000000, isSelected() ? 1.8f : 1);
            canvas.drawRoundRect(-14, -11, 14, 11, 5, 5, paint);
            if (isSelected()) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(active.enter);
                canvas.drawCircle(12, -8, 5.5f, paint);
                stroke(active.enterText, 1.5f);
                canvas.drawLine(9, -8, 11, -6, paint);
                canvas.drawLine(11, -6, 15, -10, paint);
            }
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active.text);
            paint.setTextSize(size);
            paint.setFakeBoldText(isSelected());
            canvas.drawText(theme.title, w / 2, h - paint.descent() - dp, paint);
        }

        private void drawIcon(Canvas canvas, KeyboardTheme.Palette palette, float w, float h) {
            canvas.save();
            canvas.translate(w / 2, h / 2);
            float scale = Math.min(dp, Math.min(w, h) / 34);
            canvas.scale(scale, scale);
            if (this == button) {
                stroke(palette.text, 1.65f);
                path.rewind();
                path.moveTo(0, 9);
                path.cubicTo(-12, 9, -12, -9, 0, -9);
                path.cubicTo(10, -9, 12, 3, 5, 3);
                path.cubicTo(-2, 2, 6, 9, 0, 9);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(-5, 1, 1.35f, paint);
                canvas.drawCircle(-3, -3.5f, 1.35f, paint);
                canvas.drawCircle(1.5f, -5, 1.35f, paint);
                canvas.drawCircle(5, -2, 1.35f, paint);
            } else {
                stroke(palette.text, 2);
                canvas.drawLine(3, -6, -3, 0, paint);
                canvas.drawLine(-3, 0, 3, 6, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            canvas.restore();
        }

        private void stroke(int color, float width) {
            paint.setColor(color);
            paint.setStrokeWidth(width);
            paint.setStyle(Paint.Style.STROKE);
        }
    }
}
