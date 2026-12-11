package io.github.l0stbyte001.screenscope;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.UUID;
import java.util.function.Consumer;

/** Process-local handoff; pixel data is never put in an Intent, bundle, or file. Main thread only. */
final class ScreenCapture {
    static final String EXTRA="io.github.l0stbyte001.screenscope.CAPTURE";
    private static final long LAUNCH_TTL=10_000;
    private static final Handler ui=new Handler(Looper.getMainLooper());
    private static final OneTimeResume<ScreenCapture> slot=new OneTimeResume<>();
    private boolean delivered, cleared;
    private Bitmap screenshot;
    private Consumer<Bitmap> consumer;

    String offer() {
        String token=UUID.randomUUID().toString();
        slot.put(token,this,SystemClock.elapsedRealtime()+LAUNCH_TTL);
        ui.postDelayed(() -> slot.clear(token),LAUNCH_TTL);
        return token;
    }

    static ScreenCapture take(String token) {
        return slot.take(token,SystemClock.elapsedRealtime());
    }

    static void cancel(String token) { slot.clear(token); }

    void set(Bitmap value) {
        if(cleared || delivered) return;
        delivered=true;
        screenshot=value;
        dispatch();
    }

    void observe(Consumer<Bitmap> callback) {
        if(cleared) return;
        consumer=callback;
        dispatch();
    }

    private void dispatch() {
        if(!delivered || consumer==null) return;
        var callback=consumer;
        var value=screenshot;
        clear();
        callback.accept(value);
    }

    void clear() {
        cleared=true;
        screenshot=null;
        consumer=null;
    }
}
