package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.voice.VoiceInteractionSession;

/** Capture with Android's assistant API, but display below SystemUI in an activity. */
final class ScopeSession extends VoiceInteractionSession {
    private static final long CAPTURE_WAIT_MS=1_000;
    private final Context context;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable openAfterWait=this::openActivity;
    private ScreenCapture capture;
    private boolean showing, launched, screenshotReceived;

    ScopeSession(Context context) { super(context); this.context=context; }

    @Override public void onPrepareShow(Bundle args,int flags) {
        super.onPrepareShow(args,flags);
        setUiEnabled(false);
        reset();
        capture=new ScreenCapture();
    }

    @Override public void onShow(Bundle args,int flags) {
        super.onShow(args,flags);
        showing=true;
        if(screenshotReceived || (flags & SHOW_WITH_SCREENSHOT)==0) openActivity();
        else ui.postDelayed(openAfterWait,CAPTURE_WAIT_MS);
    }

    @Override public void onHandleScreenshot(Bitmap screenshot) {
        if(capture==null || screenshotReceived) return;
        screenshotReceived=true;
        if(screenshot!=null && screenshot.getConfig()==Bitmap.Config.HARDWARE)
            screenshot=screenshot.copy(Bitmap.Config.ARGB_8888,false);
        capture.set(screenshot);
        openActivity();
    }

    private void openActivity() {
        if(!showing || launched || capture==null) return;
        launched=true;
        ui.removeCallbacks(openAfterWait);
        String token=capture.offer();
        Intent intent=new Intent(context,ScopeActivity.class).putExtra(ScreenCapture.EXTRA,token)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try { startAssistantActivity(intent); }
        catch(RuntimeException unavailable) { ScreenCapture.cancel(token); capture.clear(); }
    }

    private void reset() {
        ui.removeCallbacks(openAfterWait);
        if(capture!=null && !launched) capture.clear();
        capture=null;
        showing=false;
        launched=false;
        screenshotReceived=false;
    }

    @Override public void onHide() { reset(); super.onHide(); }
    @Override public void onDestroy() { reset(); super.onDestroy(); }
}
