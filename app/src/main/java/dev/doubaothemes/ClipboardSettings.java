package dev.doubaothemes;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class ClipboardSettings {
    private static final String TAG = "dev.doubaothemes.auto_write";
    private static final String TITLE = "自动写入剪贴板";

    private ClipboardSettings() {}

    static void insert(View root) {
        if (root.findViewWithTag(TAG) != null) {
            return;
        }
        Context context = root.getContext();
        int historyId = HostResources.id(context, "clipboard_history");
        View history = historyId == 0 ? null : root.findViewById(historyId);
        if (history == null || !(history.getParent() instanceof LinearLayout parent)) {
            return;
        }
        // Inflate an unbound copy so the row gets the host's switch, typography and night colors.
        int layout = HostResources.resolve(context, "layout", "fragment_clipboard_settings");
        if (layout == 0) {
            return;
        }
        View copy = LayoutInflater.from(context).inflate(layout, parent, false);
        View row = copy.findViewById(historyId);
        if (row == null || !(row.getParent() instanceof ViewGroup owner)
                || !(HostResources.find(row, "item_title") instanceof TextView title)
                || !(HostResources.find(row, "description") instanceof TextView description)
                || !(HostResources.find(row, "item_switch_button") instanceof CompoundButton toggle)) {
            return;
        }
        owner.removeView(row);
        row.setId(View.NO_ID);
        row.setTag(TAG);
        row.setSaveFromParentEnabled(false);
        title.setText(TITLE);
        description.setText("将跨设备收到的文本保存到剪贴板历史记录");
        toggle.setContentDescription(TITLE);
        ModuleSettings settings = ModuleSettings.get(context);
        toggle.setChecked(settings.state().autoWrite());
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (checked == settings.state().autoWrite()) {
                return;
            }
            settings.setAutoWrite(checked, saved -> {
                if (!saved) {
                    button.setChecked(settings.state().autoWrite());
                    Toast.makeText(context, "剪贴板设置保存失败", Toast.LENGTH_SHORT).show();
                }
            });
        });
        View container = HostResources.find(row, "container");
        (container == null ? row : container).setOnClickListener(view -> toggle.toggle());
        parent.addView(row, parent.indexOfChild(history) + 1, new LinearLayout.LayoutParams(
                (LinearLayout.LayoutParams) history.getLayoutParams()));
    }
}
