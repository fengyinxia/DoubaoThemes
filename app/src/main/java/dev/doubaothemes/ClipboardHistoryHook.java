package dev.doubaothemes;

import android.content.ClipData;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class ClipboardHistoryHook {
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor worker = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> new Thread(task, "DoubaoThemes-history"));
    // Accessed only on the serial worker. A deterministic lookup failure must not scan on every paste.
    private ClipboardTargets targets;
    private boolean incompatible;

    private ClipboardHistoryHook(Context context) {
        this.context = context;
    }

    static void install(Context context) {
        try {
            ClipboardHistoryHook history = new ClipboardHistoryHook(context);
            XposedBridge.hookMethod(ClipboardTargets.receiver(context.getClassLoader()), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable()) {
                        return;
                    }
                    ModuleSettings settings = ModuleSettings.get(context);
                    ModuleSettings.State state = settings.state();
                    if (!state.autoWrite()) {
                        return;
                    }
                    String text = appliedText(param.getResult(), (ClipData) param.args[0]);
                    if (text != null) {
                        history.enqueue(settings, state.generation(), text);
                    }
                }
            });
        } catch (Exception | LinkageError error) {
            log("Cross-device clipboard history hook skipped: " + error);
        }
    }

    private void enqueue(ModuleSettings settings, long generation, String text) {
        // Install the receive hook immediately. Resolve DexKit targets only on the first accepted event.
        worker.execute(() -> {
            if (incompatible || !settings.state().acceptsClipboard(generation)) {
                return;
            }
            try {
                if (targets == null) {
                    targets = ClipboardTargets.resolve(context, context.getClassLoader());
                }
                ClipboardTargets ready = targets;
                main.post(() -> {
                    if (settings.state().acceptsClipboard(generation)) {
                        try {
                            ready.addHistory(text);
                        } catch (Exception | LinkageError error) {
                            log("History insert failed: " + error.getClass().getSimpleName());
                        }
                    }
                });
            } catch (Exception | LinkageError error) {
                incompatible = error instanceof ReflectiveOperationException || error instanceof LinkageError
                        || error instanceof IllegalStateException;
                log("Clipboard lookup failed: " + error.getClass().getSimpleName());
            }
        });
    }

    static String appliedText(Object result, ClipData clip) {
        if (!(result instanceof Enum<?> status) || !"APPLIED".equals(status.name())
                || clip == null || clip.getItemCount() == 0) {
            return null;
        }
        CharSequence item = clip.getItemAt(0).getText();
        if (item == null) {
            return null;
        }
        String text = item.toString();
        return text.trim().isEmpty() ? null : text;
    }

    private static void log(String message) {
        XposedBridge.log("DoubaoThemes [clipboard]: " + message);
    }
}
