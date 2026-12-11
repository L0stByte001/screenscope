package io.github.l0stbyte001.screenscope;

import android.content.*;
import android.graphics.Bitmap;
import android.os.*;
import java.io.IOException;
import java.io.OutputStream;
import java.util.function.BiConsumer;

final class QrJob implements ServiceConnection {
    private final Context context;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Bitmap image;
    private final BiConsumer<String,String> done;
    private final Runnable timeout=() -> finish(null,"QR scanner timed out.");
    private final Messenger result=new Messenger(new Handler(Looper.getMainLooper(),reply -> {
        if(reply.what!=QrDecoderService.RESULT) return false;
        Bundle d=reply.getData();
        finish(d.getString(QrDecoderService.TEXT),d.getString(QrDecoderService.ERROR));
        return true;
    }));
    private boolean bound, ended;

    QrJob(Context c,Bitmap image,BiConsumer<String,String> done) {
        context=c;
        this.image=image;
        this.done=done;
    }
    void start() {
        try {
            bound=context.bindService(new Intent(context,QrDecoderService.class),this,Context.BIND_AUTO_CREATE);
            if(bound) ui.postDelayed(timeout,6500); else finish(null,"Could not start the isolated QR scanner.");
        } catch(RuntimeException e) { finish(null,"Could not start the isolated QR scanner."); }
    }
    @Override public void onServiceConnected(ComponentName name,IBinder binder) {
        if(ended) return;
        try {
            ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createReliablePipe();
            try(ParcelFileDescriptor read=pipe[0]) {
                Bundle d=new Bundle();
                d.putParcelable(QrDecoderService.IMAGE,read);
                Message request=Message.obtain(null,QrDecoderService.DECODE);
                request.setData(d);
                request.replyTo=result;
                new Messenger(binder).send(request);
            } catch(IOException | RemoteException | RuntimeException failure) {
                pipe[1].close();
                throw failure;
            }
            new Thread(() -> write(pipe[1]),"qr-image-pipe").start();
        } catch(IOException | RemoteException | RuntimeException failure) {
            finish(null,"Could not send the image to the QR scanner.");
        }
    }
    private void write(ParcelFileDescriptor fd) {
        try(OutputStream stream=new ParcelFileDescriptor.AutoCloseOutputStream(fd)) {
            int w=image.getWidth(), h=image.getHeight(), edge=Math.max(w,h);
            Bitmap input=edge<=1600 ? image : Bitmap.createScaledBitmap(image,
                Math.max(1,(int)(1600L*w/edge)),Math.max(1,(int)(1600L*h/edge)),true);
            try {
                if(!input.compress(Bitmap.CompressFormat.PNG,100,stream)) throw new IOException("Encode failed");
            } finally { if(input!=image) input.recycle(); }
        } catch(IOException | RuntimeException ignored) {
            // Service will report a failed read, or the timeout will close the job.
        }
    }
    @Override public void onNullBinding(ComponentName name) { finish(null,"QR scanner is unavailable."); }
    @Override public void onBindingDied(ComponentName name) { finish(null,"QR scanner stopped."); }
    @Override public void onServiceDisconnected(ComponentName name) { finish(null,"QR scanner disconnected."); }

    void cancel() {
        if(ended) return;
        ended=true;
        ui.removeCallbacks(timeout);
        if(bound) { context.unbindService(this); bound=false; }
    }
    private void finish(String raw,String error) {
        if(ended) return;
        cancel();
        done.accept(raw,error);
    }
}
