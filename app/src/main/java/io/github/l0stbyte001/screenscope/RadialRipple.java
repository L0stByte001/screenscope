package io.github.l0stbyte001.screenscope;

/** Timing shared by the travelling particles and the OCR reveal mask. */
final class RadialRipple {
    private RadialRipple() {}

    static float front(float progress,float extent,float band) {
        float t=Math.max(0,Math.min(1,progress));
        return t*(1.34f-.34f*t)*(extent+band);
    }

    /** Reveal shortly behind the visible front, converging after it has left the screen. */
    static float revealFront(float progress,float extent,float band) {
        final float lag=.10f;
        if(progress<=lag) return 0f;
        if(progress>=1f) return extent+band;
        return front((progress-lag)/(1f-lag),extent,band*.72f);
    }

}
