package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.widget.Button;

/** A real, accessible button, with its vector drawn in the center instead of a text label. */
final class ScopeIconButton extends Button {
    private final Drawable glyph;
    private final int iconSize;
    private final Paint markerPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean marker;
    private boolean darkCircle;
    private int ink=GlassUi.INK;
    ScopeIconButton(Context c,int resource,String label) { this(c,resource,label,24); }
    ScopeIconButton(Context c,int resource,String label,int sizeDp) {
        super(c);
        iconSize=MaterialUi.dp(c,sizeDp);
        Drawable icon=c.getDrawable(resource);
        glyph=icon==null?null:icon.mutate();
        if(glyph!=null) glyph.setTint(GlassUi.INK);
        setPadding(0,0,0,0);
        setMinWidth(0); setMinimumWidth(0);
        setMinHeight(0); setMinimumHeight(0);
        setStateListAnimator(null);
        setContentDescription(label);
        setTooltipText(label);
    }
    void setIconColor(int color) {
        if(darkCircle) color=OverlayPalette.CIRCLE_INK;
        if(ink==color) return;
        ink=color;
        if(glyph!=null) glyph.setTint(color);
        invalidate();
    }
    void setSurface(int fill,int outline) {
        setBackground(GlassUi.touch(getContext(),fill,outline,30));
        setBackgroundTintList(null);
    }
    void showMarker(boolean show) {
        if(marker==show) return;
        marker=show;
        invalidate();
    }
    void setDarkCircle() {
        darkCircle=true;
        var circle=new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(OverlayPalette.CIRCLE_FILL);
        int stroke=Math.max(1,Math.round(getResources().getDisplayMetrics().density*1.25f));
        circle.setStroke(stroke,OverlayPalette.CIRCLE_INK);
        var mask=new android.graphics.drawable.GradientDrawable();
        mask.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        mask.setColor(android.graphics.Color.WHITE);
        setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff),circle,mask));
        setBackgroundTintList(null);
        setIconColor(OverlayPalette.CIRCLE_INK);
    }

    boolean usesDarkCircle() { return darkCircle; }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if(glyph==null) return;
        int size=Math.min(iconSize,Math.min(getWidth(),getHeight()));
        int x=(getWidth()-size)/2,y=(getHeight()-size)/2;
        glyph.setBounds(x,y,x+size,y+size);
        glyph.draw(canvas);
        if(marker) {
            float cx=getWidth()/2f, cy=getHeight()-MaterialUi.dp(getContext(),6);
            float half=MaterialUi.dp(getContext(),5), radius=MaterialUi.dp(getContext(),1);
            markerPaint.setColor(ink);
            canvas.drawRoundRect(cx-half,cy-radius,cx+half,cy+radius,radius,radius,markerPaint);
        }
    }
}
