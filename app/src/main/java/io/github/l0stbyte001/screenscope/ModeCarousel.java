package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import java.util.function.IntConsumer;

/** Four visible buttons; a horizontal swipe changes one mode without moving them off screen. */
final class ModeCarousel extends LinearLayout {
    private static final String[] NAMES={"Text","Translate","Search","QR"};
    private static final int[] ICONS={R.drawable.ic_mode_text,R.drawable.ic_mode_translate,
        R.drawable.ic_mode_search,R.drawable.ic_mode_qr};
    private final ScopeIconButton[] items=new ScopeIconButton[NAMES.length];
    private final IntConsumer change;
    private final int slop;
    private int active=0;
    private float downX,downY;
    private boolean swiping;
    private OverlayPalette palette=OverlayPalette.DARK;

    ModeCarousel(Context c,int initialMode,IntConsumer change) {
        super(c);
        this.change=change;
        active=Math.max(0,Math.min(NAMES.length-1,initialMode));
        slop=ViewConfiguration.get(c).getScaledTouchSlop();
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBaselineAligned(false);
        setPadding(dp(4),dp(4),dp(4),dp(4));
        styleSurface();
        for(int i=0;i<items.length;i++) {
            final int index=i;
            ScopeIconButton item=new ScopeIconButton(c,ICONS[i],NAMES[i]);
            item.setSurface(0,0);
            item.setOnClickListener(v -> select(index));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(dp(2),0,dp(2),0);
            addView(item,lp);
            items[i]=item;
        }
        style();
    }

    private int dp(int n) { return MaterialUi.dp(getContext(),n); }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        if(MeasureSpec.getMode(widthSpec)==MeasureSpec.AT_MOST) {
            int available=MeasureSpec.getSize(widthSpec);
            int width=Math.min(dp(360),Math.max(Math.min(dp(208),available),Math.round(available*.88f)));
            widthSpec=MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY);
        }
        super.onMeasure(widthSpec,heightSpec);
    }

    void setPalette(OverlayPalette next) {
        if(next==palette) return;
        palette=next;
        styleSurface();
        style();
    }

    private void styleSurface() {
        setBackground(GlassUi.panel(getContext(),palette.barSurface,0,30));
    }

    private void style() {
        for(int i=0;i<items.length;i++) {
            boolean on=i==active;
            ScopeIconButton item=items[i];
            item.showMarker(on);
            item.setIconColor(palette.ink);
            item.setSelected(on);
        }
    }

    private void select(int next) {
        if(next==active) return;
        active=next;
        style();
        change.accept(active);
        announceForAccessibility(NAMES[active]);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch(event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX=event.getX();
                downY=event.getY();
                swiping=false;
                break;
            case MotionEvent.ACTION_MOVE:
                if(isHorizontalSwipe(event)) {
                    swiping=true;
                    return true;  // Android cancels the button press so the swipe cannot click it.
                }
                break;
            default:
                break;
        }
        return super.onInterceptTouchEvent(event);
    }

    private boolean isHorizontalSwipe(MotionEvent event) {
        float dx=Math.abs(event.getX()-downX),dy=Math.abs(event.getY()-downY);
        return dx>slop && dx>dy*1.25f;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE && isHorizontalSwipe(event)) swiping=true;
        if(event.getActionMasked()==MotionEvent.ACTION_UP && swiping) {
            float dx=event.getX()-downX;
            if(Math.abs(dx)>=dp(22)) select(Math.max(0,Math.min(items.length-1,active+(dx<0?1:-1))));
            swiping=false;
            return true;
        }
        if(event.getActionMasked()==MotionEvent.ACTION_CANCEL) swiping=false;
        return true;
    }
}
