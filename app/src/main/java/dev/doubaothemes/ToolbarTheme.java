package dev.doubaothemes;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

final class ToolbarTheme {
    private static final int[][] INDICATOR_STATES = {{android.R.attr.state_selected}, {}};
    private static final Function<KeyboardTheme.Palette, ColorStateList> BOARD = tint(p -> p.background);
    private static final Function<KeyboardTheme.Palette, ColorStateList> KEY = tint(p -> p.key);
    private static final Function<KeyboardTheme.Palette, ColorStateList> FUNCTION_KEY = tint(p -> p.function);
    private static final Function<KeyboardTheme.Palette, ColorStateList> TEXT = tint(p -> p.text);
    private static final Function<KeyboardTheme.Palette, ColorStateList> SELECTED = tint(p -> p.enter);
    private static final Function<KeyboardTheme.Palette, ColorStateList> SELECTED_TEXT = tint(p -> p.enterText);
    private static final Function<KeyboardTheme.Palette, ColorStateList> DOTS =
            p -> new ColorStateList(INDICATOR_STATES, new int[]{p.accent, p.text});
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<View, HostBackground> hosts = new WeakHashMap<>();
    private final WeakHashMap<ImageView, KeyboardBackground> backdrops = new WeakHashMap<>();
    private final WeakHashMap<View, ViewTint> tints = new WeakHashMap<>();
    private final WeakHashMap<ImageView, DualToneIcon> toneIcons = new WeakHashMap<>();
    private final WeakHashMap<TextView, EditorColors> editors = new WeakHashMap<>();
    private final WeakHashMap<View, PaintTint> strokes = new WeakHashMap<>();
    private volatile KeyboardTheme.Palette palette;
    private final List<Consumer<KeyboardTheme.Palette>> paletteListeners = new CopyOnWriteArrayList<>();

    private final int toolbarHostId;
    private final int keyboardBackgroundImage;
    private final int toolboxContent;
    private final int toolboxHeader;
    private final int toolboxIndicators;
    private final int toolboxTile;
    private final int toolboxIcon;
    private final int toolboxLabel;
    private final int toolboxArrow;
    private final int toolboxStatus;

    ToolbarTheme(Context context) {
        toolbarHostId = HostResources.id(context, "native_candidate_bar");
        keyboardBackgroundImage = HostResources.id(context, "input_view_image_bg");
        toolboxContent = HostResources.id(context, "toolbox_content_container");
        toolboxHeader = HostResources.id(context, "toolbox_header_container");
        toolboxIndicators = HostResources.id(context, "toolbox_indicator_container");
        toolboxTile = HostResources.id(context, "toolbox_item_content");
        toolboxIcon = HostResources.id(context, "toolbox_item_icon");
        toolboxLabel = HostResources.id(context, "toolbox_item_label");
        toolboxArrow = HostResources.id(context, "toolbox_item_label_arrow");
        toolboxStatus = HostResources.id(context, "toolbox_status_guide");
    }

    KeyboardTheme.Palette palette() {
        return palette;
    }

    void setPalette(KeyboardTheme.Palette next) {
        if (palette != next) {
            palette = next;
            // On the input path, let the host finish updating its own toolbar first.
            main.post(() -> {
                if (next != palette) {
                    return;
                }
                KeyboardTheme.Palette current = next;
                ThemeModule.optional("refresh backdrops", () ->
                        backdrops.forEach((view, background) -> background.apply(view, current)));
                ThemeModule.optional("refresh hosts", () ->
                        hosts.forEach((view, background) -> background.apply(view, current)));
                ThemeModule.optional("refresh tints", () ->
                        tints.forEach((view, tint) -> tint.apply(view, current)));
                ThemeModule.optional("refresh tone icons", () ->
                        toneIcons.forEach((view, icon) -> icon.apply(view, current)));
                ThemeModule.optional("refresh editors", () ->
                        editors.forEach((view, colors) -> colors.apply(view, current)));
                ThemeModule.optional("refresh strokes", () ->
                        strokes.forEach((view, stroke) -> stroke.apply(view, current)));
                paletteListeners.forEach(listener -> ThemeModule.optional("panel refresh", () -> listener.accept(current)));
            });
        }
    }

    void addPaletteListener(Consumer<KeyboardTheme.Palette> refresh) {
        paletteListeners.add(refresh);
    }

    void bindHost(View root) {
        onMain(() -> {
            View image = root.findViewById(keyboardBackgroundImage);
            if (image instanceof ImageView backdrop) {
                backdrops.computeIfAbsent(backdrop, view -> new KeyboardBackground()).apply(backdrop, palette);
            }
            View host = root.findViewById(toolbarHostId);
            if (host != null) {
                hosts.computeIfAbsent(host, view -> new HostBackground()).apply(host, palette);
            }
        });
    }

    void bindButton(View view, String name) {
        boolean eligible = name.startsWith("btn_toolbar_") || name.startsWith("btn_speech_bar")
                || "btn_hide".equals(name) || "btn_switch_window".equals(name);
        onMain(() -> bindButtonTree(view, eligible, true));
    }

    void bindToolbox(ViewGroup toolbox) {
        onMain(() -> {
            bindTint(toolbox.getChildAt(0), BOARD, null);
            bindTint(toolbox.findViewById(toolboxHeader), BOARD, null);
            bindTint(toolbox.findViewById(toolboxContent), BOARD, null);
            // The back icon includes both the circular plate and the arrow in one drawable.
            View indicators = toolbox.findViewById(toolboxIndicators);
            if (indicators instanceof ViewGroup group) {
                for (int index = 0; index < group.getChildCount(); index++) {
                    bindTint(group.getChildAt(index), DOTS, null);
                }
            }
            View status = toolbox.findViewById(toolboxStatus);
            bindTint(status, FUNCTION_KEY, null);
            bindTextChildren(status);
        });
    }

    void bindToolboxItem(View item) {
        onMain(() -> {
            boolean selected = item.isSelected();
            Function<KeyboardTheme.Palette, ColorStateList> foreground = selected ? SELECTED_TEXT : TEXT;
            bindTint(item.findViewById(toolboxTile), selected ? SELECTED : KEY, null);
            bindTint(item.findViewById(toolboxIcon), null, foreground);
            bindTint(item.findViewById(toolboxLabel), null, foreground);
            bindTint(item.findViewById(toolboxArrow), null, foreground);
        });
    }

    private void bindTextChildren(View view) {
        if (view instanceof TextView) {
            bindTint(view, null, TEXT);
        } else if (view instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                bindTextChildren(group.getChildAt(index));
            }
        }
    }

    void bindTint(View view, Function<KeyboardTheme.Palette, ColorStateList> background,
                  Function<KeyboardTheme.Palette, ColorStateList> foreground) {
        if (view != null) {
            ViewTint tint = tints.computeIfAbsent(view, key -> new ViewTint());
            tint.background = background;
            tint.foreground = foreground;
            tint.apply(view, palette);
        }
    }

    void bindDualToneIcon(ImageView view) {
        if (view != null) {
            toneIcons.computeIfAbsent(view, ignored -> new DualToneIcon()).apply(view, palette);
        }
    }

    void bindEditor(TextView view) {
        if (view != null) {
            editors.computeIfAbsent(view, ignored -> new EditorColors()).apply(view, palette);
        }
    }

    void bindStroke(View view, Paint paint) {
        strokes.computeIfAbsent(view, key -> new PaintTint(paint)).apply(view, palette);
    }

    private void bindButtonTree(View view, boolean eligible, boolean background) {
        if (eligible) {
            bindTint(view, background ? FUNCTION_KEY : null, TEXT);
        } else {
            ViewTint previous = tints.remove(view);
            if (previous != null) {
                previous.apply(view, null);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                bindButtonTree(group.getChildAt(index), eligible, false);
            }
        }
    }

    private void onMain(Runnable action) {
        if (Looper.myLooper() == main.getLooper()) {
            action.run();
        } else {
            main.post(() -> ThemeModule.optional("toolbar update", action));
        }
    }

    private static Function<KeyboardTheme.Palette, ColorStateList> tint(ToIntFunction<KeyboardTheme.Palette> color) {
        return palette -> ColorStateList.valueOf(color.applyAsInt(palette));
    }

    private static final class HostBackground {
        private Drawable original;
        private ColorDrawable applied;
        private int appliedColor;

        void apply(View view, KeyboardTheme.Palette palette) {
            Drawable current = view.getBackground();
            boolean hasOverride = current == applied && applied != null && applied.getColor() == appliedColor;
            if (palette == null) {
                if (hasOverride) {
                    view.setBackground(original);
                }
                original = null;
                applied = null;
                return;
            }
            if (current != null && !(current instanceof ColorDrawable)) {
                return;
            }
            if (!hasOverride) {
                // View.setBackgroundColor can reuse our drawable when the host changes its background.
                original = current == applied && current != null
                        ? new ColorDrawable(applied.getColor()) : current;
            }
            if (!hasOverride || appliedColor != palette.background) {
                appliedColor = palette.background;
                applied = new ColorDrawable(appliedColor);
                view.setBackground(applied);
            }
        }
    }

    private static final class KeyboardBackground {
        private Drawable original;
        private Drawable applied;
        private KeyboardTheme.Palette appliedPalette;

        void apply(ImageView view, KeyboardTheme.Palette palette) {
            Drawable current = view.getDrawable();
            if (palette == null) {
                if (applied != null && current == applied) {
                    view.setImageDrawable(original);
                }
                original = null;
                applied = null;
                appliedPalette = null;
            } else if (current == applied || current == null || current instanceof ColorDrawable) {
                if (current != applied) {
                    original = current;
                }
                if (current != applied || appliedPalette != palette) {
                    appliedPalette = palette;
                    applied = new ColorDrawable(palette.background);
                    view.setImageDrawable(applied);
                }
            }
        }
    }

    private static final class ViewTint {
        private final TintState backgroundState = new TintState();
        private final TintState foregroundState = new TintState();
        private Function<KeyboardTheme.Palette, ColorStateList> background;
        private Function<KeyboardTheme.Palette, ColorStateList> foreground;

        void apply(View view, KeyboardTheme.Palette palette) {
            backgroundState.apply(palette == null || background == null ? null : background.apply(palette),
                    view::getBackgroundTintList, view::setBackgroundTintList);
            ColorStateList color = palette == null || foreground == null ? null : foreground.apply(palette);
            if (view instanceof ImageView image) {
                foregroundState.apply(color, image::getImageTintList, image::setImageTintList);
            } else if (view instanceof TextView text) {
                foregroundState.apply(color, text::getTextColors, text::setTextColor);
            }
        }
    }

    // Light candidate icons bake a white disc and a grey glyph into one PNG.
    // A single SRC_IN tint erases the glyph, so map the two original tones to theme colours.
    private static final class DualToneIcon {
        private ColorStateList originalTint;
        private ColorFilter originalFilter;
        private ColorStateList appliedTint;
        private ColorFilter appliedFilter;
        private boolean captured;

        void apply(ImageView view, KeyboardTheme.Palette palette) {
            if (palette == null) {
                if (appliedTint != null && Objects.equals(view.getImageTintList(), appliedTint)) {
                    view.setImageTintList(originalTint);
                }
                if (appliedFilter != null && view.getColorFilter() == appliedFilter) {
                    view.setColorFilter(originalFilter);
                }
                appliedTint = null;
                appliedFilter = null;
                captured = false;
                originalTint = null;
                originalFilter = null;
                return;
            }
            if (!captured) {
                originalTint = view.getImageTintList();
                originalFilter = view.getColorFilter();
                captured = true;
            }
            if (palette.isDark()) {
                if (appliedFilter != null && view.getColorFilter() == appliedFilter) {
                    view.setColorFilter(originalFilter);
                }
                appliedFilter = null;
                ColorStateList tint = ColorStateList.valueOf(palette.accent);
                view.setImageTintList(tint);
                appliedTint = tint;
            } else {
                if (appliedTint != null && Objects.equals(view.getImageTintList(), appliedTint)) {
                    view.setImageTintList(originalTint);
                }
                appliedTint = null;
                ColorMatrixColorFilter filter = new ColorMatrixColorFilter(
                        twoToneMatrix(palette.function, palette.accent));
                view.setColorFilter(filter);
                appliedFilter = filter;
            }
        }

        private static float[] twoToneMatrix(int disc, int glyph) {
            float[] matrix = new float[]{
                    0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0,
                    0, 0, 0, 1, 0
            };
            int[] discRgb = {(disc >> 16) & 0xff, (disc >> 8) & 0xff, disc & 0xff};
            int[] glyphRgb = {(glyph >> 16) & 0xff, (glyph >> 8) & 0xff, glyph & 0xff};
            for (int channel = 0; channel < 3; channel++) {
                // Input tones are white (255) for the disc and ~#7f7f7f (127) for the glyph.
                float slope = (discRgb[channel] - glyphRgb[channel]) / 128f;
                matrix[channel * 5] = slope;
                matrix[channel * 5 + 4] = discRgb[channel] - slope * 255f;
            }
            return matrix;
        }
    }

    private static final class PaintTint {
        private final Paint paint;
        private final TintState color = new TintState();

        PaintTint(Paint paint) {
            this.paint = paint;
        }

        void apply(View view, KeyboardTheme.Palette palette) {
            color.apply(palette == null ? null : ColorStateList.valueOf(palette.accent),
                    () -> ColorStateList.valueOf(paint.getColor()), next -> {
                        paint.setColor(next.getDefaultColor());
                        view.invalidate();
                    });
        }
    }

    private static final class EditorColors {
        private final TintState hint = new TintState();
        private final TintState highlight = new TintState();
        private Drawable originalCursor;
        private Drawable appliedCursor;
        private KeyboardTheme.Palette appliedPalette;

        void apply(TextView view, KeyboardTheme.Palette palette) {
            hint.apply(palette == null ? null : ColorStateList.valueOf(palette.text).withAlpha(162),
                    view::getHintTextColors, view::setHintTextColor);
            highlight.apply(palette == null ? null : ColorStateList.valueOf(palette.accent).withAlpha(66),
                    () -> ColorStateList.valueOf(view.getHighlightColor()), value -> view.setHighlightColor(value.getDefaultColor()));
            Drawable cursor = view.getTextCursorDrawable();
            if (palette == null) {
                if (appliedCursor != null && cursor == appliedCursor) {
                    view.setTextCursorDrawable(originalCursor);
                }
                appliedCursor = originalCursor = null;
                appliedPalette = null;
                return;
            }
            if (cursor != appliedCursor) {
                originalCursor = cursor;
            } else if (appliedPalette == palette) {
                return;
            }
            Drawable.ConstantState state = originalCursor == null ? null : originalCursor.getConstantState();
            if (state != null) {
                appliedCursor = state.newDrawable(view.getResources()).mutate();
                appliedCursor.setTint(palette.accent);
                appliedPalette = palette;
                view.setTextCursorDrawable(appliedCursor);
            }
        }
    }

    private static final class TintState {
        private ColorStateList original;
        private ColorStateList applied;

        void apply(ColorStateList next, Supplier<ColorStateList> read, Consumer<ColorStateList> write) {
            if (next == null && applied == null) {
                return;
            }
            ColorStateList current = read.get();
            if (applied == null || !Objects.equals(current, applied)) {
                original = current;
            }
            ColorStateList color = next == null ? original : next;
            if (!Objects.equals(color, current)) {
                write.accept(color);
            }
            applied = next;
        }
    }
}
