package io.github.l0stbyte001.screenscope;
import android.content.Intent;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import android.os.RemoteException;
public final class NoSpeechRecognition extends RecognitionService {
    @Override protected void onStartListening(Intent intent, Callback callback) {
        try { callback.error(SpeechRecognizer.ERROR_CLIENT); } catch (RemoteException ignored) {}
    }
    @Override protected void onStopListening(Callback callback) {}
    @Override protected void onCancel(Callback callback) {}
}
