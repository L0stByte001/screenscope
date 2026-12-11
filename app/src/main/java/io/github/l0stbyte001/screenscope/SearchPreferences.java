package io.github.l0stbyte001.screenscope;

import android.content.Context;

final class SearchPreferences {
    private static final String FILE="settings", TEXT_ENGINE="text_search_engine";
    private SearchPreferences() {}
    static SearchEngine engine(Context context) {
        return SearchEngine.fromKey(context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(TEXT_ENGINE,null));
    }
    static void setEngine(Context context,SearchEngine engine) {
        context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(TEXT_ENGINE,engine.name()).apply();
    }
}
