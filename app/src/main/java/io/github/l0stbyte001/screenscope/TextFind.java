package io.github.l0stbyte001.screenscope;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Literal substring search returning UTF-16 offsets for Android's text layout. */
final class TextFind {
    record Span(int start,int end) {}
    record Result(List<List<Span>> lines,int count) {}
    private TextFind() {}

    static Result find(List<String> lines,String rawQuery) {
        String query=rawQuery==null?"":rawQuery.strip();
        if(query.isEmpty() || query.length()>120) return new Result(List.of(),0);
        Pattern word=Pattern.compile(Pattern.quote(query),
            Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
        List<List<Span>> all=new ArrayList<>(lines.size());
        int count=0;
        for(String line:lines) {
            var matcher=word.matcher(line);
            var spans=new ArrayList<Span>();
            while(matcher.find()) {
                spans.add(new Span(matcher.start(),matcher.end()));
                count++;
            }
            all.add(List.copyOf(spans));
        }
        return new Result(List.copyOf(all),count);
    }
}
