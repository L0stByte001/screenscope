package io.github.l0stbyte001.screenscope;

/** Progress is a position in the text, not an estimate of the voice's elapsed time. */
final class SpeechPlan {
    private SpeechPlan() {}

    /** The OCR result already corresponds to the current crop, or to the whole screenshot. */
    static String readingText(String selected,String currentOcr) {
        return selected.isBlank()?currentOcr:selected;
    }

    static int seek(String text,int progress,int scale) {
        if(progress<=0 || text.isEmpty()) return 0;
        if(progress>=scale) return text.length();
        int at=(int)((long)text.length()*progress/scale);
        if(at>0 && Character.isLowSurrogate(text.charAt(at))) at--;
        int floor=Math.max(0,at-28);
        for(int i=at;i>floor;i--) {
            if(Character.isWhitespace(text.charAt(i-1))) return skipSpace(text,i);
        }
        return at;
    }

    static int skipSpace(String text,int start) {
        while(start<text.length() && Character.isWhitespace(text.charAt(start))) start++;
        return start;
    }

    static int chunkEnd(String text,int start,int requestedMax) {
        int max=Math.min(text.length(),start+Math.max(2,requestedMax));
        if(max==text.length()) return max;
        if(Character.isLowSurrogate(text.charAt(max))) max--;
        int space=0;
        for(int i=max;i>start+Math.min(35,(max-start)/3);i--) {
            char current=text.charAt(i-1);
            if(current=='\n' || ((current=='.' || current=='?' || current=='!' || current=='。'
                || current=='！' || current=='？') && (current>127 || Character.isWhitespace(text.charAt(i)))))
                return i;
            if(space==0 && Character.isWhitespace(current)) space=i;
        }
        return space==0?max:space;
    }

    static int progress(int at,int length,int scale) {
        if(length<=0) return 0;
        return (int)Math.round((double)Math.max(0,Math.min(length,at))*scale/length);
    }
}
