package dev.doubaothemes;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class PanelTheme {
    private static final String HANDWRITE = "com.bytedance.android.input.popup.HandwriteView";
    private static final String ALIGNMENT_POPUP = "com.bytedance.android.input.popup.g";
    private static final String SEGMENTED_BAR = "com.bytedance.android.input.keyboard.component.SegmentedBar";
    private static final String MORE_CANDIDATES = "com.bytedance.common_biz.more_candidate.MoreCandidateWordAdapter";
    private static final int[][] BUTTON_STATES = {{-android.R.attr.state_enabled}, {android.R.attr.state_pressed},
            {android.R.attr.state_selected}, {android.R.attr.state_checked}, {}};

    private static final Function<KeyboardTheme.Palette, ColorStateList> BOARD = p -> color(p.background);
    private static final Function<KeyboardTheme.Palette, ColorStateList> KEY = p -> color(p.key);
    private static final Function<KeyboardTheme.Palette, ColorStateList> TEXT = p -> color(p.text);
    private static final Function<KeyboardTheme.Palette, ColorStateList> ACCENT = p -> color(p.accent);
    private static final Function<KeyboardTheme.Palette, ColorStateList> DIVIDER = p -> color(alpha(p.text, 48));
    private static final Function<KeyboardTheme.Palette, ColorStateList> BUTTON = p -> new ColorStateList(
            BUTTON_STATES, new int[]{alpha(p.function, 128), p.key, p.key, p.key, p.function});
    private static final Function<KeyboardTheme.Palette, ColorStateList> BUTTON_TEXT = p -> new ColorStateList(
            BUTTON_STATES, new int[]{alpha(p.text, 128), p.text, p.accent, p.accent, p.text});
    private static final Function<KeyboardTheme.Palette, ColorStateList> PRIMARY = p -> new ColorStateList(
            BUTTON_STATES, new int[]{p.function, p.function, p.enter, p.enter, p.enter});
    private static final Function<KeyboardTheme.Palette, ColorStateList> PRIMARY_TEXT = p -> new ColorStateList(
            BUTTON_STATES, new int[]{alpha(p.text, 128), p.text, p.enterText, p.enterText, p.enterText});
    private static final Function<KeyboardTheme.Palette, ColorStateList> CARD = p -> new ColorStateList(
            BUTTON_STATES, new int[]{alpha(p.key, 128), p.function, p.function, p.function, p.key});
    private static final Function<KeyboardTheme.Palette, ColorStateList> SEGMENT_TEXT = p -> new ColorStateList(
            new int[][]{{android.R.attr.state_selected}, {}}, new int[]{p.enterText, p.text});
    private static final Function<KeyboardTheme.Palette, ColorStateList> CANDIDATE_CELL = p -> new ColorStateList(
            BUTTON_STATES, new int[]{0, p.function, p.key, p.key, 0});
    private static final Function<KeyboardTheme.Palette, ColorStateList> SECONDARY_TEXT = p -> color(alpha(p.text, 175));

    private record Style(Function<KeyboardTheme.Palette, ColorStateList> background,
                         Function<KeyboardTheme.Palette, ColorStateList> foreground) {}

    private static final Style SURFACE = new Style(BOARD, null);
    private static final Style INSET = new Style(KEY, null);
    private static final Style CARD_SURFACE = new Style(CARD, null);
    private static final Style LABEL = new Style(null, TEXT);
    private static final Style ACTION = new Style(BUTTON, BUTTON_TEXT);
    private static final Style PRIMARY_ACTION = new Style(PRIMARY, PRIMARY_TEXT);
    private static final Style LINE = new Style(DIVIDER, null);
    private static final Style ACCENT_LABEL = new Style(null, ACCENT);

    private static final Style EDITOR = new Style(KEY, TEXT);
    private static final Style OPTION = new Style(CARD, ACCENT);
    private static final Style HINT = new Style(null, SECONDARY_TEXT);
    private static final Style DIVIDER_ICON = new Style(null, DIVIDER);
    private static final Style ANIMATION = new Style(null, null);
    private static final Style DUAL_TONE = new Style(null, null);
    private record Layout(String name, Style root) {}

    private final ToolbarTheme toolbar;
    private final VoiceTheme voice;
    private final Map<Integer, Layout> roots = new HashMap<>();
    private final Map<Integer, Style> views = new HashMap<>();
    private Field handwritePaint;

    private final int candidateActionBackground;
    private final int candidateHighlightText;
    private final int candidateSecondaryText;

    PanelTheme(ToolbarTheme toolbar, Context context) {
        candidateActionBackground = HostResources.color(context, "candidate_action_background");
        candidateHighlightText = HostResources.color(context, "ime_button_bg_style_2");
        candidateSecondaryText = HostResources.color(context, "ime_color_common_text_b2_color");
        this.toolbar = toolbar;
        voice = new VoiceTheme(toolbar);
    }

    void install(Context context, ClassLoader host) {
        registerLayouts(context);
        registerViews(context);
        try {
            handwritePaint = XposedHelpers.findField(XposedHelpers.findClass(HANDWRITE, host), "b");
            if (handwritePaint.getType() != Paint.class) {
                handwritePaint = null;
            }
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: handwriting paint unavailable: " + error);
        }
        try {
            new HandwritingKeys(toolbar, context).install(host);
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: handwriting key hook unavailable: " + error);
        }
        try {
            new TranslationTheme(toolbar, context).install(host);
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: translation panel hook unavailable: " + error);
        }
        try {
            voice.install(host, context);
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: long-press voice hook unavailable: " + error);
        }

        try {
            // The popup resets both tab backgrounds and text colors on each alignment change.
            Class<?> popup = XposedHelpers.findClass(ALIGNMENT_POPUP, host);
            Field content = XposedHelpers.findField(popup, "i");
            if (!View.class.isAssignableFrom(content.getType())) {
                throw new IllegalStateException("Unexpected toolbar content type");
            }
            XposedHelpers.findAndHookMethod(popup, "a", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (!param.hasThrowable() && content.get(param.thisObject) instanceof View root) {
                        bindAlignment(root);
                    }
                }
            });
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: alignment tabs unavailable: " + error);
        }

        XposedHelpers.findAndHookMethod(LayoutInflater.class, "inflate", int.class, ViewGroup.class,
                boolean.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!roots.containsKey((Integer) param.args[0])) {
                            return;
                        }
                        LayoutInflater inflater = (LayoutInflater) param.thisObject;
                        if (!context.getPackageName().equals(inflater.getContext().getPackageName())) {
                            return;
                        }
                        ViewGroup parent = (ViewGroup) param.args[1];
                        int firstChild = parent != null && (Boolean) param.args[2] ? parent.getChildCount() : -1;
                        param.setObjectExtra("doubaothemes-first-child", firstChild);
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!roots.containsKey((Integer) param.args[0])
                                || !(param.getObjectExtra("doubaothemes-first-child") instanceof Integer firstChild)
                                || !(param.getResult() instanceof View result)) {
                            return;
                        }
                        Layout layout = roots.get((Integer) param.args[0]);
                        if (firstChild < 0) {
                            bindPanel(result, layout);
                        } else if (result instanceof ViewGroup parent) {
                            for (int i = firstChild; i < parent.getChildCount(); i++) {
                                bindPanel(parent.getChildAt(i), layout);
                            }
                        }
                    }
                });
        try {
            if (candidateHighlightText != 0 && candidateSecondaryText != 0) {
                hookCandidateRows(host);
            }
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: candidate row hook unavailable: " + error);
        }
        try {
            // This resource is the custom-drawn bubble behind the candidate action menu.
            XposedHelpers.findAndHookMethod("androidx.core.content.ContextCompat", host, "getColor",
                    Context.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            KeyboardTheme.Palette palette = toolbar.palette();
                            if (palette != null && candidateActionBackground != 0 && (Integer) param.args[1] == candidateActionBackground
                                    && context.getPackageName().equals(((Context) param.args[0]).getPackageName())) {
                                param.setResult(palette.key);
                            }
                        }
                    });
        } catch (RuntimeException | LinkageError | XposedHelpers.ClassNotFoundError error) {
            XposedBridge.log("DoubaoThemes: candidate menu hook unavailable: " + error);
        }
    }

    private void hookCandidateRows(ClassLoader host) {
        String holderClass = "androidx.recyclerview.widget.RecyclerView$ViewHolder";
        XposedHelpers.findAndHookMethod(MORE_CANDIDATES, host, "onBindViewHolder", holderClass, int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || !(XposedHelpers.getObjectField(param.args[0], "itemView")
                                instanceof ViewGroup row) || !row.getClass().getName().equals(MORE_CANDIDATES + "$f")) {
                            return;
                        }
                        Context context = row.getContext();
                        int highlight = context.getColor(candidateHighlightText);
                        int secondary = context.getColor(candidateSecondaryText);
                        for (int i = 0; i < row.getChildCount(); i++) {
                            if (!(row.getChildAt(i) instanceof ViewGroup cell)) {
                                continue;
                            }
                            toolbar.bindTint(cell, CANDIDATE_CELL, null);
                            for (int j = 0; j < cell.getChildCount(); j++) {
                                if (cell.getChildAt(j) instanceof TextView text) {
                                    int original = text.getCurrentTextColor();
                                    toolbar.bindTint(text, null, original == highlight ? ACCENT
                                            : original == secondary ? SECONDARY_TEXT : TEXT);
                                }
                            }
                        }
                    }
                });
    }

    private void bindPanel(View panel, Layout layout) {
        // Adapters configure recycled rows after inflate; bind again when the row is attached.
        panel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                ThemeModule.optional(layout.name, () -> applyPanel(view, layout));
            }

            @Override
            public void onViewDetachedFromWindow(View view) {}
        });
        if (panel.isAttachedToWindow()) {
            panel.post(() -> {
                if (panel.isAttachedToWindow()) {
                    ThemeModule.optional(layout.name, () -> applyPanel(panel, layout));
                }
            });
        }
    }

    private void applyPanel(View panel, Layout layout) {
        // The IME root also contains the entire active keyboard. Only visit the embedded editor.
        if (layout.name.equals("ime_inputview_root")) {
            View editor = HostResources.find(panel, "common_phrase_edit_view");
            if (editor != null) {
                applyTree(editor, SURFACE, false);
                bindParent(editor, "edit_view_common_phrase", INSET);
                bindParent(editor, "edit_view_common_phrase_code", CARD_SURFACE);
            }
            return;
        }
        if (layout.name.equals("ime_inputview")) {
            bind(HostResources.find(panel, "keyboard_top_border"), LINE);
            return;
        }
        boolean labels = layout.name.startsWith("layout_ai") || layout.name.startsWith("layout_speech_command_")
                || layout.name.equals("floating_keyboard_tip_view");
        applyTree(panel, layout.root, labels);
        switch (layout.name) {
            case "layout_speech_command_window_horzontal", "layout_speech_command_window_vertical" -> {
                bindParent(panel, "root_linear", INSET);
                bind(HostResources.find(panel, "tv_alert_right"), PRIMARY_ACTION);
            }
            case "layout_asr_download_model_tip" -> bind(HostResources.find(panel, "tv_alert_right"), ACTION);
            case "layout_custom_toolbar" -> {
                bindParent(panel, "tabLeft", INSET);
                bindAlignment(panel);
            }
        }
    }

    private void bindParent(View root, String name, Style style) {
        View child = HostResources.find(root, name);
        if (child != null && child.getParent() instanceof View parent) {
            bind(parent, style);
        }
    }

    private void bindAlignment(View root) {
        for (String name : new String[]{"tabLeft", "tabRight"}) {
            View tab = HostResources.find(root, name);
            if (tab != null) {
                bind(tab, tab.getBackground() == null ? LABEL : new Style(BUTTON, ACCENT));
            }
        }
    }

    private void applyTree(View view, Style fallback, boolean labels) {
        Style style = views.getOrDefault(view.getId(), fallback);
        if (style == null && labels && view instanceof TextView) {
            style = LABEL;
        }
        if (style != null) {
            bind(view, style);
        }
        String className = view.getClass().getName();
        if (handwritePaint != null && HANDWRITE.equals(className)) {
            try {
                toolbar.bindStroke(view, (Paint) handwritePaint.get(view));
            } catch (IllegalAccessException error) {
                XposedBridge.log(error);
                handwritePaint = null;
            }
        }
        if (view instanceof ViewGroup group) {
            if (SEGMENTED_BAR.equals(className) && group.getChildCount() > 0) {
                bind(group, new Style(BUTTON, null));
                bind(group.getChildAt(0), new Style(p -> color(p.enter), null));
            }
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                Style childStyle = null;
                if (style == OPTION || style == ACCENT_LABEL) {
                    if (child instanceof ImageView && child.getBackground() != null) {
                        childStyle = new Style(ACCENT, ACCENT);
                    } else if (child instanceof TextView || child instanceof ImageView) {
                        childStyle = ACCENT_LABEL;
                    }
                }
                applyTree(child, childStyle, labels);
            }
        }
    }

    private void bind(View view, Style style) {
        if (style == ANIMATION) {
            voice.bindAnimation(view);
            return;
        }
        if (style == DUAL_TONE) {
            if (view instanceof ImageView image) {
                toolbar.bindDualToneIcon(image);
            }
            return;
        }
        toolbar.bindTint(view, style.background, style.foreground);
        if (view instanceof EditText edit) {
            toolbar.bindEditor(edit);
        }
    }

    @SuppressLint("DiscouragedApi")
    private void layouts(Context context, Style style, String... names) {
        Resources resources = context.getResources();
        for (String name : names) {
            int id = resources.getIdentifier(name, "layout", context.getPackageName());
            if (id != 0) {
                roots.put(id, new Layout(name, style));
            }
        }
    }

    private void registerLayouts(Context context) {
        layouts(context, SURFACE,
                "clipboard_common_phrase_toolbar", "clipboard_history_clear_view",
                "clipboard_history_settings_view", "common_phrase_toolbar", "layout_toolbar_clipboard",
                "view_cross_device_clipboard_preview", "emoji_layout", "view_more_candidate",
                "layout_asr_editor", "layout_aipanel_menu_tab");
        layouts(context, CARD_SURFACE,
                "clipboard_word_segmentation_loading", "emoticons_empty_item", "emoticons_gif_item",
                "emoticons_image_item");
        layouts(context, ACTION,
                "emoji_tab_item", "emoji_kaomoji_item", "layout_keyboard_custom_symbol_item_add",
                "layout_keyboard_custom_symbol_item_text");
        layouts(context, new Style(null, SEGMENT_TEXT), "item_segmented_bar");
        layouts(context, LABEL, "phrase_item_custom_text_view");
        layouts(context, ACCENT_LABEL, "llm_candidate_item");
        layouts(context, null,
                "clipboard_history_empty_view", "clipboard_history_expand_item", "clipboard_history_list_view",
                "clipboard_history_selection_toolbar", "clipboard_history_word_segmentation_item",
                "common_phrase_empty_view", "common_phrase_expand_item", "common_phrase_list_view",
                "common_phrase_selection_toolbar", "layout_toolbar_clipboard_cross_device_item",
                "layout_toolbar_clipboard_origin_text_item", "layout_toolbar_clipboard_preview_item",
                "emoji_empty", "ime_emoticons_layout", "layout_hand_writing_board_view",
                "layout_hand_writing_lookup_board_view", "layout_speech_command_window_horzontal",
                "layout_speech_command_window_vertical", "layout_asr_long_press", "layout_asr_wave_view",
                "layout_aipanel_menu_page_scene", "layout_aipanel_menu_page_scene_land",
                "layout_aipanel_menu_page_write", "popup_backspace",
                "ime_onehand_left", "ime_onehand_right", "layout_keyboard_stretch", "view_candidate_action_menu");
        layouts(context, SURFACE,
                "layout_custom_toolbar", "layout_tool_bar_hints", "layout_ime_keyboard_title_bar",
                "layout_word_segmentation", "view_smart_organize_rich_text_warning", "layout_asr_download_model_tip",
                "layout_aiwrite_check", "layout_aiwrite_detail", "layout_aichat_menu");
        layouts(context, INSET, "floating_keyboard_tip_view", "layout_aichat_popup_menu",
                "layout_aichat_page_chat_item", "layout_aichat_baike_content_item");
        layouts(context, EDITOR, "view_super_association_query");
        layouts(context, CARD_SURFACE, "layout_aiwrite_detail_item", "layout_aipanel_menu_page_write_item");
        layouts(context, null,
                "ime_inputview", "ime_inputview_root", "option_item_view", "view_candidate_list", "view_candidate_tip",
                "view_candidate_pin_toast", "view_divider_arrow_ending", "view_quick_input_sms", "ime_tooltip_text",
                "ime_tooltip_text_action", "ime_tooltip_icon_text", "ime_tooltip_icon_text_action",
                "layout_aiwrite_item_check_button", "layout_aiwrite_item_check_show", "layout_aiwrite_page_buttons",
                "layout_aiwrite_page_buttons_transparent", "layout_aiwrite_page_check_buttons",
                "layout_aiwrite_page_check_detail", "layout_aiwrite_page_detail", "layout_aiwrite_page_empty",
                "layout_aiwrite_page_error", "layout_aiwrite_page_loading", "layout_aichat_assistant_page_baike",
                "layout_aichat_assistant_page_chat", "layout_aichat_page_error", "layout_aichat_page_loading",
                "layout_aichat_page_net_error");
    }

    private void registerViews(Context context) {
        register(context, views, "id", SURFACE,
                "clipboard_history_content", "common_phrase_list_container", "lookup_tool_bar_placeholder",
                "lookup_write_filler", "lookup_btn_key_layout", "ai_menu_containner", "asr_editor_button_container");
        register(context, views, "id", INSET,
                "clipboard_empty_view_container", "clipboard_clear_view_container", "clipboard_settings_view_scrollview",
                "phrase_empty_view_container", "cross_device_clipboard_card", "asr_editor_text_container",
                "asr_candidate_box", "root_linear", "backspace_container", "more_candidate_tab_container");
        register(context, views, "id", CARD_SURFACE,
                "clipboard_history_list_item_bg", "common_phrase_list_item_bg",
                "toolbar_clipboard_cross_device_container");
        register(context, views, "id", LABEL,
                "clipboard_history_item_text", "common_phrase_item_text", "clipboard_history_title",
                "ime_clipboard_clear_title", "ime_clipboard_clear_content", "textview_middle", "textview_middle_first",
                "clipboard_settings_content_title", "clipboard_settings_content_description",
                "clipboard_settings_intelligence_description", "cross_device_clipboard_source_tip",
                "emoji_page_histroy_title", "emoji_hot_laber", "asr_listening_text", "asr_text_show", "tip_stop_asr",
                "asr_long_press_text", "asr_visualizer_tip", "text", "textview1", "more_candidate_arrow_up",
                "hand_writing_iv_delete", "keyboard_custom_symbol_item_text",
                "ai_btn_rewrite_menu_item_text", "tab_aipanel_common", "tab_aipanel", "pin_action", "delete_action");
        register(context, views, "id", ACCENT_LABEL,
                "clipboard_selection_all", "phrase_selection_all", "cross_device_clipboard_primary_text",
                "llm_candidate");
        register(context, views, "id", ACTION,
                "btn_close_clipboard_common_phrase", "btn_close_clipboard_history", "btn_close_clipboard_clear_view",
                "btn_close_phrase_empty_view", "btn_delete_clipboard", "btn_select_clipboard", "btn_add_common_phrase",
                "btn_select_common_phrase", "clipboard_selection_done", "phrase_selection_done", "phrase_selection_pin",
                "phrase_selection_unpin", "btn_clipboard_clear_cancel", "clipboard_history_item_expand_btn",
                "common_phrase_item_expand_btn", "clipboard_history_word_seg_tip", "clipboard_history_word_segmentation_item_text",
                "cross_device_clipboard_close", "cross_device_clipboard_save_text", "btn_close", "btn_backspace",
                "btn_history", "btn_asr_back", "btn_asr_backspace", "btn_asr_rollback", "asr_candidate_close",
                "more_candidate_delete", "more_candidate_tab_all", "more_candidate_tab_single",
                "more_candidate_tab_handwriting_lookup", "btn_close_aipanel", "btn_one_hand_back",
                "btn_one_hand_left", "btn_one_hand_right", "btn_stretch_reset", "btn_stretch_move",
                "ai_btn_common_popular", "ai_btn_common_circle", "ai_btn_common_mail", "ai_btn_common_dianping",
                "ai_btn_common_blessing", "ai_btn_common_invitation", "ai_btn_common_introduction");
        register(context, views, "id", PRIMARY_ACTION,
                "btn_bottom_add_phrase", "btn_send", "btn_asr_send", "btn_stretch_complete");
        register(context, views, "id", LINE,
                "action_divider", "view_line", "cross_device_clipboard_action_divider",
                "toolbar_clipboard_word_segmentation_divider", "toolbar_clipboard_smart_organize_divider",
                "toolbar_clipboard_close_divider");
        register(context, views, "id", new Style(CARD, TEXT),
                "tv_clipboard_origin_text_item", "tv_clipboard_preview_item");
        register(context, views, "id", LABEL,
                "toolbar_clipboard_icon", "toolbar_clipboard_close", "toolbar_clipboard_word_segmentation",
                "toolbar_clipboard_smart_organize", "toolbar_clipboard_cross_device_text");
        register(context, views, "id", new Style(BUTTON, null), "btn_clipboard_clear_confirm",
                "more_candidate_syllable_list", "emoji_tab", "kaomoji_tab");
        register(context, views, "id", new Style(null, ACCENT), "stretch_up_bg", "stretch_down_bg",
                "stretch_left_bg", "stretch_right_bg");

        // Candidate bar, quick input, tooltips and toolbar customization.
        register(context, views, "id", LABEL,
                "candidate_pinyin_normal_text", "candidate_tip_text", "candidate_tip_close", "candidate_toast_message",
                "candidate_center_tip_text", "candidate_animation_text_tip_text", "divider_arrow_icon", "sms_code_text",
                "tooltip_text", "tv_tool_bar_tips", "labelText", "keyboard_title_bar_middle_text");
        register(context, views, "id", ACCENT_LABEL,
                "candidate_pinyin_highlight_text", "candidate_toast_undo", "sms_msg_badge");
        register(context, views, "id", DUAL_TONE, "candidate_speech_button", "candidate_super_asso_button");
        register(context, views, "id", INSET, "candidate_tip_content", "viewPager");
        register(context, views, "id", ACTION, "tooltip_action", "keyboard_title_bar_left_img", "keyboard_title_bar_right_img");
        register(context, views, "id", LINE, "divider_arrow_divider");

        // Speech controls, offline-model prompt and editor animations.
        register(context, views, "id", ANIMATION, "asr_listening_animation", "asr_recognize_animation", "btn_asr_voice");
        register(context, views, "id", ACCENT_LABEL, "btn_asr_voice_paused", "offline_reminder_wifi");
        register(context, views, "id", DIVIDER_ICON, "asr_candidate_divider");
        register(context, views, "id", INSET, "ll_alert_content");
        register(context, views, "id", LABEL, "tv_alert_title");
        register(context, views, "id", ACTION, "ll_alert_close");
        register(context, views, "id", PRIMARY_ACTION, "tv_alert_left");

        // The slide-out actions contain anonymous icon and label children. Leave deletion colors intact.
        register(context, views, "id", OPTION, "clipboard_history_seg_btn", "clipboard_history_add_btn");
        register(context, views, "id", ACCENT_LABEL, "btn_edit_common_phrase_code");
        register(context, views, "id", INSET, "word_segmentation_content", "smart_organize_warning_card");
        register(context, views, "id", LABEL, "ime_common_phrase_title", "edit_view_common_phrase",
                "edit_view_common_phrase_code", "smart_organize_warning_title");
        register(context, views, "id", HINT, "smart_organize_warning_message");
        register(context, views, "id", ACTION, "btn_common_phrase_edit_left", "smart_organize_warning_close",
                "smart_organize_warning_continue");
        register(context, views, "id", PRIMARY_ACTION, "btn_common_phrase_edit_right",
                "word_segmentation_add_to_common_phrase", "smart_organize_warning_cancel");

        // AI writing, proofreading, smart replies and encyclopedia results (including <include> roots).
        register(context, views, "id", INSET, "ai_detail_scrollview", "ai_check_scrollview", "aichat_page_baike_success");
        register(context, views, "id", CARD_SURFACE, "ai_btn_copy", "ai_btn_share", "ai_btn_replace", "check_btn_copy",
                "check_btn_share", "ai_btn_rewrite", "ai_btn_check", "ai_btn_summary", "aichat_menu_tab_chat",
                "aichat_menu_tab_baike", "ai_btn_retry_pre_next", "ai_btn_retry2", "ai_btn_retry_pre_next_loading");
        register(context, views, "id", ACTION, "ai_btn_show_origin", "ai_btn_retry", "ai_btn_do_action", "ai_btn_pre",
                "ai_btn_next", "ai_btn_retry_now", "btn_aiwrite_back", "check_item_prev", "check_item_next",
                "ai_btn_keypoints", "ai_btn_list", "btn_close_ai_chat", "ai_chat_tab_switch", "aichat_error_back_keyboard");
        register(context, views, "id", PRIMARY_ACTION, "btn_aiwrite_finish", "btn_aiwrite_check_finish");
        register(context, views, "id", ACCENT_LABEL, "ai_btn_rewrite_menu_item_icon", "aichat_menu_tab_chat_selected",
                "aichat_menu_tab_baike_selected");
        register(context, views, "id", HINT, "aiwrite_loading_text", "aiwrite_error_text", "check_item_total",
                "page_detail_aigc_text", "page_check_aigc_text", "ai_chat_load_more", "aichat_error_text", "aichat_net_error_text");
    }

    @SuppressLint("DiscouragedApi") // These IDs belong to the supported host APK, not the module's R class.
    private static void register(Context context, Map<Integer, Style> map, String type, Style style, String... names) {
        Resources resources = context.getResources();
        for (String name : names) {
            int id = resources.getIdentifier(name, type, context.getPackageName());
            if (id != 0) {
                map.put(id, style);
            }
        }
    }

    private static ColorStateList color(int color) {
        return ColorStateList.valueOf(color);
    }

    private static int alpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }
}
