package com.zaid.fbplaylist;

/**
 * The six colour schemes from his mockups. One theme per scheme, so every screen, sheet and the player
 * follow the choice; the dark/light preference stays independent (each scheme has a light sibling).
 */
final class Scheme {
    static final String[] KEYS = {"blue", "purple", "green", "red", "pink", "gold"};
    /** Swatch colour shown in the switcher (the accent itself). */
    static final int[] SWATCH = {0xFF2E9BFF, 0xFF8B5CF6, 0xFF22C55E, 0xFFEF4444, 0xFFEC4899, 0xFFF5B301};

    static String current(android.content.SharedPreferences p) {
        String k = p.getString("scheme", "blue");
        for (String s : KEYS) if (s.equals(k)) return k;
        return "blue";
    }

    static int index(String key) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i;
        return 0;
    }

    static int styleId(String key, boolean dark) {
        switch (index(key)) {
            case 1: return dark ? R.style.SchemePurple : R.style.SchemePurpleLight;
            case 2: return dark ? R.style.SchemeGreen : R.style.SchemeGreenLight;
            case 3: return dark ? R.style.SchemeRed : R.style.SchemeRedLight;
            case 4: return dark ? R.style.SchemePink : R.style.SchemePinkLight;
            case 5: return dark ? R.style.SchemeGold : R.style.SchemeGoldLight;
            default: return dark ? R.style.SchemeBlue : R.style.SchemeBlueLight;
        }
    }

    static int labelRes(String key) {
        switch (index(key)) {
            case 1: return R.string.scheme_purple;
            case 2: return R.string.scheme_green;
            case 3: return R.string.scheme_red;
            case 4: return R.string.scheme_pink;
            case 5: return R.string.scheme_gold;
            default: return R.string.scheme_blue;
        }
    }
}
