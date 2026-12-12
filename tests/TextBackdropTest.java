package io.github.l0stbyte001.screenscope;

final class TextBackdropTest {
    private static void check(boolean value,String what) {
        if(!value) throw new AssertionError(what);
    }
    private static void legible(TextBackdrop style) {
        check((style.surface()>>>24)==255,"old lettering must be covered");
        check(TextBackdrop.contrast(style.surface(),style.ink())>=4.5f,"ink color contrast");
        check(TextBackdrop.contrast(style.selection(),style.ink())>=4.5f,"selected text contrast");
    }
    public static void main(String[] args) {
        var line=new OcrGeometry(0,0,130,20,0);
        var blue=TextBackdrop.sample((x,y) -> y>6 && y<15 && (int)x%20<8 ? 0xffffffff : 0xff00a8ea,line);
        check((blue.surface()&255)>(blue.surface()>>8&255) && (blue.surface()>>8&255)>90,
            "cyan bubble should stay cyan, not become a gray strip");
        check((blue.ink()&255)>230,"white source letters retained");
        legible(blue);
        var pale=TextBackdrop.sample((x,y) -> y>6 && y<15 && (int)x%20<8?0xff171717:0xfffceadc,line);
        check(pale.surface()==0xfffceadc,"warm paper retained");
        check((pale.ink()&255)<32,"pale paper uses dark ink");
        legible(pale);
        var green=TextBackdrop.sample((x,y) -> y>0 && y<20 ? 0xff1d5640:0xffffffff,line);
        check(green.surface()==0xff1d5640,"outside white page must not replace a green plate");
        legible(green);
        var rotated=TextBackdrop.sample((x,y) -> x<24 && x>-24?0xff834586:0xffffffee,
            new OcrGeometry(22,0,130,22,90));
        check(rotated.surface()==0xff834586,"sample follows rotated text");
        legible(rotated);
        System.out.println("Local OCR backdrops passed: cyan, warm paper, edges, rotation, contrast.");
    }
}
