package dev.doubaothemes;

import android.content.ClipData;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import org.json.JSONArray;
import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.wrap.DexMethod;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

final class ClipboardTargets {
    private static final String CACHE_NAME = "doubaothemes_clipboard_targets_v1";
    private static final String RECEIVER =
            "com.bytedance.android.input.clipboard.target_device.impl.ImeClipboardTargetReceiveHandleImpl";
    private static final String CLIP_TYPE = "com.bytedance.android.input.clipboard.common.entity.ClipboardClipType";
    private static final String STRING = "java.lang.String";

    private final Method history;
    private final Method ownerPath;
    private final Method ticket;
    private final Field ownerState;
    private final Field owner;
    private final Constructor<?> task;
    private final Method dispatch;

    static Method receiver(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> receiver = Class.forName(RECEIVER, false, loader);
        Class<?> clipType = Class.forName(CLIP_TYPE, false, loader);
        Class<?> result = Class.forName(RECEIVER + "$ClipboardApplyResult", false, loader);
        return oneMatching(Arrays.asList(receiver.getDeclaredMethods()), method -> {
            Class<?>[] params = method.getParameterTypes();
            return Modifier.isStatic(method.getModifiers()) && method.getReturnType() == result
                    && params.length == 3 && params[0] == ClipData.class && params[1] == clipType;
        }, "receive");
    }

    static ClipboardTargets resolve(Context context, ClassLoader loader) throws Exception {
        String apk = context.getApplicationInfo().sourceDir;
        PackageInfo pkg = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        String cacheKey = BuildConfig.VERSION_CODE + ":" + pkg.getLongVersionCode() + ":" + pkg.lastUpdateTime
                + ":" + apk + ":" + new File(apk).length();
        SharedPreferences cache = context.createDeviceProtectedStorageContext()
                .getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE);
        if (cacheKey.equals(cache.getString("apk", ""))) {
            try {
                JSONArray stored = new JSONArray(cache.getString("targets", "[]"));
                if (stored.length() != 5) {
                    throw new IllegalStateException("Incomplete clipboard cache");
                }
                String[] descriptors = new String[stored.length()];
                for (int index = 0; index < descriptors.length; index++) {
                    descriptors[index] = stored.getString(index);
                }
                return new ClipboardTargets(descriptors, loader);
            } catch (Exception | LinkageError ignored) {
                cache.edit().remove("apk").remove("targets").apply();
            }
        }

        System.loadLibrary("dexkit");
        String[] descriptors;
        try (DexKitBridge bridge = DexKitBridge.create(apk)) {
            descriptors = scan(bridge);
        }
        ClipboardTargets targets = new ClipboardTargets(descriptors, loader);
        cache.edit().putString("apk", cacheKey).putString("targets", new JSONArray(Arrays.asList(descriptors)).toString()).apply();
        return targets;
    }

    private ClipboardTargets(String[] descriptors, ClassLoader loader) throws Exception {
        history = new DexMethod(descriptors[0]).getMethodInstance(loader);
        ownerPath = new DexMethod(descriptors[1]).getMethodInstance(loader);
        ticket = new DexMethod(descriptors[2]).getMethodInstance(loader);
        task = new DexMethod(descriptors[3]).getConstructorInstance(loader);
        dispatch = new DexMethod(descriptors[4]).getMethodInstance(loader);
        if (!dispatch.getParameterTypes()[1].isAssignableFrom(task.getDeclaringClass())) {
            throw new IllegalStateException("Clipboard history task does not fit its dispatcher");
        }
        ownerState = instanceField(history.getReturnType(), ticket.getDeclaringClass());
        owner = instanceField(ticket.getReturnType(), String.class);
    }

    void addHistory(String text) throws ReflectiveOperationException {
        Object writer = history.invoke(null);
        Object ownerTicket = ticket.invoke(ownerState.get(writer), ownerPath.invoke(null));
        Object insertTask = task.newInstance(writer, ownerTicket, text);
        // The existing task respects the history switch, checks the owner and refreshes the panel.
        dispatch.invoke(null, owner.get(ownerTicket), insertTask, 2);
    }

    private static String[] scan(DexKitBridge bridge) {
        MethodData handler = oneMatching(bridge.findMethod(FindMethod.create().matcher(MethodMatcher.create()
                .paramCount(4).returnType("void")
                .usingEqStrings("[ImeMagicTransfer][LocalDevice][Receive] clipboard is filtered, ignore",
                        "isSupportClipboardHistory, state: "))), data -> true, "local text handler");
        if (!handler.getParamTypeNames().get(0).equals(ClipData.class.getName())) {
            throw new IllegalStateException("Clipboard handler signature changed");
        }
        List<MethodData> calls = handler.getInvokes();
        MethodData task = oneMatching(calls, method -> method.isConstructor() && method.getParamCount() == 3
                && method.getParamTypeNames().get(2).equals(STRING)
                && !method.getParamTypeNames().get(0).equals(STRING)
                && !method.getParamTypeNames().get(1).equals(STRING), "history insert task");
        String historyClass = task.getParamTypeNames().get(0);
        String ticketClass = task.getParamTypeNames().get(1);
        MethodData history = oneMatching(calls, method -> staticGetter(method, historyClass), "history instance");
        MethodData ownerPath = oneMatching(calls, method -> staticGetter(method, STRING), "default owner path");
        MethodData ticket = oneMatching(calls, method -> !Modifier.isStatic(method.getModifiers())
                && method.getParamTypeNames().equals(List.of(STRING)) && method.getReturnTypeName().equals(ticketClass),
                "owner ticket");
        MethodData dispatch = oneMatching(calls, method -> {
            List<String> args = method.getParamTypeNames();
            return Modifier.isStatic(method.getModifiers()) && method.getReturnTypeName().equals("void")
                    && args.size() == 3 && args.get(0).equals(STRING) && args.get(2).equals("int");
        }, "history task dispatcher");
        return new String[]{history.getDescriptor(), ownerPath.getDescriptor(), ticket.getDescriptor(),
                task.getDescriptor(), dispatch.getDescriptor()};
    }

    private static boolean staticGetter(MethodData method, String type) {
        return Modifier.isStatic(method.getModifiers()) && method.getParamCount() == 0
                && method.getReturnTypeName().equals(type);
    }

    private static Field instanceField(Class<?> type, Class<?> fieldType) {
        Field field = oneMatching(Arrays.asList(type.getDeclaredFields()),
                candidate -> candidate.getType() == fieldType && !Modifier.isStatic(candidate.getModifiers()),
                type.getName() + " field of " + fieldType.getName());
        field.setAccessible(true);
        return field;
    }

    private static <T> T oneMatching(List<T> choices, Predicate<T> predicate, String purpose) {
        List<T> matches = choices.stream().filter(predicate).distinct().collect(Collectors.toList());
        if (matches.size() != 1) {
            throw new IllegalStateException("Clipboard " + purpose + " matched " + matches.size() + " candidates");
        }
        return matches.get(0);
    }
}
