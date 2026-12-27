package dev.doubaothemes;

enum KeyboardTheme {
    ORIGINAL("original", "原版",
            new Palette(0xEBEBEB, 0xFFFFFF, 0xBDC2C8, 0x4F84FF, 0x000000, 0x4F84FF, 0xFFFFFF),
            new Palette(0x3D3D3D, 0x737373, 0x4D4D4D, 0x4F84FF, 0xF2F2F2, 0xF2F2F2, 0xFFFFFF)),
    SOFT_BLUE("soft_blue", "柔和蓝",
            new Palette(0xE8EEF7, 0xFDFEFF, 0xC7D6EC, 0x315992, 0x1F314D, 0x335C97, 0xFFFFFF),
            new Palette(0x151D29, 0x303D51, 0x253247, 0xA9C4EF, 0xF0F5FF, 0xB6CEF5, 0x17253A)),
    MINT("mint", "薄荷浅绿",
            new Palette(0xDDEEE5, 0xF7FCF9, 0xC0DACB, 0x2D684F, 0x18392C, 0x235B44, 0xFFFFFF),
            new Palette(0x12251F, 0x2E483D, 0x21382F, 0xA1D7B8, 0xEDF8F2, 0xACE1C3, 0x142C22)),
    MONO("mono", "黑白",
            new Palette(0xE6E7E9, 0xFFFFFF, 0xCFD1D5, 0x33363C, 0x17191D, 0x383C44, 0xFFFFFF),
            new Palette(0x000000, 0x242528, 0x35363A, 0xD4D6DB, 0xF4F5F7, 0xE0E1E5, 0x18191B)),
    TARO("taro", "奶芋",
            new Palette(0xDCE0E8, 0xEFF1F5, 0xCCD0DA, 0x7733D5, 0x4C4F69, 0x7733D5, 0xFFFFFF),
            new Palette(0x1E1E2E, 0x313244, 0x45475A, 0xCBA6F7, 0xCDD6F4, 0xCBA6F7, 0x1E1E2E)),
    TOKYO_NIGHT("tokyo_night", "东京霓虹",
            new Palette(0xD0D5E3, 0xE1E2E7, 0xB7C1E3, 0x3054A8, 0x233666, 0x264D9E, 0xFFFFFF),
            new Palette(0x1B1E2D, 0x292E42, 0x394B70, 0x7DCFFF, 0xC0CAF5, 0x7DCFFF, 0x1B1E2D)),
    TURQUOISE("turquoise", "松石",
            new Palette(0xD5E3DF, 0xF6F2EE, 0xA4C1C2, 0x21666D, 0x203E43, 0x205758, 0xF6F2EE),
            new Palette(0x0F1C1E, 0x1D3337, 0x2D4F56, 0xFDA47F, 0xE6EAEA, 0xA1CDD8, 0x0F1C1E));

    static final String ASSET_DIRECTORY = "skin/default/values/";

    final String id;
    final String title;
    private final Palette light;
    private final Palette dark;

    KeyboardTheme(String id, String title, Palette light, Palette dark) {
        this.id = id;
        this.title = title;
        this.light = light;
        this.dark = dark;
    }

    static KeyboardTheme fromId(String id) {
        for (KeyboardTheme theme : values()) {
            if (theme.id.equals(id)) {
                return theme;
            }
        }
        return ORIGINAL;
    }

    Palette palette(boolean darkMode) {
        return darkMode ? dark : light;
    }

    String suffix(boolean darkMode) {
        return "doubaothemes_" + id + (darkMode ? "_dark" : "_light");
    }

    String assetPath(boolean darkMode) {
        return ASSET_DIRECTORY + suffix(darkMode) + "_colors.xml";
    }

    static final class Palette {
        final int background;
        final int key;
        final int function;
        final int enter;
        final int text;
        final int accent;
        final int enterText;

        Palette(int background, int key, int function, int enter, int text, int accent, int enterText) {
            this.background = 0xff000000 | background;
            this.key = 0xff000000 | key;
            this.function = 0xff000000 | function;
            this.enter = 0xff000000 | enter;
            this.text = 0xff000000 | text;
            this.accent = 0xff000000 | accent;
            this.enterText = 0xff000000 | enterText;
        }

        boolean isDark() {
            int red = (background >> 16) & 0xff;
            int green = (background >> 8) & 0xff;
            int blue = background & 0xff;
            return (red * 299 + green * 587 + blue * 114) / 1000 < 128;
        }
    }
}
