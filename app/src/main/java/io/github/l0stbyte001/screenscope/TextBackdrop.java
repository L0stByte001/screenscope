package io.github.l0stbyte001.screenscope;

/** Local, opaque screenshot color behind OCR or translated text, independent from HUD styling. */
record TextBackdrop(int surface,int ink,int selection) {
    private static final int LIGHT_INK=0xfffafafa, DARK_INK=0xff141414;
    private static final float MIN_CONTRAST=4.5f;
    private static final int COLS=13, ROWS=7, INNER=COLS*ROWS, OUTER=COLS*2;
    private static final float[] LINEAR=new float[256];
    static {
        for(int i=0;i<256;i++) {
            double channel=i/255.0;
            LINEAR[i]=(float)(channel<=.04045 ? channel/12.92 : Math.pow((channel+.055)/1.055,2.4));
        }
    }

    static TextBackdrop sample(OverlayPalette.Pixels pixels,OcrGeometry region) {
        double angle=Math.toRadians(region.angleDegrees()),cos=Math.cos(angle),sin=Math.sin(angle);
        int[] values=new int[INNER+OUTER];
        for(int row=0;row<ROWS;row++) for(int col=0;col<COLS;col++) {
            values[row*COLS+col]=pixel(pixels,region,cos,sin,(col+.5f)/COLS,(row+.5f)/ROWS);
        }
        // Nearby rows help when glyph strokes are dense. A nearby color must also
        // appear inside the line, so the surrounding page cannot replace a chat bubble.
        float margin=Math.min(.12f,4f/region.height());
        for(int col=0;col<COLS;col++) {
            float u=(col+.5f)/COLS;
            values[INNER+col]=pixel(pixels,region,cos,sin,u,-margin);
            values[INNER+COLS+col]=pixel(pixels,region,cos,sin,u,1+margin);
        }
        int winning=0,best=-1;
        for(int i=0;i<INNER;i++) {
            int score=0,local=0;
            for(int j=0;j<values.length;j++) if(similar(values[i],values[j])) {
                if(j<INNER) { score+=2; local++; }
                else score++;
            }
            if(local>=3 && score>best) { winning=i; best=score; }
        }
        int center=values[winning],red=0,green=0,blue=0,weight=0;
        for(int j=0;j<values.length;j++) {
            int c=values[j];
            if(!similar(c,center)) continue;
            int w=j<INNER?2:1;
            red+=w*(c>>16&255); green+=w*(c>>8&255); blue+=w*(c&255); weight+=w;
        }
        int background=rgb(red/weight,green/weight,blue/weight);
        float bg=luminance(background);
        int lights=0,darks=0;
        for(int i=0;i<INNER;i++) {
            float value=luminance(values[i]);
            if(value>.78f && value>bg+.19f) lights++;
            if(value<.08f && value<bg-.15f) darks++;
        }
        // Keep the apparent source ink, when measurable, rather than turning a
        // white-on-blue bubble into black text. Adjust the tint only for contrast.
        boolean light=lights>=3 && lights>=2*darks ? true
            : darks>=3 && darks>=2*lights ? false
            : contrast(background,LIGHT_INK)>=contrast(background,DARK_INK);
        int ink=light?LIGHT_INK:DARK_INK;
        int target=light?0xff000000:0xffffffff;
        if(contrast(background,ink)<MIN_CONTRAST) {
            for(int i=1;i<=100;i++) {
                int candidate=mix(background,target,i);
                if(contrast(candidate,ink)>=MIN_CONTRAST) { background=candidate; break; }
            }
        }
        return new TextBackdrop(background,ink,light?OverlayPalette.DARK.selection:OverlayPalette.LIGHT.selection);
    }

    private static int pixel(OverlayPalette.Pixels pixels,OcrGeometry r,double cos,double sin,float u,float v) {
        float x=u*r.width(),y=v*r.height();
        return pixels.sample(r.x()+(float)(x*cos-y*sin),r.y()+(float)(x*sin+y*cos))|0xff000000;
    }

    private static boolean similar(int a,int b) {
        return Math.abs((a>>16&255)-(b>>16&255))<=25
            && Math.abs((a>>8&255)-(b>>8&255))<=25 && Math.abs((a&255)-(b&255))<=25;
    }

    private static int rgb(int red,int green,int blue) { return 0xff000000 | red<<16 | green<<8 | blue; }

    private static int mix(int a,int b,int percent) {
        int result=0xff000000;
        for(int shift=0;shift<=16;shift+=8) {
            int channel=((a>>shift&255)*(100-percent)+(b>>shift&255)*percent+50)/100;
            result|=channel<<shift;
        }
        return result;
    }

    private static float luminance(int color) {
        return .2126f*LINEAR[color>>16&255]+.7152f*LINEAR[color>>8&255]+.0722f*LINEAR[color&255];
    }

    static float contrast(int a,int b) {
        float x=luminance(a),y=luminance(b);
        return (Math.max(x,y)+.05f)/(Math.min(x,y)+.05f);
    }
}
