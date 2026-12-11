package io.github.l0stbyte001.screenscope;

import java.util.List;

public final class LanguageChoicesTest {
    private static void equal(List<Integer> got,List<Integer> expected) {
        if(!got.equals(expected)) throw new AssertionError(got+" != "+expected);
    }

    public static void main(String[] args) {
        var source=List.of("Auto detect","English","Français","Italian","Spanish");
        var target=source.subList(1,source.size());
        equal(LanguageChoices.matching(source,true,""),List.of(1,2,3,4));
        equal(LanguageChoices.matching(target,false,""),List.of(0,1,2,3));
        equal(LanguageChoices.matching(source,true,"  FRANCAIS "),List.of(2));
        equal(LanguageChoices.matching(source,true,"ita"),List.of(3));
        equal(LanguageChoices.matching(target,false,"ita"),List.of(2));
        equal(LanguageChoices.matching(source,true,"auto"),List.of());
        equal(LanguageChoices.matching(target,false,"no match"),List.of());
        System.out.println("Full-screen language picker filtering and original-index checks passed.");
    }
}
