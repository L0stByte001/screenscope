package io.github.l0stbyte001.screenscope;

public final class SpeechPlanTest {
    private static void check(boolean pass,String label) {
        if(!pass) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        check(SpeechPlan.readingText("chosen words","chosen words and more").equals("chosen words"),"strict selection");
        check(SpeechPlan.readingText("","current crop").equals("current crop"),"crop fallback");
        check(SpeechPlan.readingText("  ","whole screen").equals("whole screen"),"full OCR fallback");
        check(SpeechPlan.readingText("","").isEmpty(),"no text available");
        String words="One two three four";
        check(SpeechPlan.seek(words,0,1000)==0,"start");
        check(SpeechPlan.seek(words,1000,1000)==words.length(),"end");
        check(SpeechPlan.seek(words,350,1000)==4,"snap inside a word");
        check(SpeechPlan.progress(4,8,1000)==500,"progress");
        check(SpeechPlan.progress(8,8,1000)==1000,"finished");
        check(SpeechPlan.skipSpace("abc  \n def",3)==7,"skip whitespace");
        String text="First sentence. Second one. ".repeat(70)+" 😀"+"z".repeat(82)+"🐦";
        int pos=0,parts=0;
        while(pos<text.length()) {
            int end=SpeechPlan.chunkEnd(text,pos,53);
            check(end>pos && end-pos<=53,"bounded forward chunks");
            check(end==text.length() || !Character.isLowSurrogate(text.charAt(end)),"UTF-16 safe chunk");
            pos=end; parts++;
        }
        check(parts>1,"large text spans multiple chunks");
        check(SpeechPlan.chunkEnd("A😀BCDEF",0,2)==1,"do not split a surrogate pair");
        check(SpeechPlan.chunkEnd("Many characters here. A longer second sentence with no stop",0,53)==21,"prefer sentence boundary");
        var crop=new CropBox(20,30,80,100);
        check(crop.isOutsideTap(16,54,17,55,8),"outside tap clears even within a handle's hit area");
        check(!crop.isOutsideTap(16,54,26,54,12),"crossing the edge does not clear");
        check(!crop.isOutsideTap(25,54,20,54,8),"inside tap does not clear");
        check(!crop.isOutsideTap(4,10,16,24,8),"outside drag does not clear");
        check(CropBox.isTap(140,90,142,91,8),"small motion is a tap");
        check(!CropBox.isTap(140,90,149,91,8),"drag does not dismiss find");
        System.out.println("Read-aloud timeline, UTF-16 chunking, and crop tap tests passed.");
    }
}
