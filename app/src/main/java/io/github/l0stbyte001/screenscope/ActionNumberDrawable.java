package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

final class ActionNumberDrawable extends Drawable {
    private final Paint circle=new Paint(Paint.ANTI_ALIAS_FLAG), text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String number;
    private final int size;
    ActionNumberDrawable(Context context,TextIntel.Kind kind,int index) {
        number=index>0?Integer.toString(index):"";
        circle.setColor(kind.badgeColor);
        text.setColor(Color.WHITE);
        text.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(MaterialUi.dp(context,11));
        size=index>0?Math.max(MaterialUi.dp(context,20),(int)Math.ceil(text.measureText(number))+MaterialUi.dp(context,8))
            :MaterialUi.dp(context,10);
    }
    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void draw(Canvas canvas) {
        var b=getBounds();
        float x=b.exactCenterX(), y=b.exactCenterY();
        canvas.drawCircle(x,y,Math.min(b.width(),b.height())/2f,circle);
        if(!number.isEmpty()) canvas.drawText(number,x,y-(text.ascent()+text.descent())/2f,text);
    }
    @Override public void setAlpha(int alpha) { circle.setAlpha(alpha); text.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { circle.setColorFilter(filter); text.setColorFilter(filter); invalidateSelf(); }
    @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
