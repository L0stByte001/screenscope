package io.github.l0stbyte001.screenscope;

/** Crop geometry in view coordinates. Android-independent for gesture and mapping tests. */
record CropBox(float l,float t,float r,float b) {
    static final int NONE=0, LEFT=1, TOP=2, RIGHT=4, BOTTOM=8, MOVE=16;
    float width() { return r-l; }
    float height() { return b-t; }
    boolean contains(float x,float y) { return x>=l && x<=r && y>=t && y<=b; }

    boolean isOutsideTap(float startX,float startY,float endX,float endY,float slop) {
        return !contains(startX,startY) && !contains(endX,endY) && isTap(startX,startY,endX,endY,slop);
    }

    static boolean isTap(float startX,float startY,float endX,float endY,float slop) {
        return Math.hypot(endX-startX,endY-startY)<=slop;
    }

    int hit(float x,float y,float radius) {
        if(x<l-radius || x>r+radius || y<t-radius || y>b+radius) return NONE;
        float dl=Math.abs(x-l),dr=Math.abs(x-r),dt=Math.abs(y-t),db=Math.abs(y-b);
        int h=Math.min(dl,dr)<=radius?(dl<=dr?LEFT:RIGHT):0;
        int v=Math.min(dt,db)<=radius?(dt<=db?TOP:BOTTOM):0;
        return h!=0 || v!=0 ? h|v : contains(x,y)?MOVE:NONE;
    }

    CropBox adjusted(int handle,float dx,float dy,CropBox frame,float minSize) {
        if(handle==MOVE) {
            float x=clamp(dx,frame.l-l,frame.r-r),y=clamp(dy,frame.t-t,frame.b-b);
            return new CropBox(l+x,t+y,r+x,b+y);
        }
        float minX=Math.min(minSize,width()),minY=Math.min(minSize,height());
        return new CropBox(
            (handle&LEFT)!=0?clamp(l+dx,frame.l,r-minX):l,
            (handle&TOP)!=0?clamp(t+dy,frame.t,b-minY):t,
            (handle&RIGHT)!=0?clamp(r+dx,l+minX,frame.r):r,
            (handle&BOTTOM)!=0?clamp(b+dy,t+minY,frame.b):b);
    }

    CropBox remap(CropBox from,CropBox to) {
        return new CropBox(
            to.l+clamp((l-from.l)/from.width(),0,1)*to.width(),
            to.t+clamp((t-from.t)/from.height(),0,1)*to.height(),
            to.l+clamp((r-from.l)/from.width(),0,1)*to.width(),
            to.t+clamp((b-from.t)/from.height(),0,1)*to.height());
    }

    record Anchor(float x,float y) {}

    /** Prefer above and right-aligned; tuck inside the top edge when the header takes that space. */
    Anchor anchorActions(CropBox safe,float toolbarWidth,float toolbarHeight,float gap) {
        float maxX=Math.max(safe.l,safe.r-toolbarWidth);
        float maxY=Math.max(safe.t,safe.b-toolbarHeight);
        float above=t-toolbarHeight-gap;
        float y=above>=safe.t?above:t+gap;
        return new Anchor(clamp(r-toolbarWidth,safe.l,maxX),clamp(y,safe.t,maxY));
    }

    /** Put Clear immediately below the bottom midpoint where possible. */
    Anchor anchorClear(CropBox safe,float buttonWidth,float buttonHeight,float gap) {
        float maxX=Math.max(safe.l,safe.r-buttonWidth);
        float maxY=Math.max(safe.t,safe.b-buttonHeight);
        float below=b+gap;
        float y=below<=maxY?below:b-buttonHeight-gap;
        return new Anchor(clamp((l+r-buttonWidth)/2,safe.l,maxX),clamp(y,safe.t,maxY));
    }

    /** Put the selection action above the active visual line, not above the whole OCR block. */
    Anchor anchorSelectedLine(CropBox safe,float buttonWidth,float buttonHeight,float gap) {
        float maxX=Math.max(safe.l,safe.r-buttonWidth);
        float maxY=Math.max(safe.t,safe.b-buttonHeight);
        float above=t-buttonHeight-gap;
        float y=above>=safe.t?above:b+gap;
        return new Anchor(clamp((l+r-buttonWidth)/2,safe.l,maxX),clamp(y,safe.t,maxY));
    }

    record Pixels(int x,int y,int width,int height) {}
    Pixels pixels(CropBox frame,int width,int height) {
        int x=(int)Math.floor(pixel(l,frame.l,frame.r,width));
        int y=(int)Math.floor(pixel(t,frame.t,frame.b,height));
        int right=(int)Math.ceil(pixel(r,frame.l,frame.r,width));
        int bottom=(int)Math.ceil(pixel(b,frame.t,frame.b,height));
        return new Pixels(x,y,right-x,bottom-y);
    }

    private static double pixel(float edge,float begin,float end,int extent) {
        return Math.max(0,Math.min(extent,((double)edge-begin)*extent/((double)end-begin)));
    }

    private static float clamp(float value,float min,float max) { return Math.max(min,Math.min(value,max)); }
}
