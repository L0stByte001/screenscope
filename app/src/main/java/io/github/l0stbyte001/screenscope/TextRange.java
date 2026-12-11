package io.github.l0stbyte001.screenscope;

import java.text.BreakIterator;
import java.util.List;
import java.util.Locale;

record TextRange(int first,int start,int last,int end) {
    record Hit(int block,int offset) {}
    static TextRange between(Hit a,Hit b,List<String> texts) {
        if(a.block>b.block || (a.block==b.block && a.offset>b.offset)) {
            Hit other=a; a=b; b=other;
        }
        int[] left=word(texts.get(a.block),a.offset);
        int[] right=word(texts.get(b.block),b.offset);
        return new TextRange(a.block,left[0],b.block,right[1]);
    }
    private static int[] word(String s,int offset) {
        int i=Math.max(0,Math.min(s.length()-1,offset));
        // Layout returns carets, including the caret just after a word.
        while(i>0 && Character.isWhitespace(s.charAt(i))) i--;
        BreakIterator it=BreakIterator.getWordInstance(Locale.getDefault());
        it.setText(s);
        int left=it.isBoundary(i)?i:it.preceding(i);
        int right=it.following(i);
        return new int[]{left<0?0:left,right<0?s.length():right};
    }
    String extract(List<String> texts) {
        StringBuilder out=new StringBuilder();
        for(int i=first;i<=last;i++) {
            if(i>first) out.append('\n');
            String s=texts.get(i);
            out.append(s,i==first?start:0,i==last?end:s.length());
        }
        return out.toString().trim();
    }
}
