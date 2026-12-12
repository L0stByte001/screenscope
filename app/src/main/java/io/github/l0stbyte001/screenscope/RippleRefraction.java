package io.github.l0stbyte001.screenscope;

/** Geometry for a travelling wave: the crest and trough push pixels in opposite directions. */
final class RippleRefraction {
    private RippleRefraction() {}

    static float amplitude(int intensity,float density) {
        return 36f*density*(intensity/100f);
    }

    static float span(float band,float density) {
        return Math.max(142f*density,1.30f*band);
    }

    static float offset(float distance,float front,float span,float amplitude) {
        float t=(distance-front)/span;
        if(t<=-1f || t>=1f) return 0f;
        float falloff=1f-t*t;
        return 3.49f*t*falloff*falloff*amplitude;
    }

    /** Soft-limit each component at its destination edge so no outside pixels are exposed. */
    static float withinEdge(float coordinate,float length,float delta) {
        float room=delta<0 ? coordinate : length-coordinate;
        if(room<=0 || delta==0) return coordinate;
        return coordinate+delta*room/(room+Math.abs(delta));
    }
}
