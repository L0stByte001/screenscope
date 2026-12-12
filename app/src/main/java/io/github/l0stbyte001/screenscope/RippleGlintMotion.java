package io.github.l0stbyte001.screenscope;

/** Bounded oscillation in the travelling wave's reference frame. */
final class RippleGlintMotion {
    private static final double TAU=2*Math.PI;
    private RippleGlintMotion() {}
    static float offset(float progress,float cycles,float phase,float radius) {
        return (float)Math.sin((progress*cycles+phase)*TAU)*radius;
    }

    /**
     * Recoil inward and follow through after either endpoint of a sinusoidal axis.
     * Phase follows the direction of the filament, even when it rotates backwards.
     * The short pulse has zero value and slope at its joins and never overshoots.
     */
    static float elastic(float radians,float axis,boolean increasing,float variation,float strength) {
        if(strength<=0) return axis;
        double traversed=(increasing?radians:-radians)/TAU-.25;
        float sinceTurn=(float)(traversed-.5*Math.floor(2*traversed));
        float duration=.17f+.02f*variation;
        if(sinceTurn>=duration) return axis;
        float t=sinceTurn/duration;
        float curve=4*t*(1-t);
        float recoil=strength*(.70f+.08f*variation)*curve*curve*curve;
        return axis*(1-recoil);
    }

    /** Limit a 2D offset without flattening its direction. */
    static float travelScale(float radial,float sideways,float maximum) {
        if(maximum<=0) return 0f;
        float squared=radial*radial+sideways*sideways;
        return squared<=maximum*maximum ? 1f : maximum/(float)Math.sqrt(squared);
    }
}
