package io.github.l0stbyte001.screenscope;

import android.service.voice.VoiceInteractionService;

/** Android requires assist context and screenshot together. The session only uses the bitmap. */
public final class ScopeAssistant extends VoiceInteractionService {
    @Override public void onReady() {
        super.onReady();
        // Blocking assist context also blocks screenshots in Android.
        setDisabledShowContext(0);
    }
}
