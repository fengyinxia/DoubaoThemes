package dev.doubaothemes;

import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class ThemeModule implements IXposedHookLoadPackage {
    private static final Set<String> reported = ConcurrentHashMap.newKeySet();
    private static final String TARGET = "com.bytedance.android.doubaoime";
    private static final String INPUT = "com.bytedance.android.input.";
    private static final String SETTINGS = INPUT + "fragment.settings.";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam packageParam) {
        boolean inSettings = (TARGET + ":Setting").equals(packageParam.processName);
        if (!TARGET.equals(packageParam.packageName)
                || (!inSettings && !TARGET.equals(packageParam.processName))) {
            return;
        }

        AtomicBoolean installed = new AtomicBoolean();
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Context context = (Context) param.args[0];
                if (!TARGET.equals(context.getPackageName()) || !installed.compareAndSet(false, true)) {
                    return;
                }
                try {
                    HostVersion version = HostVersion.detect(context);
                    if (version == null) {
                        XposedBridge.log("DoubaoThemes: unsupported Doubao IME version");
                        return;
                    }
                    if (inSettings) {
                        optional("clipboard settings", () -> hookClipboardSettings(packageParam.classLoader));
                        optional("appearance settings", () -> hookSettings(packageParam.classLoader));
                    } else {
                        param.setObjectExtra("doubaothemes-clipboard", Boolean.TRUE);
                        new EngineHooks(context, version).install(packageParam.classLoader);
                    }
                } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
                    XposedBridge.log(error);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !Boolean.TRUE.equals(param.getObjectExtra("doubaothemes-clipboard"))) {
                    return;
                }
                ClipboardHistoryHook.install((Context) param.args[0]);
            }
        });
    }

    static void optional(String feature, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            if (reported.add(feature)) {
                XposedBridge.log("DoubaoThemes: " + feature + " unavailable: " + error.getClass().getSimpleName());
            }
        }
    }

    private static void hookClipboardSettings(ClassLoader loader) {
        XposedHelpers.findAndHookMethod(SETTINGS + "ClipboardFragment", loader, "onCreateView",
                LayoutInflater.class, ViewGroup.class, Bundle.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.getResult() instanceof View root) {
                            ClipboardSettings.insert(root);
                        }
                    }
                });
    }

    private static void hookSettings(ClassLoader loader) {
        String selector = SETTINGS + "KeyboardLayoutSelectView";
        XposedHelpers.findAndHookMethod(selector, loader, "onClick", View.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                ThemeSettings.updateAppearance(view, selectedAppearance(view));
            }
        });
        XposedHelpers.findAndHookMethod(selector, loader, "setSelectItem", int.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                ThemeSettings.updateAppearance((View) param.thisObject, (Integer) param.args[0]);
            }
        });
        XposedHelpers.findAndHookMethod(SETTINGS + "KbdLayoutFragment", loader, "onCreateView",
                LayoutInflater.class, ViewGroup.class, Bundle.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.getResult() instanceof View) {
                            ThemeSettings.insert((View) param.getResult(), ThemeModule::selectedAppearance);
                        }
                    }
                });
    }

    private static int selectedAppearance(View view) {
        return (Integer) XposedHelpers.callMethod(view, "getSelectedIndex");
    }

    private static final class EngineHooks {
        private final Context appContext;
        private final HostVersion version;
        private final ThemeAssets assets;
        private final ToolbarTheme toolbar;
        private final QuickThemeSwitch quickSwitch;
        private volatile boolean engineAssetsReady;

        EngineHooks(Context appContext, HostVersion version) {
            this.appContext = appContext;
            this.version = version;
            assets = new ThemeAssets(version);
            toolbar = new ToolbarTheme(appContext);
            quickSwitch = new QuickThemeSwitch(appContext, toolbar);
        }

        void install(ClassLoader loader) {
            optional("keyboard colors", () -> hookEngine(loader));
            optional("keyboard background", () -> hookBackground(loader));
            optional("toolbar", () -> hookToolbar(loader));
            optional("quick themes", () -> quickSwitch.install(loader));
            optional("toolbox", () -> hookToolbox(loader));
            optional("panels", () -> new PanelTheme(toolbar, appContext).install(appContext, loader, version));
        }

        private void hookEngine(ClassLoader loader) {
            optional("keyboard initialization", () -> XposedHelpers.findAndHookMethod(
                    INPUT + "keyboard.InputView", loader, "G", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    engineAssetsReady = assets.install(appContext);
                }
            }));
            optional("input view initialization", () -> XposedHelpers.findAndHookMethod(INPUT + "keyboard.InputView", loader, "c",
                    Runnable.class, Runnable.class, BooleanSupplier.class, boolean.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            engineAssetsReady = assets.install(((View) param.thisObject).getContext());
                        }
                    }));
            XposedHelpers.findAndHookMethod(INPUT + "basic.AppGlobalsImpl", loader, "C", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!engineAssetsReady || !(param.getResult() instanceof String)) {
                        toolbar.setPalette(null);
                        return;
                    }
                    String hostMode = (String) param.getResult();
                    quickSwitch.onMode(hostMode);
                    if (!hostMode.isEmpty() && !"dark".equals(hostMode)) {
                        toolbar.setPalette(null);
                        return;
                    }
                    KeyboardTheme theme = ModuleSettings.get(appContext).state().theme();
                    boolean dark = "dark".equals(hostMode);
                    boolean prepared = assets.prepare(theme, dark);
                    if (prepared) {
                        param.setResult(theme.suffix(dark));
                    }
                    toolbar.setPalette(prepared && theme != KeyboardTheme.ORIGINAL ? theme.palette(dark) : null);
                }
            });
        }

        private void hookBackground(ClassLoader loader) {
            XposedHelpers.findAndHookMethod(TARGET + ".ImeService", loader, "A", int.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    int color = (Integer) param.args[0];
                    if (!engineAssetsReady || (color != 0xffe0e2e6 && color != 0xff222222)) {
                        return;
                    }
                    KeyboardTheme theme = ModuleSettings.get(appContext).state().theme();
                    quickSwitch.onNavigation(param.thisObject, color);
                    if (theme != KeyboardTheme.ORIGINAL && assets.prepare(theme, color == 0xff222222)) {
                        param.args[0] = theme.palette(color == 0xff222222).background;
                    }
                }
            });
        }

        private void hookToolbar(ClassLoader loader) {
            String root = INPUT + "keyboard.areacontrol.InputViewRoot";
            XC_MethodHook hostChanged = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    toolbar.bindHost((View) param.thisObject);
                }
            };
            XposedHelpers.findAndHookMethod(root, loader, "setNativeCandidateBarVisible", boolean.class,
                    String.class, hostChanged);
            XposedHelpers.findAndHookMethod(root, loader, "setFloatingInputMode", boolean.class, hostChanged);
            XposedHelpers.findAndHookMethod(root, loader, "setInputViewImageBg", hostChanged);
            XposedHelpers.findAndHookMethod(INPUT + "keyboard.InputView", loader, "H", hostChanged);
            XposedHelpers.findAndHookMethod("com.bytedance.common_biz.tool_bar.view.views.CandidateIdleView",
                    loader, "z", View.class, String.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.args[0] instanceof View && param.args[1] instanceof String) {
                                toolbar.bindButton((View) param.args[0], (String) param.args[1]);
                            }
                        }
                    });
        }

        private void hookToolbox(ClassLoader loader) {
            String toolbox = "com.bytedance.common_biz.tool_box.";
            XposedHelpers.findAndHookMethod(toolbox + "ToolboxKeyboardView", loader, "n", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    toolbar.bindToolbox((ViewGroup) param.thisObject);
                }
            });
            XposedHelpers.findAndHookMethod(toolbox + "ToolboxItemView", loader, "b", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    toolbar.bindToolboxItem((View) param.thisObject);
                }
            });
        }
    }
}
