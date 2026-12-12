package io.github.l0stbyte001.screenscope;

/** Palette and radius stops for a white point with a colored halo. */
final class ParticleGlow {
    private static final int[] MATERIAL={0xff42a5f5,0xff26c6da,0xff66bb6a,0xffffca28,
        0xffff7043,0xffec407a,0xffab47bc,0xff7e57c2};
    private static final int[] SPECTRUM={0xffef5350,0xffff7043,0xffffca28,0xffffee58,
        0xff9ccc65,0xff66bb6a,0xff26a69a,0xff26c6da,0xff42a5f5,0xff5c6bc0,0xff7e57c2,0xffab47bc};
    static final int COUNT=MATERIAL.length*3;
    static final int RAINBOW_COUNT=48;
    private ParticleGlow() {}

    enum Core {
        WHITE("White",0xffffffff), MATCH_GLOW("Match glow",0),
        RED("Red",0xffef5350), ORANGE("Orange",0xffff7043), AMBER("Amber",0xffffca28),
        YELLOW("Yellow",0xffffee58), LIME("Lime",0xff9ccc65), GREEN("Green",0xff66bb6a),
        TEAL("Teal",0xff26a69a), CYAN("Cyan",0xff26c6da), BLUE("Blue",0xff42a5f5),
        INDIGO("Indigo",0xff5c6bc0), VIOLET("Violet",0xffab47bc), PINK("Pink",0xffec407a);

        final String label;
        final int color;
        Core(String label,int color) { this.label=label; this.color=color; }
        int tint(int glow) { return this==MATCH_GLOW ? glow : color; }

        static Core fromName(String value) {
            if(value!=null) {
                try { return valueOf(value); }
                catch(IllegalArgumentException ignored) { /* Default for obsolete choices. */ }
            }
            return WHITE;
        }
    }

    static int[] spectrum() { return SPECTRUM.clone(); }
    static float sweepStart(float originX) { return originX==0 ? -90f : -180f; }
    static float sweepFraction(float originX) { return originX==.5f ? .5f : .25f; }

    static float[] stops() { return new float[]{0f,.26f,.36f,.51f,.72f,1f}; }

    static int[] colors(int index) { return colors(index,false,false); }

    static int rainbowIndex(float dx,float dy,float originX) {
        double angle=Math.atan2(dy,dx);
        if(angle>0) angle-=2*Math.PI;
        double start=originX==0 ? -Math.PI/2 : -Math.PI;
        double end=originX==1 ? -Math.PI/2 : 0;
        double fraction=Math.max(0,Math.min(1,(angle-start)/(end-start)));
        return (int)Math.round(fraction*(RAINBOW_COUNT-1));
    }

    static int[] colors(int index,boolean rainbow,boolean haloOnly) {
        int hue=hue(index,rainbow);
        int rim=mix(hue,0xff000000,.19f);
        int center=haloOnly ? 0x71000000|(hue&0xffffff) : 0xffffffff;
        int middle=haloOnly ? 0xc3000000|(hue&0xffffff) : 0xffffffff;
        return new int[]{center,middle,0xdf000000|(rim&0xffffff),
            0xa7000000|(hue&0xffffff),0x42000000|(hue&0xffffff),hue&0xffffff};
    }

    static int hue(int index,boolean rainbow) {
        if(rainbow) {
            float position=(SPECTRUM.length-1)*index/(float)(RAINBOW_COUNT-1);
            int base=(int)position;
            return mix(SPECTRUM[base],SPECTRUM[Math.min(SPECTRUM.length-1,base+1)],position-base);
        } else {
            int base=index/3;
            return mix(MATERIAL[base],MATERIAL[(base+1)%MATERIAL.length],(index%3)/3f);
        }
    }

    private static int mix(int a,int b,float amount) {
        int result=0xff000000;
        for(int shift=0;shift<=16;shift+=8) {
            int from=a>>shift&255,to=b>>shift&255;
            result|=Math.round(from+(to-from)*amount)<<shift;
        }
        return result;
    }
}
