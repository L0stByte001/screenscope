package io.github.l0stbyte001.screenscope;

public final class OverlayPaletteTest {
    private static void check(boolean pass,String label) {
        if(!pass) throw new AssertionError(label);
    }
    private static double lum(int pixel) {
        return .2126*linear((pixel>>16)&255)+.7152*linear((pixel>>8)&255)+.0722*linear(pixel&255);
    }
    private static double linear(int c) {
        double n=c/255.0;
        return n<=.04045?n/12.92:Math.pow((n+.055)/1.055,2.4);
    }
    private static int composite(int fg,int bg) {
        int a=fg>>>24,out=0xff000000;
        for(int shift=0;shift<24;shift+=8) {
            int c=((fg>>shift&255)*a+(bg>>shift&255)*(255-a)+127)/255;
            out|=c<<shift;
        }
        return out;
    }
    private static double contrast(int a,int b) {
        double x=lum(a),y=lum(b);
        return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    public static void main(String[] args) {
        OverlayPalette.Pixels mixed=(x,y) -> y<60?0xfff0f0f0:0xff222222;
        check(OverlayPalette.sample(mixed,0,0,90,35,0)==OverlayPalette.LIGHT,"bright region");
        check(OverlayPalette.sample(mixed,0,85,90,35,0)==OverlayPalette.DARK,"dark region");
        check(OverlayPalette.sample(mixed,25,40,90,10,90)==OverlayPalette.DARK,"rotated source region");
        check(OverlayPalette.sample((x,y)->x<35?0xff000000:0xffffffff,0,0,90,30,0)
            ==OverlayPalette.LIGHT,"original lettering does not dominate");
        check(OverlayPalette.sample(mixed,0,0,0,0,0)==OverlayPalette.DARK,"missing region");
        check(OverlayPalette.composite(0x58080808,0xffdddddd)==0xff939393,"sample the on-screen crop shade");
        check(OverlayPalette.sample((x,y)->OverlayPalette.composite(0x58080808,0xffc7c7c7),0,0,20,20,0)
            ==OverlayPalette.DARK,"adapt bare foreground to the rendered crop shade");
        int lightestCircle=OverlayPalette.composite(OverlayPalette.CIRCLE_FILL,0xffffffff);
        check(contrast(OverlayPalette.CIRCLE_INK,lightestCircle)>=7,"circle foreground on the brightest screenshot");
        for(var palette:OverlayPalette.values()) {
            for(int base:new int[]{0xff000000,0xffffffff,0xff38aa5f,0xffb52c22}) {
                int bar=composite(palette.barSurface,base);
                check(contrast(palette.ink,bar)>=4.5,"bar icons");
                int pill=composite(palette.actionSurface,base);
                check(contrast(palette.ink,pill)>=7,"detected Copy action stays legible over mixed screenshot regions");
                check(contrast(composite(palette.actionOutline,pill),pill)>1.4,"detected Copy action has a visible outline");
                check(contrast(palette.ink,composite(palette.textSurface,base))>=4.5,"overlay text");
                check(contrast(palette.ink,palette.selection)>=4.5,"selected overlay text");
            }
        }
        System.out.println("Adaptive overlay palette tests passed");
    }
}
