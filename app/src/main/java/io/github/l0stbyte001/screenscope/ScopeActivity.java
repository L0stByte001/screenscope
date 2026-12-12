package io.github.l0stbyte001.screenscope;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.window.OnBackInvokedDispatcher;

public final class ScopeActivity extends Activity {
    private ScopeUi scope;
    private ScreenCapture capture;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN,0,0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE,0,0);
        }
        if(Build.VERSION.SDK_INT>=33) {
            setRecentsScreenshotEnabled(false);
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        }
        showCapture(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showCapture(intent);
    }

    private void showCapture(Intent intent) {
        var next=ScreenCapture.take(intent.getStringExtra(ScreenCapture.EXTRA));
        disposeUi();
        if(next==null) { finish(); return; }
        capture=next;
        scope=new ScopeUi(this);
        setContentView(scope.create());
        capture.observe(scope::showScreenshot);
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if(scope==null) return super.dispatchTouchEvent(event);
        var sheet=scope.beforeWindowTouch(event);
        try {
            return super.dispatchTouchEvent(event);
        } finally {
            if(sheet!=null) sheet.afterWindowTouch(event);
        }
    }

    private void back() {
        if(scope==null || !scope.back()) finish();
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() { back(); }

    private void disposeUi() {
        if(capture!=null) { capture.clear(); capture=null; }
        if(scope!=null) { scope.dispose(); scope=null; }
    }

    @Override @SuppressWarnings("deprecation") public void finish() {
        super.finish();
        if(Build.VERSION.SDK_INT<34) overridePendingTransition(0,0);
    }

    @Override protected void onDestroy() {
        disposeUi();
        super.onDestroy();
    }
}
