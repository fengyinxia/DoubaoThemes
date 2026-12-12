package dev.doubaothemes;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;

final class HostResources {
    private HostResources() {}

    @SuppressLint("DiscouragedApi") // The module and the host have unrelated R classes.
    static int resolve(Context context, String type, String name) {
        return context.getResources().getIdentifier(name, type, context.getPackageName());
    }

    static int id(Context context, String name) {
        return resolve(context, "id", name);
    }

    static int color(Context context, String name) {
        return resolve(context, "color", name);
    }

    static View find(View root, String name) {
        int id = id(root.getContext(), name);
        return id == 0 ? null : root.findViewById(id);
    }
}
