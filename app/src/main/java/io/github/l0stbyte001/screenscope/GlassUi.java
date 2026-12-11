package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import com.google.android.material.button.MaterialButton;

/** Translucent Material surfaces that remain legible on a light screenshot. */
final class GlassUi {
    static final int PAPER=0xfffafafa, INK=0xff202020;
    private GlassUi() {}
    static Drawable panel(Context c,int fill,int border,int radius) {
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{fill,fill});
        bg.setCornerRadius(MaterialUi.dp(c,radius));
        if(border!=0) bg.setStroke(MaterialUi.dp(c,1),border);
        return bg;
    }
    static Drawable glass(Context c,int radius) {
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xa63d3d3d,0xb5212121});
        bg.setCornerRadius(MaterialUi.dp(c,radius));
        bg.setStroke(MaterialUi.dp(c,1),0x38ffffff);
        return bg;
    }
    static Drawable airyGlass(Context c,int radius) {
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0x94fafafa,0x72e2e2e2});
        bg.setCornerRadius(MaterialUi.dp(c,radius));
        return bg;
    }
    static Drawable lightGlass(Context c,int radius) {
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xc3fafafa,0xa0e2e2e2});
        bg.setCornerRadius(MaterialUi.dp(c,radius));
        bg.setStroke(MaterialUi.dp(c,1),0x6affffff);
        return bg;
    }
    static Drawable touch(Context c,int fill,int border,int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x66bcbcbc),panel(c,fill,border,radius),panel(c,Color.WHITE,0,radius));
    }
    /** Borderless action labels inside the floating Lens-style selection toolbar. */
    static Button pillAction(Context c,String label) {
        Button b=chip(c,label);
        b.setBackground(touch(c,0,0,24));
        finishPill(b);
        return b;
    }
    static AdaptivePill adaptivePillAction(Context c,String label) {
        AdaptivePill b=new AdaptivePill(c);
        configureChip(c,b,label);
        finishPill(b);
        b.setPalette(OverlayPalette.DARK);
        return b;
    }
    static final class AdaptivePill extends MaterialButton {
        private OverlayPalette palette;
        AdaptivePill(Context c) { super(c); }
        void setPalette(OverlayPalette next) {
            if(palette==next) return;
            palette=next;
            setBackground(touch(getContext(),next.actionSurface,next.actionOutline,24));
            setBackgroundTintList(null);
            setTextColor(next.ink);
        }
    }
    private static void finishPill(Button b) {
        b.setTextSize(14);
        b.setElevation(0);
        b.setStateListAnimator(null);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }
    static Button chip(Context c,String label) {
        MaterialButton b=new MaterialButton(c);
        configureChip(c,b,label);
        return b;
    }
    private static void configureChip(Context c,MaterialButton b,String label) {
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(INK);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(MaterialUi.dp(c,44));
        b.setMinimumHeight(MaterialUi.dp(c,44));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        int inset=MaterialUi.dp(c,14);
        b.setPadding(inset,0,inset,0);
        b.setBackground(touch(c,0xacececec,0x43ffffff,24));
        b.setBackgroundTintList(null);
    }
}
