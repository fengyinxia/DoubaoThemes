package dev.doubaothemes;

import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PaletteXml {
    private static final Pattern COLOR = Pattern.compile("(<color\\s+name=\"([^\"]+)\">)[^<]*(</color>)");
    private static final Set<String> REQUIRED = Set.of("default_bk", "keybutton_bk",
            "keybutton_func_bk", "keybutton_text", "first_cand_text_color");
    private static final Set<String> INHERITED = Set.of("theme_color", "action_button_text",
            "morecands_button_bk", "number_symbollist_bk", "number_symbollist_pushedbk");

    private PaletteXml() {}

    static boolean hasRequiredColors(Set<String> names) {
        return names.containsAll(REQUIRED) && names.containsAll(INHERITED);
    }

    // The engine merges live changes into its current colors. The stock dark overlay
    // omits the action key's background and label, among other base colors.
    static String restoreDark(String base, String dark) throws IOException {
        int end = dark.lastIndexOf("</resources>");
        if (end < 0) {
            throw new IOException("Invalid dark palette");
        }
        Set<String> defined = new HashSet<>();
        Matcher overlay = COLOR.matcher(dark);
        while (overlay.find()) {
            defined.add(overlay.group(2));
        }
        StringBuilder result = new StringBuilder(dark.length() + 1024);
        result.append(dark, 0, end);
        Matcher defaults = COLOR.matcher(base);
        while (defaults.find()) {
            if (defined.add(defaults.group(2))) {
                result.append("    ").append(defaults.group()).append('\n');
            }
        }
        return result.append(dark, end, dark.length()).toString();
    }

    static String apply(String template, KeyboardTheme.Palette palette, boolean dark) throws IOException {
        int shadow = withAlpha(dark ? 0xff000000 : palette.text, dark ? 102 : 64);
        Map<String, Integer> colors = Map.ofEntries(
                Map.entry("default_bk", palette.background),
                Map.entry("title_text", palette.text),
                Map.entry("keyboard_current_english", palette.accent),
                Map.entry("cnen_button_light", withAlpha(palette.text, 112)),
                Map.entry("keybutton_ficon_disabledtext", withAlpha(palette.text, 128)),
                Map.entry("keybutton_func_border", withAlpha(palette.text, dark ? 26 : 0)),
                Map.entry("keybutton_space3", withAlpha(palette.text, 102)),
                Map.entry("keybutton_white_shadow", shadow),
                Map.entry("keybutton_gray_shadow", shadow),
                Map.entry("fusiyin_bubble_container_bk", palette.key),
                Map.entry("fusiyin_bubble_container_shadow", withAlpha(shadow, dark ? 38 : 25)),
                Map.entry("fusiyin_bubble_layout_shadow", shadow),
                Map.entry("fusiyin_bubble_button_text", palette.text),
                Map.entry("fusiyin_bubble_button_pushedtext", palette.enterText),
                Map.entry("keybutton_bk", palette.key),
                Map.entry("keybutton_back", palette.key),
                Map.entry("keybutton_func_bk", palette.function),
                Map.entry("keybutton_pushed_bk", palette.function),
                Map.entry("keybutton_func_pushed_bk", palette.key),
                Map.entry("keybutton_text", palette.text),
                Map.entry("keybutton_text_2", withAlpha(palette.text, 180)),
                Map.entry("keybutton_text_3", withAlpha(palette.text, 191)),
                Map.entry("canditem_text", palette.text),
                Map.entry("canditem_pinyin_text", withAlpha(palette.text, 178)),
                Map.entry("canditem_split", withAlpha(palette.text, 38)),
                Map.entry("canditem_pushedbk", palette.function),
                Map.entry("canditem_selectedbk", palette.key),
                Map.entry("first_cand_text_color", palette.accent),
                Map.entry("first_cand_pinyin_text_color", withAlpha(palette.accent, 217)),
                Map.entry("toolbar_idle_button_bk", palette.function),
                Map.entry("toolbar_idle_button_pushedbk", palette.key),
                Map.entry("toolbar_idle_button_disabled_bk", withAlpha(palette.function, 128)),
                Map.entry("toolbar_idle_button_text", palette.text),
                Map.entry("toolbar_idle_button_text_disabled", withAlpha(palette.text, 128)),
                Map.entry("toolbar_custom_confirm_button_bk", palette.enter),
                Map.entry("toolbar_cand_list_border", withAlpha(palette.text, 38)),
                Map.entry("toolbar_tip_leading_icon", palette.text),
                Map.entry("toolbar_tip_option", palette.accent),
                Map.entry("toolbar_tip_split", withAlpha(palette.text, 38)),
                Map.entry("toolbar_tip_close_button_bk", withAlpha(palette.text, dark ? 18 : 10)),
                Map.entry("toolbar_tip_close_button_pushedbk", withAlpha(palette.text, dark ? 43 : 36)),
                Map.entry("toolbar_tip_upgrade_button_text_start", palette.accent),
                Map.entry("toolbar_tip_upgrade_button_text_end", palette.enter),
                Map.entry("toolbar_tip_upgrade_button_bk_start", withAlpha(palette.accent, 26)),
                Map.entry("toolbar_tip_upgrade_button_bk_end", withAlpha(palette.enter, 26)),
                Map.entry("setting_button_bk", palette.key),
                Map.entry("setting_button_pushedbk", palette.function),
                Map.entry("setting_button_disabledbk", withAlpha(palette.key, 128)),
                Map.entry("setting_button_icon_disabled", withAlpha(palette.text, 92)),
                Map.entry("setting_button_icon_selected", palette.enterText),
                Map.entry("setting_button_disabledtext", withAlpha(palette.text, 92)),
                Map.entry("setting_button_selectedtext", palette.enterText),
                Map.entry("setting_tab_point_bk", palette.accent),
                Map.entry("setting_tab_point_disabled_bk", withAlpha(palette.text, 51)),
                Map.entry("theme_color", palette.enter),
                Map.entry("highlight_color", palette.accent),
                Map.entry("highlight_disabledtext", withAlpha(palette.accent, 108)),
                Map.entry("highlight_pushedtext", withAlpha(palette.accent, 190)),
                Map.entry("action_button_disabletext", withAlpha(palette.text, 128)),
                Map.entry("action_button_text_disable", withAlpha(palette.text, 92)),
                Map.entry("scrollbar_thumb_bk", withAlpha(palette.text, 60)),
                Map.entry("chat_assistant_tip_text_color", palette.accent),
                Map.entry("chat_assistant_tip_bk_color", withAlpha(palette.accent, 38)),
                Map.entry("inassitant_button_bk", palette.function),
                Map.entry("inassitant_button_pushedbk", palette.key),
                Map.entry("action_button_text", palette.enterText),
                Map.entry("action_button_pushedbk", palette.function),
                Map.entry("action_button_pushedtext", palette.text),
                // Expanded candidates and phonetic filters.
                Map.entry("morecands_button_bk", withAlpha(palette.text, 3)),
                Map.entry("morecands_button_pushedbk", palette.function),
                Map.entry("morecands_list_bk", palette.background),
                Map.entry("morecands_list_pushedbk", palette.function),
                Map.entry("morecands_list_border", withAlpha(palette.text, 38)),
                Map.entry("morecands_filter_container_bk", palette.function),
                Map.entry("morecands_thumbnormal", withAlpha(palette.text, 110)),
                Map.entry("filter_button_selectedbk", palette.enter),
                Map.entry("filter_button_selecttext", palette.enterText),
                Map.entry("morecands_backspace_bk", palette.function),
                Map.entry("morecands_backspace_pushedbk", palette.key),
                Map.entry("english_morecands_button_pushedbk", palette.function),
                Map.entry("canditem_text_llm", palette.accent),
                Map.entry("canditem_text_llm_engine", palette.accent),
                Map.entry("comp_pushedbk", withAlpha(palette.text, 31)),
                Map.entry("comp_half_text", palette.text),
                // Symbols and quick-input rows.
                Map.entry("symbol_container_bk", palette.background),
                Map.entry("symbol_option_text", withAlpha(palette.text, 191)),
                Map.entry("symbol_option_selectedtext", palette.accent),
                Map.entry("symbol_option_pushedbk", palette.function),
                Map.entry("vertical_symbol_list_button_border", withAlpha(palette.text, 38)),
                Map.entry("number_symbollist_bk", withAlpha(palette.text, 15)),
                Map.entry("number_symbollist_pushedbk", palette.function),
                Map.entry("history_symbollist_pushedbk", palette.function),
                Map.entry("history_symbollist_ficon_text", palette.text),
                Map.entry("symbol_float_button_bk", palette.function),
                Map.entry("symbol_float_button_pushedbk", palette.key),
                Map.entry("quickinput_button_pushedbk", palette.function),
                Map.entry("quickinput_split_bk", withAlpha(palette.text, 38)),
                Map.entry("secondpage_close_btn_bk", withAlpha(palette.text, 20)),
                Map.entry("secondpage_close_btn_selectedbk", palette.function),
                // Inline translation.
                Map.entry("trans_container_bk", palette.key),
                Map.entry("trans_container_disabledbk", withAlpha(palette.key, 92)),
                Map.entry("trans_container_border", withAlpha(palette.text, 46)),
                Map.entry("trans_lang_button_bk", palette.function),
                Map.entry("trans_lang_button_pushedbk", withAlpha(palette.text, 46)),
                Map.entry("trans_action_button_bk", palette.function),
                Map.entry("trans_action_button_pushedbk", withAlpha(palette.text, 46)),
                Map.entry("trans_tip_text_show", withAlpha(palette.text, 175)),
                Map.entry("trans_tip_text_active", withAlpha(palette.text, 175)),
                Map.entry("trans_cursor", palette.accent),
                // Voice, key previews and the swipe-to-clear prompt.
                Map.entry("speech_animation_bk", palette.enter),
                Map.entry("speech_button_text", palette.enterText),
                Map.entry("speech_tip_correct_text", palette.text),
                Map.entry("speech_tip_text", withAlpha(palette.text, 175)),
                Map.entry("touch_tip_button_bk", palette.key),
                Map.entry("touch_tip_text", palette.accent),
                Map.entry("keybutton_float_bk", withAlpha(palette.text, 26)),
                Map.entry("keybutton_float_pushedbk", withAlpha(palette.text, 54)),
                Map.entry("backspace_button_selectedbk", palette.function),
                Map.entry("swipe_clear_text", palette.text),
                Map.entry("swipe_clear_arrow_text", withAlpha(palette.text, 153)),
                Map.entry("swipe_clear_bk1", withAlpha(palette.function, 0)),
                Map.entry("swipe_clear_bk2", palette.function),
                Map.entry("swipe_clear_bk3", palette.function),
                Map.entry("swipe_clear_label_unready_back_color", palette.key),
                Map.entry("swipe_clear_label_unready_text_color", palette.text),
                // Writing suggestions and correction actions.
                Map.entry("entrance_bk", palette.function),
                Map.entry("entrance_selectedbk", palette.key),
                Map.entry("entrance_fonticon_text", palette.accent),
                Map.entry("recommend_drawer_handle_bk", palette.key),
                Map.entry("recommend_bk", palette.key),
                Map.entry("recommend_pushedbk", palette.function),
                Map.entry("recommend_button_bk", palette.function),
                Map.entry("recommend_button_bk_disabled", withAlpha(palette.function, 77)),
                Map.entry("recommend_button_pushedbk", palette.key),
                Map.entry("recommend_button_selectedtext", palette.accent),
                Map.entry("recommend_button_text_disabled", withAlpha(palette.text, 105)),
                Map.entry("recommend_polish_replace_button_bk", palette.enter),
                Map.entry("recommend_polish_replace_button_bk_disabled", withAlpha(palette.enter, 77)),
                Map.entry("recommend_polish_replace_button_pushedbk", withAlpha(palette.enter, 204)),
                Map.entry("recommend_polish_replace_button_text_color", palette.enterText),
                Map.entry("recommend_polish_replace_button_text_color_disabled", withAlpha(palette.enterText, 105)),
                Map.entry("recommends_container_bkcolor", palette.background),
                Map.entry("recommends_container_bkcolor_disabled", withAlpha(palette.background, 77)),
                Map.entry("recommends_container_pushed_bkcolor", palette.function),
                Map.entry("recommends_list_split_bk", withAlpha(palette.text, 38)),
                Map.entry("recommends_common_bk", palette.background),
                Map.entry("recommends_common_text", palette.text),
                Map.entry("recommend_common_tip_icon", withAlpha(palette.text, 153)),
                Map.entry("recommends_tip_text_color", palette.accent),
                Map.entry("recommends_tip_bk_color", withAlpha(palette.accent, 38)),
                Map.entry("ai_common_tip_text", palette.text),
                Map.entry("correct_morecheck_bk", palette.enter),
                Map.entry("correct_morecheck_text", palette.enterText),
                Map.entry("correct_morecheck_pushedbk", palette.function),
                Map.entry("correct_morecheck_pushedtext", palette.text));

        Set<String> matched = new HashSet<>();
        Matcher matcher = COLOR.matcher(template);
        StringBuffer output = new StringBuffer(template.length());
        while (matcher.find()) {
            String name = matcher.group(2);
            Integer color = colors.get(name);
            if (color != null) {
                matched.add(name);
                matcher.appendReplacement(output, Matcher.quoteReplacement(
                        matcher.group(1) + rgba(color) + matcher.group(3)));
            }
        }
        matcher.appendTail(output);
        if (!matched.containsAll(REQUIRED)) {
            throw new IOException("Missing keyboard colors in host palette");
        }
        int closingTag = output.lastIndexOf("</resources>");
        if (closingTag < 0) {
            throw new IOException("Invalid host palette");
        }
        for (String name : INHERITED) {
            if (!matched.contains(name)) {
                output.insert(closingTag, "    <color name=\"" + name + "\">"
                        + rgba(colors.get(name)) + "</color>\n");
            }
        }
        return output.toString();
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    private static String rgba(int color) {
        int alpha = color >>> 24;
        return "rgba(" + ((color >>> 16) & 255) + ", " + ((color >>> 8) & 255)
                + ", " + (color & 255) + ", " + (alpha == 255 ? "1" : alpha / 255.0f) + ")";
    }
}
