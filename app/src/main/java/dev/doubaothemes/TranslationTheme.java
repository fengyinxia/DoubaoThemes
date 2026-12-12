package dev.doubaothemes;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RotateDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.WeakHashMap;
import java.util.function.Function;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

final class TranslationTheme {
    private static final String PANEL = "com.bytedance.android.input.keyboard.translation.TranslationPanel";
    private static final String LANGUAGE_ADAPTER = PANEL + "$buildLanguageList$1$2";

    private static final Function<KeyboardTheme.Palette, ColorStateList> BOARD = p -> color(p.background);
    private static final Function<KeyboardTheme.Palette, ColorStateList> CARD = p -> color(p.key);
    private static final Function<KeyboardTheme.Palette, ColorStateList> HEADER = p -> color(p.function);
    private static final Function<KeyboardTheme.Palette, ColorStateList> TEXT = p -> color(p.text);
    private static final Function<KeyboardTheme.Palette, ColorStateList> ACCENT = p -> color(p.accent);
    private static final Function<KeyboardTheme.Palette, ColorStateList> DIVIDER = p -> color(divider(p));
    private static final Function<KeyboardTheme.Palette, ColorStateList> LANGUAGE_TEXT = p -> new ColorStateList(
            new int[][]{{android.R.attr.state_selected}, {}}, new int[]{p.accent, p.text});

    private final ToolbarTheme toolbar;
    private final WeakHashMap<ProgressBar, LoadingColors> spinners = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> dividers = new WeakHashMap<>();

    private final int headerBackground;
    private final int headerDivider;

    TranslationTheme(ToolbarTheme toolbar, Context context) {
        headerBackground = HostResources.color(context, "translation_header_bg");
        headerDivider = HostResources.color(context, "translation_header_divider");
        this.toolbar = toolbar;
    }

    void install(ClassLoader host) {
        Class<?> panelClass = XposedHelpers.findClass(PANEL, host);
        // The narrow divider paints both its header-colored surface and its line on Canvas.
        XposedHelpers.findAndHookMethod(panelClass, "a", int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                KeyboardTheme.Palette palette = toolbar.palette();
                if (palette == null) {
                    return;
                }
                int id = (Integer) param.args[0];
                if (id != 0 && id == headerBackground) {
                    param.setResult(palette.function);
                } else if (id != 0 && id == headerDivider) {
                    param.setResult(divider(palette));
                }
            }
        });
        XposedHelpers.findAndHookMethod(panelClass, "f", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) {
                    bindPanel((View) param.thisObject);
                }
            }
        });
        XposedHelpers.findAndHookMethod(panelClass, "h", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) {
                    bindSource((TextView) child(param.thisObject, "g"));
                }
            }
        });
        toolbar.addPaletteListener(palette -> {
            spinners.forEach((spinner, colors) -> colors.apply(spinner, palette));
            dividers.keySet().forEach(View::invalidate);
        });

        XposedHelpers.findAndHookMethod(LANGUAGE_ADAPTER, host, "onBindViewHolder",
                "androidx.recyclerview.widget.RecyclerView$ViewHolder", int.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable() && child(param.args[0], "itemView") instanceof ViewGroup row) {
                            if (row.getChildAt(0) instanceof ViewGroup options) {
                                for (int i = 0; i < options.getChildCount(); i++) {
                                    toolbar.bindTint(options.getChildAt(i), HEADER, LANGUAGE_TEXT);
                                }
                            }
                            toolbar.bindTint(row.getChildAt(1), DIVIDER, null);
                        }
                    }
                });
    }

    private void bindPanel(View panel) {
        toolbar.bindTint(panel, BOARD, null);
        toolbar.bindTint(child(panel, "f"), CARD, null);
        toolbar.bindTint(child(panel, "q"), HEADER, null);
        bindSource((TextView) child(panel, "g"));
        for (String field : new String[]{"i", "m", "n", "o"}) {
            toolbar.bindTint(child(panel, field), null, TEXT);
        }
        toolbar.bindTint(child(panel, "p"), null, ACCENT);
        View divider = child(panel, "r");
        if (divider != null) {
            dividers.put(divider, true);
            divider.invalidate();
        }

        ProgressBar spinner = (ProgressBar) child(panel, "l");
        if (spinner != null) {
            spinners.computeIfAbsent(spinner, ignored -> new LoadingColors()).apply(spinner, toolbar.palette());
        }
    }

    private void bindSource(TextView source) {
        toolbar.bindTint(source, null, TEXT);
        toolbar.bindEditor(source);
    }

    private static View child(Object owner, String field) {
        return (View) XposedHelpers.getObjectField(owner, field);
    }

    private static int divider(KeyboardTheme.Palette palette) {
        return (palette.text & 0x00ffffff) | 0x26000000;
    }

    private static ColorStateList color(int argb) {
        return ColorStateList.valueOf(argb);
    }

    private static final class LoadingColors {
        private GradientDrawable ring;
        private int[] original;

        void apply(ProgressBar spinner, KeyboardTheme.Palette palette) {
            // Keep the host's sweep gradient and rotating drawable; a flat tint makes the spinner static.
            Drawable drawable = spinner.getIndeterminateDrawable();
            GradientDrawable current = drawable instanceof RotateDrawable rotation
                    && rotation.getDrawable() instanceof GradientDrawable gradient ? gradient : null;
            if (current != ring) {
                ring = current;
                original = current == null ? null : current.getColors();
            }
            if (original != null) {
                ring.setColors(palette == null ? original : new int[]{palette.function, palette.accent});
            }
        }
    }
}
