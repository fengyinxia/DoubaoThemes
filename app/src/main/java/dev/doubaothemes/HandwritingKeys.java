package dev.doubaothemes;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.SparseArray;
import android.util.SparseBooleanArray;
import android.view.View;

import java.util.WeakHashMap;
import java.util.function.Function;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

final class HandwritingKeys {
    private static final String COMPONENT = "com.bytedance.android.input.keyboard.component.base.";
    private static final int[][] FOREGROUND_STATES = {{-android.R.attr.state_enabled}, {}};

    // The host chooses one of these resources every time it builds a key background.
    private enum Face {
        PRIMARY, PRIMARY_PRESSED, NORMAL, NORMAL_PRESSED, DISABLED, TRANSPARENT;

        int color(KeyboardTheme.Palette palette) {
            return switch (this) {
                case PRIMARY -> palette.enter;
                case PRIMARY_PRESSED -> blend(palette.enter, palette.background, 15);
                case NORMAL -> palette.key;
                case NORMAL_PRESSED -> palette.function;
                case DISABLED -> blend(palette.key, palette.background, 20);
                case TRANSPARENT -> Color.TRANSPARENT;
            };
        }

        ColorStateList foreground(KeyboardTheme.Palette palette) {
            int disabled = blend(palette.text, palette.key, 60);
            int enabled = switch (this) {
                case PRIMARY, PRIMARY_PRESSED -> palette.enterText;
                case DISABLED -> disabled;
                default -> palette.text;
            };
            return new ColorStateList(FOREGROUND_STATES, new int[]{disabled, enabled});
        }
    }

    private record KeyFace(Face face, ColorStateList original) {
        void apply(GradientDrawable drawable, KeyboardTheme.Palette palette) {
            drawable.setColor(palette == null ? original : ColorStateList.valueOf(face.color(palette)));
        }
    }

    private final ToolbarTheme toolbar;
    private final WeakHashMap<GradientDrawable, KeyFace> faces = new WeakHashMap<>();
    private final WeakHashMap<View, Face> foregrounds = new WeakHashMap<>();

    private final SparseArray<Face> colors = new SparseArray<>();
    private final SparseBooleanArray keys = new SparseBooleanArray();

    private final int keyImage;
    private final int keyText;

    HandwritingKeys(ToolbarTheme toolbar, Context context) {
        keyImage = HostResources.id(context, "keyboard_image");
        keyText = HostResources.id(context, "keyboard_text");
        this.toolbar = toolbar;
        for (String name : new String[]{"hand_writing_key_action", "hand_writing_key_number", "hand_writing_key_space",
                "hand_writing_key_switch", "hand_writing_key_symbol", "lookup_key_action", "lookup_key_back",
                "lookup_key_delete", "lookup_key_redo", "lookup_key_space"}) {
            int id = HostResources.id(context, name);
            if (id != 0) {
                keys.put(id, true);
            }
        }
        colors.put(HostResources.color(context, "ime_key_blue_clickable_bg_color"), Face.PRIMARY);
        colors.put(HostResources.color(context, "ime_key_blue_clickable_press_bg_color"), Face.PRIMARY_PRESSED);
        colors.put(HostResources.color(context, "ime_key_gray_clickable_bg_color"), Face.NORMAL);
        colors.put(HostResources.color(context, "ime_key_normal_bg_color"), Face.NORMAL);
        colors.put(HostResources.color(context, "ime_key_gray_clickable_press_bg_color"), Face.NORMAL_PRESSED);
        colors.put(HostResources.color(context, "ime_key_normal_press_bg_color"), Face.NORMAL_PRESSED);
        colors.put(HostResources.color(context, "ime_key_gray_un_clickable_bg_color"), Face.DISABLED);
        colors.put(HostResources.color(context, "ime_key_gray_un_clickable_press_bg_color"), Face.DISABLED);
        colors.remove(0);
    }

    void install(ClassLoader host) {
        XposedHelpers.findAndHookMethod(COMPONENT + "BaseKeyComponent", host, "a",
                int.class, float.class, int.class, int.class, Integer.class, Integer.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        View key = (View) param.thisObject;
                        if (param.hasThrowable() || !keys.get(key.getId())) {
                            return;
                        }
                        Face face = colors.get((Integer) param.args[3], Face.TRANSPARENT);
                        foregrounds.put(key, face);
                        if (face != Face.TRANSPARENT && param.getResult() instanceof LayerDrawable layers
                                && layers.getNumberOfLayers() == 2
                                && layers.getDrawable(1) instanceof GradientDrawable drawable) {
                            KeyFace colors = new KeyFace(face, drawable.getColor());
                            faces.put(drawable, colors);
                            colors.apply(drawable, toolbar.palette());
                        }
                        bindForeground(key, face);
                    }
                });
        toolbar.addPaletteListener(palette -> faces.forEach((drawable, colors) -> colors.apply(drawable, palette)));

        XC_MethodHook textChanged = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View key = (View) param.thisObject;
                Face face = foregrounds.get(key);
                if (face != null) {
                    bindForeground(key, face);
                }
            }
        };
        XposedHelpers.findAndHookMethod(COMPONENT + "BaseTextKeyComponent", host, "setTextColor", int.class, textChanged);
        XposedHelpers.findAndHookMethod(COMPONENT + "BaseImageKeyComponent", host, "setTextColor", int.class, textChanged);
    }

    private void bindForeground(View key, Face face) {
        Function<KeyboardTheme.Palette, ColorStateList> foreground = face::foreground;
        toolbar.bindTint(key.findViewById(keyText), null, foreground);
        toolbar.bindTint(key.findViewById(keyImage), null, foreground);
    }

    private static int blend(int from, int to, int percent) {
        int keep = 100 - percent;
        return Color.rgb((Color.red(from) * keep + Color.red(to) * percent) / 100,
                (Color.green(from) * keep + Color.green(to) * percent) / 100,
                (Color.blue(from) * keep + Color.blue(to) * percent) / 100);
    }
}
