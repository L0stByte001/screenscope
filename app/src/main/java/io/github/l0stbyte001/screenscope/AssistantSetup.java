package io.github.l0stbyte001.screenscope;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.service.voice.VoiceInteractionService;
import android.widget.Toast;

final class AssistantSetup {
    private AssistantSetup() {}
    static boolean active(Context c) {
        try {
            return VoiceInteractionService.isActiveService(c,new ComponentName(c,ScopeAssistant.class));
        } catch(SecurityException unavailable) { return false; }
    }
    static void open(Activity activity) {
        for(String action:new String[]{Settings.ACTION_VOICE_INPUT_SETTINGS,Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS}) {
            try { activity.startActivity(new Intent(action)); return; }
            catch(ActivityNotFoundException ignored) {}
        }
        Toast.makeText(activity,"Open Android Settings → Default apps → Digital assistant app.",Toast.LENGTH_LONG).show();
    }
}
