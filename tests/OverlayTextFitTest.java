package io.github.l0stbyte001.screenscope;

final class OverlayTextFitTest {
    private static void equal(float want,float actual) {
        if(Math.abs(want-actual)>0.001f || !Float.isFinite(actual))
            throw new AssertionError(want+" != "+actual);
    }

    public static void main(String[] args) {
        equal(18,OverlayTextFit.fontSize(9,64,128));   // Small body text.
        equal(48,OverlayTextFit.fontSize(24,64,128));  // Heading on the same screen.
        equal(32,OverlayTextFit.fontSize(16,64,128));
        equal(32,OverlayTextFit.fontSize(12,48,128));  // Same font, different glyph heights.
        equal(1,OverlayTextFit.fontSize(12,0,128));
        equal(.75f,OverlayTextFit.horizontalScale(120,90));
        equal(1,OverlayTextFit.horizontalScale(88,90));
        equal(1,OverlayTextFit.verticalScale(18,18)); // Wider text doesn't change vertical scale.
        equal(.8f,OverlayTextFit.verticalScale(20,16));
        equal(-3,OverlayTextFit.centerInk(5,16,1,20));
        equal(-4,OverlayTextFit.centerInk(5,20,.8f,16));
        System.out.println("OCR sizes, wide text fit and visual baseline passed.");
    }
}
