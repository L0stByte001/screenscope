package io.github.l0stbyte001.screenscope;

/** Screenshot-pixel typography; independent of the system UI font scale. */
final class OverlayTextFit {
    private OverlayTextFit() {}
    static float fontSize(float sourceInkHeight,float referenceInkHeight,float referenceSize) {
        if(!(sourceInkHeight>0) || !(referenceInkHeight>0) || !(referenceSize>0)) return 1f;
        return Math.max(1f,sourceInkHeight*referenceSize/referenceInkHeight);
    }

    static float horizontalScale(float desiredWidth,float visibleWidth) {
        return desiredWidth>0 ? Math.min(1f,Math.max(1f,visibleWidth)/desiredWidth) : 1f;
    }

    static float verticalScale(float inkHeight,float visibleHeight) {
        return inkHeight>0 ? Math.min(1f,Math.max(1f,visibleHeight)/inkHeight) : 1f;
    }

    static float centerInk(float measuredTop,float inkHeight,float scale,float visibleHeight) {
        return (visibleHeight-inkHeight*scale)*.5f-measuredTop*scale;
    }
}
