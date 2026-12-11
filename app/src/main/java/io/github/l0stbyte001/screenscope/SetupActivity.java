package io.github.l0stbyte001.screenscope;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class SetupActivity extends Activity {
    private TextView state;
    private MaterialButton engineButton, translationButton, libreButton;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        boolean night=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        int blue=night?0xffcadfff:0xff183c70, violet=night?0xffe6d6ff:0xff4a2870;
        LinearLayout panel=MaterialUi.page(this);
        panel.setPadding(dp(20),dp(26),dp(20),dp(16));

        var title=new LinearLayout(this);
        title.setGravity(Gravity.CENTER_VERTICAL);
        var icon=new ImageView(this);
        icon.setImageResource(io.github.l0stbyte001.screenscope.R.drawable.ic_scope);
        icon.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        title.addView(icon,new LinearLayout.LayoutParams(dp(54),dp(54)));
        var name=MaterialUi.text(this,"ScreenScope",30,R.attr.colorOnSurface);
        var titleLabel=new LinearLayout.LayoutParams(-1,-2);
        titleLabel.leftMargin=dp(12);
        title.addView(name,titleLabel);
        var titleParams=new LinearLayout.LayoutParams(-1,-2);
        titleParams.bottomMargin=dp(16);
        panel.addView(title,titleParams);

        var assistant=section(panel,"Assistant",night?0xff1d2c44:0xffeaf2ff,blue);
        state=MaterialUi.text(this,"",14,R.attr.colorOnSurface);
        state.setPadding(dp(4),dp(2),dp(4),dp(4));
        assistant.addView(state);
        var android=row(assistant,"Default assistant",blue);
        android.setOnClickListener(v -> AssistantSetup.open(this));

        int teal=night?0xffb7e5df:0xff135653;
        var translation=section(panel,"Translation",night?0xff173633:0xffe6f5f2,teal);
        translationButton=row(translation,"",teal);
        translationButton.setOnClickListener(v -> pickTranslation());
        libreButton=row(translation,"LibreTranslate server",teal);
        libreButton.setOnClickListener(v -> configureLibre());
        showTranslation();

        var search=section(panel,"Search",night?0xff302342:0xfff4edff,violet);
        engineButton=row(search,"",violet);
        engineButton.setOnClickListener(v -> pickEngine());
        showEngine();

        int amber=night?0xffffdeaa:0xff70460d;
        var speech=section(panel,"Read aloud",night?0xff3d2c19:0xfffff1db,amber);
        var tts=row(speech,"Android text-to-speech settings",amber);
        tts.setOnClickListener(v -> openSpeechSettings());

        String version="";
        try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch(android.content.pm.PackageManager.NameNotFoundException ignored) {}
        var versionRow=MaterialUi.text(this,"Version "+version,14,R.attr.colorOnSurfaceVariant);
        versionRow.setPadding(dp(4),dp(7),dp(4),dp(12));
        panel.addView(versionRow);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        state.setText(AssistantSetup.active(this)?"ScreenScope is active":"ScreenScope is not active");
        showEngine();
    }

    private void openSpeechSettings() {
        // AOSP Settings exposes this screen through its own action rather than a public SDK constant.
        try {
            startActivity(new Intent("com.android.settings.TTS_SETTINGS").setPackage("com.android.settings"));
            return;
        } catch(ActivityNotFoundException | SecurityException unavailable) {
            // Some variants offer only their main accessibility screen.
        }
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this,"Look for Text-to-speech output.",Toast.LENGTH_LONG).show();
        } catch(ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this,"Open Android Settings and search for Text-to-speech output.",Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout section(LinearLayout parent,String name,int surface,int accent) {
        var card=new MaterialCardView(this);
        card.setRadius(dp(24));
        card.setCardBackgroundColor(surface);
        card.setStrokeWidth(0);
        card.setCardElevation(0f);
        var cardParams=new LinearLayout.LayoutParams(-1,-2);
        cardParams.bottomMargin=dp(12);
        parent.addView(card,cardParams);
        var content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16),dp(14),dp(16),dp(12));
        card.addView(content,new MaterialCardView.LayoutParams(-1,-2));
        var title=MaterialUi.text(this,name,20,R.attr.colorOnSurface);
        title.setTextColor(accent);
        title.setPadding(dp(4),0,0,dp(5));
        content.addView(title);
        return content;
    }

    private MaterialButton row(LinearLayout content,String title,int ink) {
        var button=MaterialUi.button(this,title,false);
        button.setTextColor(ink);
        button.setMinHeight(dp(52));
        button.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        content.addView(button,new LinearLayout.LayoutParams(-1,-2));
        return button;
    }

    private void showEngine() { engineButton.setText("Text search engine · "+SearchPreferences.engine(this).label); }
    private void pickEngine() {
        SearchEngine[] engines=SearchEngine.values();
        String[] names=new String[engines.length];
        for(int i=0;i<names.length;i++) names[i]=engines[i].label;
        new MaterialAlertDialogBuilder(this).setTitle("Text search engine")
            .setSingleChoiceItems(names,SearchPreferences.engine(this).ordinal(),(dialog,index) -> {
                SearchPreferences.setEngine(this,engines[index]);
                showEngine();
                dialog.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }
    private void showTranslation() {
        var config=TranslationPreferences.get(this);
        translationButton.setText(config.libre()?"Engine · LibreTranslate":"Engine · Google Translate (on-device)");
        libreButton.setVisibility(config.libre()?android.view.View.VISIBLE:android.view.View.GONE);
    }

    private void pickTranslation() {
        var config=TranslationPreferences.get(this);
        new MaterialAlertDialogBuilder(this).setTitle("Translation engine")
            .setSingleChoiceItems(new String[]{"Google Translate (on-device)","LibreTranslate"},config.libre()?1:0,(dialog,index) -> {
                dialog.dismiss();
                if(index==0) { TranslationPreferences.selectGoogle(this); showTranslation(); }
                else configureLibre();
            }).setNegativeButton("Cancel",null).show();
    }

    private void configureLibre() {
        var config=TranslationPreferences.get(this);
        var content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22),dp(4),dp(22),0);
        var notice=MaterialUi.text(this,"Translate mode sends recognized text, not the screenshot, to this server.",14,
            R.attr.colorOnSurfaceVariant);
        content.addView(notice);
        var server=new android.widget.EditText(this);
        server.setSingleLine(true); server.setHint("HTTPS server URL");
        server.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        server.setText(config.server());
        content.addView(server);
        var apiKey=new android.widget.EditText(this);
        apiKey.setSingleLine(true); apiKey.setHint("API key (optional)");
        apiKey.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        apiKey.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        apiKey.setText(config.apiKey());
        content.addView(apiKey);
        var dialog=new MaterialAlertDialogBuilder(this).setTitle("LibreTranslate server")
            .setView(content).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        dialog.show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String base=LibreEndpoint.server(server.getText().toString());
                TranslationPreferences.selectLibre(this,base,apiKey.getText().toString().strip());
                showTranslation();
                dialog.dismiss();
            } catch(IllegalArgumentException invalid) { server.setError("Enter a valid HTTPS server URL."); }
        });
    }
    private int dp(int size) { return MaterialUi.dp(this,size); }
}
