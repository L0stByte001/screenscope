package io.github.l0stbyte001.screenscope;

public final class OcrGeometryTest {
    public static void main(String[] args) {
        expect(OcrGeometry.axisAligned(12,24,112,42,0,0),12,24,100,18,0);
        expect(OcrGeometry.axisAligned(12,24,112,42,350,210),362,234,100,18,0);
        expect(OcrGeometry.rotated(10,20,10,120,-10,20,250,310),260,330,100,20,90);
        expect(OcrGeometry.rotated(15,35,95,95,3,51,150,90),165,125,100,20,36.8699f);
        expect(OcrGeometry.rotated(20,25,120,25,35,45,0,0),20,25,100,20,0);
        check(OcrGeometry.rotated(10,20,10,20,10,30,1,1)==null,"zero top edge");
        check(OcrGeometry.rotated(10,20,50,20,10,10,0,0)==null,"invalid corner orientation");
        check(OcrGeometry.axisAligned(4,4,4,6,0,0)==null,"empty fallback box");
        check(new OcrGeometry(100,50,80,40,90).screenshotBounds(5,10,35,20)
            .equals(new CropBox(80,55,90,85)),"rotated active line bounds");
        check(new OcrGeometry(10,20,80,40,0).screenshotBounds(0,20,45,30)
            .equals(new CropBox(10,40,55,50)),"wrapped visual line is not the whole block");
        System.out.println("OCR and active visual line geometry checks passed.");
    }
    private static void expect(OcrGeometry actual,float x,float y,float width,float height,float angle) {
        check(actual!=null,"missing geometry");
        check(close(actual.x(),x) && close(actual.y(),y) && close(actual.width(),width)
            && close(actual.height(),height) && close(actual.angleDegrees(),angle),"unexpected geometry: "+actual);
    }
    private static boolean close(float a,float b) { return Math.abs(a-b)<0.001f; }
    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
}
