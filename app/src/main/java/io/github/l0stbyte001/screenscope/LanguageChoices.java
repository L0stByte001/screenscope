package io.github.l0stbyte001.screenscope;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class LanguageChoices {
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    private LanguageChoices() {}
    static String key(String value) {
        return MARKS.matcher(Normalizer.normalize(value.strip().toLowerCase(Locale.ROOT),Normalizer.Form.NFD))
            .replaceAll("");
    }
    static List<Integer> matching(List<String> labels,boolean pinnedAuto,String input) {
        String query=key(input);
        var indices=new ArrayList<Integer>();
        for(int i=pinnedAuto?1:0;i<labels.size();i++) {
            if(query.isEmpty() || key(labels.get(i)).contains(query)) indices.add(i);
        }
        return List.copyOf(indices);
    }
}
