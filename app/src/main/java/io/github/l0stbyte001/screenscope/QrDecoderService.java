package io.github.l0stbyte001.screenscope;

import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.*;
import com.google.zxing.ReaderException;
import java.io.InputStream;
import java.io.IOException;

/** An isolated UID receives a read-only pipe with one screenshot crop and returns only text. */
public final class QrDecoderService extends Service {
    static final int DECODE=1, RESULT=2;
    static final String IMAGE="image", TEXT="text", ERROR="error";
    private HandlerThread worker;
    private Messenger endpoint;
    @Override public void onCreate() {
        super.onCreate();
        worker=new HandlerThread("decode-qr");
        worker.start();
        endpoint=new Messenger(new Handler(worker.getLooper(),this::decode));
    }
    @Override public IBinder onBind(Intent intent) { return endpoint.getBinder(); }
    @Override public void onDestroy() { worker.quitSafely(); super.onDestroy(); }
    private boolean decode(Message request) {
        if(request.what!=DECODE || request.replyTo==null) return false;
        Bundle output=new Bundle();
        ParcelFileDescriptor fd=request.getData().getParcelable(IMAGE);
        if(fd!=null) {
            try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)) {
                Bitmap b=BitmapFactory.decodeStream(in);
                if(b==null || b.getWidth()>1600 || b.getHeight()>1600)
                    throw new IOException("Invalid QR image");
                Bitmap small=b;
                try {
                    int w=small.getWidth(),h=small.getHeight();
                    int[] rgb=new int[w*h];
                    small.getPixels(rgb,0,w,0,0,w,h);
                    String value=QrImageDecoder.decode(w,h,rgb);
                    if(value!=null && value.length()<=8192) output.putString(TEXT,value);
                    else output.putString(ERROR,"Unsupported QR payload size.");
                } finally { b.recycle(); }
            } catch(ReaderException noCode) {
                output.putString(ERROR,"No QR found. Circle just the code and try again.");
            } catch(IOException | RuntimeException unreadable) {
                output.putString(ERROR,"Could not read the selected image.");
            }
        } else output.putString(ERROR,"No image was supplied to the QR scanner.");
        try {
            Message reply=Message.obtain(null,RESULT);
            reply.setData(output);
            request.replyTo.send(reply);
        } catch(RemoteException disconnected) {
            // The caller already closed the session.
        }
        return true;
    }
}
