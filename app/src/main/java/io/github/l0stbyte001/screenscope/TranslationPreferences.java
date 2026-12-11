package io.github.l0stbyte001.screenscope;

import android.content.Context;

final class TranslationPreferences {
    private TranslationPreferences() {}
    record Config(boolean libre,String server,String apiKey) {}

    static Config get(Context context) {
        var preferences=context.getSharedPreferences("settings",Context.MODE_PRIVATE);
        return new Config(preferences.getBoolean("libre_translate",false),
            preferences.getString("libre_server",""),preferences.getString("libre_key",""));
    }

    static void selectGoogle(Context context) {
        context.getSharedPreferences("settings",Context.MODE_PRIVATE).edit()
            .putBoolean("libre_translate",false).apply();
    }

    static void selectLibre(Context context,String server,String apiKey) {
        context.getSharedPreferences("settings",Context.MODE_PRIVATE).edit()
            .putString("libre_server",server).putString("libre_key",apiKey)
            .putBoolean("libre_translate",true).apply();
    }
}
