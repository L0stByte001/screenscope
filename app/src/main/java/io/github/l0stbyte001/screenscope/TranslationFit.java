package io.github.l0stbyte001.screenscope;

import java.util.function.DoubleFunction;
import java.util.function.Predicate;

/** Stable font sizes and overflow space for inline translations. */
final class TranslationFit {
    private TranslationFit() {}
    /** Preserve the exact preferred size when it fits; otherwise find the largest fitting layout. */
    static <T> T largestFit(float preferred,DoubleFunction<T> layout,Predicate<T> fits) {
        float hi=Math.max(1f,preferred);
        T nominal=layout.apply(hi);
        if(hi==1f || fits.test(nominal)) return nominal;
        float lo=1f;
        T best=layout.apply(lo);
        if(!fits.test(best)) return best; // Caller uniformly scales even this complete layout.
        for(int i=0;i<11 && hi-lo>.025f;i++) {
            float candidate=(lo+hi)*.5f;
            T measured=layout.apply(candidate);
            if(fits.test(measured)) {
                lo=candidate;
                best=measured;
            } else hi=candidate;
        }
        return best;
    }

    static boolean sameSize(float reference,float next) {
        return reference>0 && next/reference>=.77f && next/reference<=1.30f;
    }

    static float frameHeight(float y,float height,float fontSize,float bottomBoundary) {
        float available=Math.max(0,bottomBoundary-y);
        return Math.max(height,Math.min(available,height+fontSize*2.7f));
    }

    static boolean overlapsHorizontally(OcrGeometry a,OcrGeometry b) {
        return Math.min(a.x()+a.width(),b.x()+b.width())-Math.max(a.x(),b.x())>2;
    }
}
