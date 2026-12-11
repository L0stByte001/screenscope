package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.content.res.ColorStateList;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import java.util.Locale;
import java.util.Set;

final class ReadAloudPanel extends LinearLayout {
    private static final int SCALE=1000, CHUNK=220, ACCENT=0xff315db3;
    private static final float[] RATES={.75f,1f,1.25f,1.5f,2f};
    private static final String[] RATE_LABELS={"0.75×","1×","1.25×","1.5×","2×"};
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final TextView message;
    private final Button play,speed;
    private final SeekBar timeline;
    private TextToSpeech engine;
    private LanguageIdentifier identifier;
    private Locale language;
    private String text="", currentId="";
    private int request, utterance, cursor, rate=1;
    private boolean engineReady, ready, playing, dragging;
    private final Runnable timeout=() -> { if(!ready && getVisibility()==VISIBLE) fail("Could not start an offline voice."); };

    ReadAloudPanel(Context context) {
        super(new android.view.ContextThemeWrapper(context,R.style.ScopeResultsTheme));
        Context c=getContext();
        setOrientation(VERTICAL);
        setPadding(dp(9),dp(4),dp(9),dp(4));
        setBackground(GlassUi.panel(c,0xfffcfcfe,0,24));
        setElevation(dp(4));
        setClickable(true);
        var header=new LinearLayout(c);
        header.setGravity(Gravity.CENTER_VERTICAL);
        message=new TextView(c);
        message.setTextColor(GlassUi.INK);
        message.setTextSize(13);
        message.setPadding(dp(7),0,0,0);
        message.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(message,new LayoutParams(0,-2,1));
        var close=GlassUi.pillAction(c,"Close");
        close.setOnClickListener(v -> close());
        header.addView(close,new LayoutParams(-2,dp(44)));
        addView(header,new LayoutParams(-1,-2));

        var controls=new LinearLayout(c);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        play=GlassUi.pillAction(c,"Play");
        play.setOnClickListener(v -> {
            if(playing) pause();
            else if(ready) {
                if(cursor>=text.length()) cursor=0;
                playing=true;
                speakFromCursor();
            }
        });
        controls.addView(play,new LayoutParams(-2,dp(48)));
        timeline=new SeekBar(c);
        timeline.setContentDescription("Reading progress");
        timeline.setMax(SCALE);
        timeline.setKeyProgressIncrement(50);
        timeline.setThumbTintList(ColorStateList.valueOf(ACCENT));
        timeline.setProgressTintList(ColorStateList.valueOf(ACCENT));
        timeline.setProgressBackgroundTintList(ColorStateList.valueOf(0xffcbd3e3));
        controls.addView(timeline,new LayoutParams(0,dp(48),1));
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { dragging=true; }
            @Override public void onStopTrackingTouch(SeekBar bar) { dragging=false; seek(bar.getProgress()); }
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                if(user && !dragging) seek(progress);
            }
        });
        speed=GlassUi.pillAction(c,RATE_LABELS[rate]);
        speed.setContentDescription("Reading speed: "+RATE_LABELS[rate]);
        speed.setOnClickListener(v -> {
            var menu=new PopupMenu(c,speed);
            for(int i=0;i<RATES.length;i++) menu.getMenu().add(0,i,i,RATE_LABELS[i]);
            menu.getMenu().setGroupCheckable(0,true,true);
            menu.getMenu().findItem(rate).setChecked(true);
            menu.setOnMenuItemClickListener(item -> {
                rate=item.getItemId();
                speed.setText(RATE_LABELS[rate]);
                speed.setContentDescription("Reading speed: "+RATE_LABELS[rate]);
                if(playing) speakFromCursor();
                return true;
            });
            menu.show();
        });
        controls.addView(speed,new LayoutParams(-2,dp(48)));
        addView(controls,new LayoutParams(-1,-2));
        setVisibility(GONE);
    }

    void open(String source) {
        close();
        text=source.strip();
        if(text.isEmpty()) return;
        setVisibility(VISIBLE);
        update("Preparing offline voice…");
        int token=request;
        ui.postDelayed(timeout,12000);
        try {
            identifier=LanguageIdentification.getClient();
            String sample=text.substring(0,SpeechPlan.chunkEnd(text,0,1200));
            identifier.identifyLanguage(sample)
                .addOnSuccessListener(tag -> {
                    if(token!=request) return;
                    Locale known=Locale.forLanguageTag(tag);
                    language=known.getLanguage().isEmpty() || "und".equals(tag)?Locale.getDefault():known;
                    maybeStart();
                }).addOnFailureListener(error -> {
                    if(token!=request) return;
                    language=Locale.getDefault();
                    maybeStart();
                });
        } catch(RuntimeException unavailable) {
            language=Locale.getDefault();
        }
        try {
            engine=new TextToSpeech(getContext().getApplicationContext(),result -> ui.post(() -> {
                if(token!=request) return;
                if(result!=TextToSpeech.SUCCESS) {
                    fail("No text-to-speech engine. Install one with an offline voice in Android settings.");
                    return;
                }
                engineReady=true;
                maybeStart();
            }));
        } catch(RuntimeException unavailable) {
            fail("Could not open the Android text-to-speech engine.");
        }
    }

    private void maybeStart() {
        if(!engineReady || language==null || engine==null || ready) return;
        ui.removeCallbacks(timeout);
        if(identifier!=null) { identifier.close(); identifier=null; }
        try {
            Voice voice=localVoice(engine.getVoices(),language);
            if(voice==null || engine.setVoice(voice)!=TextToSpeech.SUCCESS) {
                fail("No offline voice for "+language.getDisplayLanguage(Locale.ENGLISH)+". Add one in Android text-to-speech settings.");
                return;
            }
            engine.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onError(String id) { ui.post(() -> {
                    if(valid(id)) fail("Could not play this offline voice. Check Android text-to-speech settings.");
                }); }
                @Override public void onDone(String id) { ui.post(() -> {
                    if(!valid(id)) return;
                    cursor=partEnd;
                    speakFromCursor();
                }); }
                @Override public void onRangeStart(String id,int start,int end,int frame) { ui.post(() -> {
                    if(!valid(id) || start<0 || start>=partEnd-partStart) return;
                    cursor=Math.max(cursor,partStart+start);
                    showProgress();
                }); }
            });
            ready=true;
            playing=true;
            speakFromCursor();
        } catch(RuntimeException unavailable) {
            fail("Could not prepare an offline voice.");
        }
    }

    private static Voice localVoice(Set<Voice> voices,Locale language) {
        if(voices==null) return null;
        Voice best=null;
        int score=Integer.MIN_VALUE;
        for(Voice candidate:voices) {
            if(candidate==null || candidate.isNetworkConnectionRequired()
                || !candidate.getLocale().getLanguage().equals(language.getLanguage())
                || (candidate.getFeatures()!=null && candidate.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) continue;
            int n=(candidate.getLocale().equals(language)?1000:0)+candidate.getQuality()-candidate.getLatency()/4;
            if(n>score) { best=candidate; score=n; }
        }
        return best;
    }

    private int partStart,partEnd;
    private void speakFromCursor() {
        if(!ready || engine==null) return;
        cursor=SpeechPlan.skipSpace(text,cursor);
        if(cursor>=text.length()) {
            playing=false;
            stopUtterance();
            update("Finished");
            return;
        }
        partStart=cursor;
        partEnd=SpeechPlan.chunkEnd(text,cursor,Math.min(CHUNK,TextToSpeech.getMaxSpeechInputLength()));
        currentId="read-"+request+"-"+(++utterance);
        try {
            engine.setSpeechRate(RATES[rate]);
            if(engine.speak(text.substring(partStart,partEnd),TextToSpeech.QUEUE_FLUSH,null,currentId)!=TextToSpeech.SUCCESS) {
                fail("Could not play this offline voice.");
                return;
            }
            update("Reading aloud");
        } catch(RuntimeException error) {
            fail("Could not play this offline voice.");
        }
    }

    private void pause() {
        playing=false;
        stopUtterance();
        update("Paused");
    }

    private void seek(int progress) {
        if(!ready) return;
        cursor=SpeechPlan.seek(text,progress,SCALE);
        if(playing) speakFromCursor();
        else update(cursor>=text.length()?"Finished":"Paused");
    }

    private boolean valid(String id) { return playing && !currentId.isEmpty() && currentId.equals(id); }

    private void showProgress() {
        if(!dragging) timeline.setProgress(SpeechPlan.progress(cursor,text.length(),SCALE));
    }

    private void update(String label) {
        message.setText(label);
        play.setText(playing?"Pause":"Play");
        play.setEnabled(ready);
        speed.setEnabled(ready);
        timeline.setEnabled(ready);
        showProgress();
    }

    private void stopUtterance() {
        currentId="";
        if(engine!=null) engine.stop();
    }

    private void release() {
        request++;
        playing=false; ready=false; engineReady=false; dragging=false;
        cursor=0; text=""; language=null;
        ui.removeCallbacks(timeout);
        if(identifier!=null) { identifier.close(); identifier=null; }
        stopUtterance();
        if(engine!=null) { engine.shutdown(); engine=null; }
    }

    private void fail(String error) { release(); update(error); }
    void close() {
        release();
        setVisibility(GONE);
    }

    private int dp(int value) { return MaterialUi.dp(getContext(),value); }
}
