package dev.doubaothemes;

import android.content.Context;
import android.content.res.Resources;
import android.util.SparseArray;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Shader;
import android.view.View;

import java.lang.reflect.Field;
import java.util.WeakHashMap;
import java.util.function.ToIntFunction;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

final class VoiceTheme {
    private static final String HOST_PACKAGE = "com.bytedance.android.doubaoime";
    private static final String VISUALIZER = "com.bytedance.android.input.speech.wave.AudioVisualizerOpt";

    private final ToolbarTheme toolbar;
    private final WeakHashMap<View, WaveColors> waves = new WeakHashMap<>();
    private final WeakHashMap<View, AnimationTint> animations = new WeakHashMap<>();

    VoiceTheme(ToolbarTheme toolbar) {
        this.toolbar = toolbar;
        toolbar.addPaletteListener(palette -> animations.forEach((view, tint) -> tint.apply(view, palette)));
    }

    void bindAnimation(View view) {
        animations.computeIfAbsent(view, ignored -> new AnimationTint()).apply(view, toolbar.palette());
    }

    // Tint the composited Lottie frames, including bitmap layers, without replacing the drawable.
    private static final class AnimationTint {
        private boolean applied;

        void apply(View view, KeyboardTheme.Palette palette) {
            if (palette == null) {
                if (applied && view.getLayerType() == View.LAYER_TYPE_HARDWARE) {
                    view.setLayerType(View.LAYER_TYPE_NONE, null);
                }
                applied = false;
            } else if (view.getLayerType() == View.LAYER_TYPE_NONE
                    || (applied && view.getLayerType() == View.LAYER_TYPE_HARDWARE)) {
                Paint paint = new Paint();
                paint.setColorFilter(new PorterDuffColorFilter(palette.accent, PorterDuff.Mode.SRC_IN));
                view.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
                applied = true;
            }
        }
    }

    void install(ClassLoader host, Context context) {
        SparseArray<ToIntFunction<KeyboardTheme.Palette>> colorRules = new SparseArray<>();
        colorRules.put(HostResources.color(context, "asr_long_press_button_bk_normal"), p -> (p.text & 0x00ffffff) | 0x0f000000);
        colorRules.put(HostResources.color(context, "asr_long_press_button_bk_press"), p -> p.key);
        colorRules.put(HostResources.color(context, "asr_long_press_button_press_bk_press"), p -> p.function);
        colorRules.put(HostResources.color(context, "asr_long_press_navigation_normal"), p -> p.background);
        colorRules.put(HostResources.color(context, "navigation_bar_asr_activated"), p -> p.background);
        colorRules.put(HostResources.color(context, "asr_long_press_navigation_press"), p -> p.function);
        colorRules.put(HostResources.color(context, "asr_long_text_notched_ellipse_normal"), p -> p.text);
        colorRules.put(HostResources.color(context, "asr_long_text_notched_ellipse_press_right"), p -> p.text);
        // Leave the red cancellation label as supplied by the host.
        colorRules.remove(0);
        int left = HostResources.id(context, "asr_visualizer_left");
        int right = HostResources.id(context, "asr_visualizer_right");
        int single = HostResources.id(context, "asr_visualizer_only");
        // The long-press shapes and navigation follow these dedicated colors on every draw.
        XposedHelpers.findAndHookMethod(Resources.class, "getColor", int.class, Resources.Theme.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        KeyboardTheme.Palette palette = toolbar.palette();
                        if (palette == null || param.hasThrowable()) {
                            return;
                        }
                        int id = (Integer) param.args[0];
                        ToIntFunction<KeyboardTheme.Palette> color = colorRules.get(id);
                        Resources resources = (Resources) param.thisObject;
                        if (color != null && HOST_PACKAGE.equals(resources.getResourcePackageName(id))) {
                            param.setResult(color.applyAsInt(palette));
                        }
                    }
                });

        Class<?> visualizer = XposedHelpers.findClass(VISUALIZER, host);
        Field paintField = XposedHelpers.findField(visualizer, "r");
        Field grayField = XposedHelpers.findField(visualizer, "p");
        if (paintField.getType() != Paint.class || grayField.getType() != boolean.class) {
            return;
        }
        XposedHelpers.findAndHookMethod(visualizer, "b", int.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View wave = (View) param.thisObject;
                int id = wave.getId();
                if (param.hasThrowable() || id == 0 || (id != left && id != right && id != single)) {
                    return;
                }
                Paint paint = (Paint) paintField.get(wave);
                int width = (Integer) param.args[0];
                if (paint == null || width <= 0) {
                    return;
                }
                WaveColors colors = new WaveColors(paint, paint.getShader(), width, grayField.getBoolean(wave));
                waves.put(wave, colors);
                colors.apply(wave, toolbar.palette());
            }
        });
        toolbar.addPaletteListener(palette -> waves.forEach((wave, colors) -> colors.apply(wave, palette)));
    }

    private record WaveColors(Paint paint, Shader original, int width, boolean idle) {
        void apply(View wave, KeyboardTheme.Palette palette) {
            if (palette == null) {
                paint.setShader(original);
            } else {
                int first = idle ? (palette.text & 0x00ffffff) | 0x99000000 : palette.accent;
                int last = idle ? first : palette.enter;
                paint.setShader(new LinearGradient(0f, 0f, width, 0f, first, last, Shader.TileMode.CLAMP));
            }
            wave.invalidate();
        }
    }
}
