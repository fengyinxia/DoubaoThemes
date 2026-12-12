package dev.doubaothemes;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

final class ThemeSettings extends LinearLayout {
    private static final String GALLERY_TAG = "dev.doubaothemes.theme_gallery";
    private static final int FOLLOW_SYSTEM = 0;
    private static final int DARK = 1;
    private final TextView title;
    private int columnCount;
    private final List<ThemeCard> cards = new ArrayList<>();
    private KeyboardTheme selected;
    private int appearanceIndex;

    private ThemeSettings(View appearance, int appearanceIndex) {
        super(appearance.getContext());
        this.appearanceIndex = appearanceIndex;
        selected = ModuleSettings.get(getContext()).state().theme();
        setOrientation(VERTICAL);
        setTag(GALLERY_TAG);
        setPadding(0, dp(18), 0, 0);

        title = new TextView(getContext());
        title.setText("主题");
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setAccessibilityHeading(true);
        title.setPadding(0, 0, 0, dp(12));
        addView(title, new LayoutParams(-1, -2));

        for (KeyboardTheme theme : KeyboardTheme.values()) {
            cards.add(new ThemeCard(theme));
        }
        arrange(getResources().getConfiguration());
        render();
    }

    private void arrange(Configuration configuration) {
        int columns = configuration.screenWidthDp >= 640 ? 3 : 2;
        if (columnCount == columns) {
            return;
        }
        columnCount = columns;
        // Keep the heading and reuse the cards when rotating or entering split screen.
        while (getChildCount() > 1) {
            ((LinearLayout) getChildAt(1)).removeAllViews();
            removeViewAt(1);
        }
        for (int index = 0; index < cards.size(); index += columns) {
            LinearLayout row = new LinearLayout(getContext());
            row.setBaselineAligned(false);
            LayoutParams rowParams = new LayoutParams(-1, -2);
            rowParams.topMargin = index == 0 ? 0 : dp(12);
            addView(row, rowParams);
            for (int column = 0; column < columns; column++) {
                LayoutParams cell = new LayoutParams(0, -1, 1);
                cell.setMarginStart(column == 0 ? 0 : dp(12));
                int position = index + column;
                // Space reserves column width without increasing the measured row height.
                row.addView(position < cards.size() ? cards.get(position) : new Space(getContext()), cell);
            }
        }
    }

    static void insert(View root, ToIntFunction<View> readAppearance) {
        if (root.findViewWithTag(GALLERY_TAG) != null) {
            return;
        }
        View appearance = HostResources.find(root, "kbd_layout_appearance_item");
        View group = appearance == null ? null : HostResources.find(appearance, "keyboard_layout_root");
        if (!(group instanceof LinearLayout)) {
            return;
        }
        ThemeSettings gallery = new ThemeSettings(appearance, readAppearance.applyAsInt(appearance));
        ((LinearLayout) group).addView(gallery, new LayoutParams(-1, -2));
    }

    static void updateAppearance(View appearance, int index) {
        ThemeSettings gallery = appearance.findViewWithTag(GALLERY_TAG);
        if (gallery != null && gallery.appearanceIndex != index) {
            gallery.appearanceIndex = index;
            gallery.render();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            selected = ModuleSettings.get(getContext()).state().theme();
            render();
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        arrange(configuration);
        render();
    }

    private void render() {
        boolean dark = appearanceIndex == DARK || (appearanceIndex == FOLLOW_SYSTEM
                && (Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES);
        boolean darkUi = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        title.setTextColor(darkUi ? 0xffeeeff2 : 0xff252831);
        for (ThemeCard card : cards) {
            card.render(dark, darkUi, card.theme == selected);
        }
    }

    private void select(KeyboardTheme theme) {
        if (theme == selected) {
            return;
        }
        ModuleSettings settings = ModuleSettings.get(getContext());
        selected = theme;
        render();
        settings.select(theme, saved -> {
            if (!isAttachedToWindow() || selected != theme) {
                return;
            }
            selected = settings.state().theme();
            render();
            Toast.makeText(getContext(), saved ? "重新弹出键盘后生效" : "主题保存失败", Toast.LENGTH_SHORT).show();
        });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class ThemeCard extends LinearLayout {
        private final KeyboardTheme theme;
        private final KeyboardPreview preview;
        private final TextView label;
        private final TextView check;
        private final GradientDrawable badge = new GradientDrawable();
        private final GradientDrawable surface = new GradientDrawable();

        ThemeCard(KeyboardTheme theme) {
            super(ThemeSettings.this.getContext());
            this.theme = theme;
            Context context = getContext();
            setOrientation(VERTICAL);
            setFocusable(true);
            surface.setCornerRadius(dp(13));
            setBackground(surface);
            setClipToOutline(true);
            setPadding(dp(5), dp(5), dp(5), dp(4));
            TypedValue highlight = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, highlight, true)
                    && highlight.resourceId != 0) {
                setForeground(context.getDrawable(highlight.resourceId));
            }

            preview = new KeyboardPreview(context, theme);
            addView(preview, new LayoutParams(-1, -2));
            LinearLayout footer = new LinearLayout(context);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setPadding(dp(6), dp(4), dp(5), 0);
            footer.setMinimumHeight(dp(34));
            footer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addView(footer, new LayoutParams(-1, -2));
            label = new TextView(context);
            label.setTextSize(14);
            label.setText(theme.title);
            label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            footer.addView(label, new LayoutParams(0, -2, 1));

            check = new TextView(context);
            check.setText("✓");
            check.setGravity(Gravity.CENTER);
            check.setIncludeFontPadding(false);
            check.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            check.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setShape(GradientDrawable.OVAL);
            check.setBackground(badge);
            footer.addView(check, new LayoutParams(dp(17), dp(17)));
            setOnClickListener(view -> ThemeSettings.this.select(theme));
        }

        void render(boolean dark, boolean darkUi, boolean selected) {
            preview.setDark(dark);
            int accent = darkUi ? 0xffa8c7ff : 0xff315fc3;
            surface.setColor(selected ? (darkUi ? 0xff23334d : 0xffeff5ff) : 0x00000000);
            surface.setStroke(dp(selected ? 2 : 1), selected ? accent : (darkUi ? 0xff494b50 : 0xffdfe2e8));
            badge.setColor(accent);
            check.setTextColor(darkUi ? 0xff142946 : 0xffffffff);
            check.setVisibility(selected ? VISIBLE : INVISIBLE);
            label.setTextColor(selected ? accent : (darkUi ? 0xffeeeff2 : 0xff252831));
            label.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            setSelected(selected);
            setContentDescription(theme.title + (selected ? "，当前主题" : "，选择主题"));
        }
    }
}
