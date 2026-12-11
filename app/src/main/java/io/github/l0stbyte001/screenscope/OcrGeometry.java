package io.github.l0stbyte001.screenscope;

/** Maps a line reported in the cropped OCR input back into screenshot pixels. */
record OcrGeometry(float x,float y,float width,float height,float angleDegrees) {
    CropBox screenshotBounds(float left,float top,float right,float bottom) {
        double angle=Math.toRadians(angleDegrees), cos=Math.cos(angle), sin=Math.sin(angle);
        float minX=Float.POSITIVE_INFINITY,minY=Float.POSITIVE_INFINITY;
        float maxX=Float.NEGATIVE_INFINITY,maxY=Float.NEGATIVE_INFINITY;
        for(int i=0;i<4;i++) {
            float u=(i&1)==0?left:right,v=(i&2)==0?top:bottom;
            float px=(float)(x+u*cos-v*sin),py=(float)(y+u*sin+v*cos);
            minX=Math.min(minX,px); minY=Math.min(minY,py);
            maxX=Math.max(maxX,px); maxY=Math.max(maxY,py);
        }
        return new CropBox(minX,minY,maxX,maxY);
    }

    static OcrGeometry axisAligned(int left,int top,int right,int bottom,int cropX,int cropY) {
        if (right<=left || bottom<=top) return null;
        return new OcrGeometry(left+cropX,top+cropY,right-left,bottom-top,0);
    }
    static OcrGeometry rotated(int x0,int y0,int x1,int y1,int x3,int y3,int cropX,int cropY) {
        float dx=(float)x1-x0, dy=(float)y1-y0;
        float width=(float)Math.hypot(dx,dy);
        if (width<1) return null;
        // Project the left edge onto the perpendicular to the top edge.
        float height=(dx*(y3-y0)-dy*(x3-x0))/width;
        if (height<1) return null;
        return new OcrGeometry(x0+cropX,y0+cropY,width,height,(float)Math.toDegrees(Math.atan2(dy,dx)));
    }
}
