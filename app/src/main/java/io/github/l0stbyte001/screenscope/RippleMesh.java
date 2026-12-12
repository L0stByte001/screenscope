package io.github.l0stbyte001.screenscope;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Reprojects the display bitmap only; the captured image and OCR coordinates stay unchanged. */
final class RippleMesh {
    private final Paint image=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float density;
    private float width,height,originX;
    private int columns,rows;
    private float[] base,vertices,rays;
    private float[] distances;

    RippleMesh(float density) { this.density=density; }

    private void prepare(float width,float height,float originX) {
        if(base!=null && width==this.width && height==this.height && originX==this.originX) return;
        this.width=width;
        this.height=height;
        this.originX=originX;
        // Precompute the ray from the epicenter for each vertex. Reuse the grid each frame.
        columns=Math.max(2,Math.min(96,(int)Math.ceil(width/(8*density))));
        rows=Math.max(2,Math.min(132,(int)Math.ceil(height/(8*density))));
        int count=(columns+1)*(rows+1);
        vertices=new float[count*2];
        base=new float[count*2];
        rays=new float[count*2];
        distances=new float[count];
        for(int row=0,i=0;row<=rows;row++) {
            float y=height*row/rows;
            for(int col=0;col<=columns;col++,i++) {
                float x=width*col/columns;
                float dx=x-width*originX,dy=y-height;
                base[2*i]=x;
                base[2*i+1]=y;
                float distance=(float)Math.hypot(dx,dy);
                distances[i]=distance;
                // Keep the entire perimeter anchored, including the epicenter.
                if(row==0 || row==rows || col==0 || col==columns || distance==0) continue;
                float edge=Math.min(Math.min(x,width-x),Math.min(y,height-y));
                float edgeFade=Math.min(1,edge/(52*density));
                edgeFade=edgeFade*edgeFade*(3-2*edgeFade);
                rays[2*i]=dx/distance*edgeFade;
                rays[2*i+1]=dy/distance*edgeFade;
            }
        }
    }

    void draw(Canvas canvas,Bitmap bitmap,RectF page,float origin,float front,float span,float amplitude) {
        if(amplitude<=0 || bitmap==null || page.isEmpty()) {
            if(bitmap!=null) canvas.drawBitmap(bitmap,null,page,image);
            return;
        }
        prepare(page.width(),page.height(),origin);
        for(int i=0;i<distances.length;i++) {
            float delta=RippleRefraction.offset(distances[i],front,span,amplitude);
            int j=i*2;
            vertices[j]=RippleRefraction.withinEdge(base[j],width,delta*rays[j])+page.left;
            vertices[j+1]=RippleRefraction.withinEdge(base[j+1],height,delta*rays[j+1])+page.top;
        }
        canvas.drawBitmapMesh(bitmap,columns,rows,vertices,0,null,0,image);
    }
}
