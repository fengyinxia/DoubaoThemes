package dev.doubaothemes;

import android.content.Context;
import android.content.pm.PackageManager;

// Keep obfuscated names tied to the exact host build that was checked.
enum HostVersion {
    V158(100508018L, "com.bytedance.android.input.popup.g"),
    V159(100509018L, "com.bytedance.android.input.popup.h");

    final long code;
    final String alignmentPopup;

    HostVersion(long code, String alignmentPopup) {
        this.code = code;
        this.alignmentPopup = alignmentPopup;
    }

    static HostVersion detect(Context context) {
        try {
            long code = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
            for (HostVersion version : values()) {
                if (version.code == code) {
                    return version;
                }
            }
        } catch (PackageManager.NameNotFoundException ignored) {
            // No reliable build information, so leave the host alone.
        }
        return null;
    }
}
