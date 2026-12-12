package io.github.l0stbyte001.screenscope;

/** Correlated folds and counter-rotating filaments in the expanding wave's local frame. */
final class ParticleFlow {
    private static final double TAU=2*Math.PI;
    private ParticleFlow() {}

    static float fold(float angle,float progress) {
        return .25f*(float)Math.sin(5*angle-7*progress+.46*Math.sin(3*angle+5*progress))
            +.13f*(float)Math.sin(9*angle+10*progress);
    }

    static float phase(float angle,float progress,float strand,boolean reverse) {
        float direction=reverse?-1f:1f;
        return (float)(TAU*strand+direction*(2.5*angle-10*progress)
            +.7*Math.sin(4*angle+7*progress)+(reverse?Math.PI*.35:0));
    }

    static float fade(float progress) {
        if(progress<=0 || progress>=1) return 0;
        float start=Math.min(1,progress/.16f);
        float end=Math.min(1,(1-progress)/.23f);
        return start*start*(3-2*start)*end*end*(3-2*end);
    }
}
