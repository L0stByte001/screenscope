package io.github.l0stbyte001.screenscope;

import java.util.Arrays;

/** Shared neutral palettes for surfaces shown directly on top of a screenshot. */
enum OverlayPalette {
    LIGHT(0xff202020,0xf5ebebeb,0xffbccbe2,0xd9ededed,0xe6ededed,0x54202020),
    DARK(0xfffafafa,0xf5353535,0xff525c6c,0xd91e1e1e,0xe6282828,0x62fafafa);

    static final int CIRCLE_INK=0xffffffff;
    static final int CIRCLE_FILL=0xb3000000;
    final int ink,textSurface,selection,barSurface,actionSurface,actionOutline;
    OverlayPalette(int ink,int textSurface,int selection,int barSurface,int actionSurface,int actionOutline) {
        this.ink=ink;
        this.textSurface=textSurface;
        this.selection=selection;
        this.barSurface=barSurface;
        this.actionSurface=actionSurface;
        this.actionOutline=actionOutline;
    }

    static int composite(int foreground,int opaqueBase) {
        int alpha=foreground>>>24, out=0xff000000;
        for(int shift=0;shift<24;shift+=8) {
            int channel=((foreground>>shift&255)*alpha+(opaqueBase>>shift&255)*(255-alpha)+127)/255;
            out|=channel<<shift;
        }
        return out;
    }

    interface Pixels { int sample(float x,float y); }

    static OverlayPalette sample(Pixels pixels,float x,float y,float width,float height,float angle) {
        if(width<=0 || height<=0) return DARK;
        double rad=Math.toRadians(angle),cos=Math.cos(rad),sin=Math.sin(rad);
        int[] values=new int[63];
        // The median ignores most of the original lettering and isolated reflections.
        for(int row=0;row<7;row++) for(int col=0;col<9;col++) {
            float u=(col+.5f)*width/9, v=(row+.5f)*height/7;
            int pixel=pixels.sample(x+(float)(u*cos-v*sin),y+(float)(u*sin+v*cos));
            values[row*9+col]=(54*((pixel>>16)&255)+183*((pixel>>8)&255)+19*(pixel&255))>>8;
        }
        Arrays.sort(values);
        return values[values.length/2]>=140 ? LIGHT : DARK;
    }
}
