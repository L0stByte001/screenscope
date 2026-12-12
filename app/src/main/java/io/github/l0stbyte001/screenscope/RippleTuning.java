package io.github.l0stbyte001.screenscope;

/** Fixed release profile and normalized values for the ripple renderer. */
record RippleTuning(int speed,int count,int radius,int glow,int opacity,int motion,int travel,boolean rainbow,
                    int distortion,int backdrop,ParticleGlow.Core core,int endRadius,int elasticity) {
    static final int BASE_DURATION_MS=920;
    private static final float CORE_FRACTION=.26f;
    // Render the verified profile on clean installs and upgrades alike.
    static final RippleTuning FINAL=new RippleTuning(125,880,230,70,55,95,120,true,
        30,40,ParticleGlow.Core.MATCH_GLOW,5,60);

    enum Control {
        DISTORTION(0,100,5), BACKDROP(0,100,5), SPEED(25,200,25), COUNT(240,1920,80),
        RADIUS(5,600,5), END_RADIUS(5,100,5), GLOW(50,200,10), OPACITY(10,100,5),
        MOTION(0,300,5), ELASTICITY(0,100,5), TRAVEL(0,120,5);

        final int min,max,step;
        Control(int min,int max,int step) { this.min=min; this.max=max; this.step=step; }
        int snap(int input) {
            int bounded=Math.min(max,Math.max(min,input));
            return min+Math.round((bounded-min)/(float)step)*step;
        }
    }

    RippleTuning {
        speed=Control.SPEED.snap(speed);
        count=Control.COUNT.snap(count);
        radius=Control.RADIUS.snap(radius);
        endRadius=Control.END_RADIUS.snap(endRadius);
        elasticity=Control.ELASTICITY.snap(elasticity);
        glow=Control.GLOW.snap(glow);
        opacity=Control.OPACITY.snap(opacity);
        motion=Control.MOTION.snap(motion);
        travel=Control.TRAVEL.snap(travel);
        distortion=Control.DISTORTION.snap(distortion);
        backdrop=Control.BACKDROP.snap(backdrop);
    }

    float backdropAlpha(float waveFade) {
        // Opacity is independent of the particles and zero leaves them entirely standalone.
        return backdrop/100f*waveFade;
    }

    int durationMs() { return Math.round(BASE_DURATION_MS*100f/speed); }
    float localProgress(float waveProgress) { return waveProgress*motion/speed; }
    float glowScale() { return glow/100f; }
    float radiusScale() { return radius/100f; }
    float radialScale(float distance,float extent) {
        if(endRadius==100 || extent<=0) return 1f;
        float t=Math.max(0,Math.min(1,distance/extent));
        float ease=t*t*(3-2*t);
        return 1f-(1f-endRadius/100f)*ease;
    }

    float coreRadius(float baseRadius,float radialScale) {
        return baseRadius*CORE_FRACTION*radiusScale()*radialScale;
    }

    float glowReach(float baseRadius) {
        // Keep feather thickness independent of the radius of the dot.
        return baseRadius*(glowScale()-CORE_FRACTION);
    }
    float elasticStrength() { return elasticity/100f; }
    float alpha() { return opacity/100f; }
}
