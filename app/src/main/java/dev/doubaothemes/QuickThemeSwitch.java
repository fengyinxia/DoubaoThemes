package dev.doubaothemes;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

final class QuickThemeSwitch implements QuickThemeBar.Controller {
    private static final String IDLE = "com.bytedance.common_biz.tool_bar.view.views.CandidateIdleView";
    private final Context context;
    private final ToolbarTheme toolbar;
    private volatile String hostMode;
    private WeakReference<QuickThemeBar> attached = new WeakReference<>(null);
    private QuickThemeBar open;
    private WeakReference<Object> service = new WeakReference<>(null);
    private int navigationColor;
    private Method getKeyboard;
    private Method updateColors;
    private Method updateNavigation;
    private Field globals;
    private Method colorScheme;

    QuickThemeSwitch(Context context, ToolbarTheme toolbar) {
        this.context = context;
        this.toolbar = toolbar;
    }

    void install(ClassLoader loader) {
        Class<?> idle = XposedHelpers.findClass(IDLE, loader);
        Field mode;
        try {
            // These are the same two calls made by ImeService.u on an appearance change.
            Class<?> jni = loader.loadClass("com.bytedance.android.doubaoime.KeyboardJni");
            getKeyboard = jni.getMethod("getKeyboardJni");
            updateColors = jni.getMethod("updateColorSchemeConf", String.class);
            globals = loader.loadClass("com.bytedance.android.input.basic.IAppGlobals").getField("a");
            colorScheme = globals.getType().getMethod("C");
            updateNavigation = loader.loadClass("com.bytedance.android.doubaoime.ImeService").getMethod("A", int.class);
            mode = idle.getField("k");
            if (mode.getType() != int.class || colorScheme.getReturnType() != String.class) {
                throw new IllegalStateException("Unexpected toolbar or color scheme");
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        toolbar.addPaletteListener(p -> refreshBar());
        XposedHelpers.findAndHookMethod("com.bytedance.android.input.keyboard.areacontrol.InputViewRoot",
                loader, "dispatchTouchEvent", MotionEvent.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        // Only observe DOWN. Leave the event and its return value to the IME.
                        if (open != null) {
                            open.closeIfOutside((MotionEvent) param.args[0]);
                        }
                    }
                });
        XposedHelpers.findAndHookMethod(idle, "setMode", int.class, boolean.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                FrameLayout host = (FrameLayout) param.thisObject;
                QuickThemeBar bar = QuickThemeBar.find(host);
                if (bar != null) {
                    bar.setEditing(mode.getInt(host) == 1);
                }
            }
        });
        XposedHelpers.findAndHookMethod(idle, "onAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                FrameLayout host = (FrameLayout) param.thisObject;
                // Wait until dispatchAttachedToWindow has finished walking the host's children.
                host.post(() -> ThemeModule.optional("attach theme bar", () -> {
                    if (!host.isAttachedToWindow()) {
                        return;
                    }
                    try {
                        QuickThemeBar.attach(host, QuickThemeSwitch.this, mode.getInt(host) == 1);
                        attached = new WeakReference<>(QuickThemeBar.find(host));
                    } catch (IllegalAccessException error) {
                        throw new IllegalStateException(error);
                    }
                }));
            }
        });
    }

    void onMode(String mode) {
        String previous = hostMode;
        hostMode = mode;
        // Original light and dark both correspond to a null toolbar palette.
        if (!mode.equals(previous)) {
            QuickThemeBar bar = attached.get();
            if (bar != null) {
                bar.post(this::refreshBar);
            }
        }
    }

    void onNavigation(Object owner, int color) {
        service = new WeakReference<>(owner);
        navigationColor = color;
    }

    @Override
    public boolean dark() {
        return "dark".equals(hostMode);
    }

    @Override
    public KeyboardTheme selected() {
        return ModuleSettings.get(context).state().theme();
    }

    @Override
    public void opened(QuickThemeBar bar) {
        open = bar;
    }

    private void refreshBar() {
        QuickThemeBar bar = open != null ? open : attached.get();
        if (bar != null) {
            bar.refresh();
        }
    }

    @Override
    public void select(KeyboardTheme theme) {
        if (theme == selected()) {
            return;
        }
        String mode = hostMode;
        if (mode != null && !mode.isEmpty() && !"dark".equals(mode)) {
            Toast.makeText(context, "请先退出透明键盘", Toast.LENGTH_SHORT).show();
            return;
        }
        ModuleSettings.get(context).select(theme, saved -> {
            if (!saved) {
                applyCurrent();
                refreshBar();
                Toast.makeText(context, "主题保存失败", Toast.LENGTH_SHORT).show();
            }
        });
        if (!applyCurrent()) {
            Toast.makeText(context, "请重新弹出键盘应用主题", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean applyCurrent() {
        try {
            Object engine = getKeyboard.invoke(null);
            if (engine == null) {
                return false;
            }
            // Going through C() reuses the asset guard, palette update and stock-theme fallback.
            String suffix = (String) colorScheme.invoke(globals.get(null));
            KeyboardTheme current = selected();
            if (suffix == null || (current != KeyboardTheme.ORIGINAL && !current.suffix(dark()).equals(suffix))) {
                return false;
            }
            updateColors.invoke(engine, suffix);
            Object owner = service.get();
            if (owner != null) {
                updateNavigation.invoke(owner, navigationColor);
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return false;
        }
    }
}
