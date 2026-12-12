package io.github.l0stbyte001.screenscope;

import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.app.Activity;
import androidx.appcompat.app.AlertDialog;

import android.view.View;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import android.view.ContextThemeWrapper;
import com.google.android.material.R;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.*;
import java.io.*;
import java.util.*;

final class ScopeUi {
    private static final int TEXT=0, TRANSLATE=1, SEARCH=2, QR=3, SECTION_GAP_DP=14;
    private static final int MENU_FIND=1, MENU_LISTEN=2;
    private static final String NO_SCREEN="Android did not provide a screenshot. Allow Use screen and app data in assistant settings. Protected screens cannot be captured.";
    private final Activity host;
    private final Context context;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Bitmap pending;
    private SelectionView preview;
    private TextView status, infoText;
    private ScrollView info;
    private FrameLayout root;
    private LinearLayout top, bottom, actions, languageRow, qrSources;
    private android.graphics.Insets safe=android.graphics.Insets.NONE;
    private ModeCarousel carousel;
    private SearchResultsSheet resultsSheet;
    private AlertDialog confirmation;
    private HorizontalScrollView actionScroll;
    private Button copyAll;
    private FrameLayout.LayoutParams copyAllPosition;
    private ScopeIconButton textMenu;
    private PopupMenu textPopup;
    private View statusBackdrop;
    private ScopeIconButton camera, gallery;
    private boolean hudInkScheduled;
    private LinearLayout selectionActions;
    private ReadAloudPanel readAloud;
    private LinearLayout findRow;
    private TextInputEditText findEdit;
    private TextView findCount;
    private boolean findOpen, findKeyboardRequested;
    private List<TextIntel.Action> textHits=List.of();
    private Button from, to;
    private ScopeIconButton languageSwap;
    private OverlayPalette languagePalette;
    private LanguagePicker languagePicker;
    private final Map<View,Integer> languageHidden=new IdentityHashMap<>();
    private int keyboardInset;
    private final List<Language> googleLanguages=languageOptions();
    private List<Language> languages=googleLanguages;
    private TranslationPreferences.Config translationConfig;
    private LibreTranslate.Catalog libreCatalog;
    private java.util.concurrent.Future<?> libreWork;
    private record Language(String tag,String name) {}
    private String sourceTag="", targetTag="it", detected="";
    private TextRecognizer recognizer;
    private LanguageIdentifier identifier;
    private Translator translator;
    private QrJob qrJob;
    private QrPayload qrPayload;
    private int mode=TEXT, generation, translationRequest;
    private boolean active, selectionWasSet, rawVisible;
    private String extracted="", translated="";
    private List<SelectionView.Block> translationBlocks=List.of();
    private final Runnable noCapture=() -> {
        if(active && pending==null && status!=null) {
            root.setBackgroundColor(0xff101010);
            setStatus(mode==QR?"Take a photo or choose an image.":NO_SCREEN);
        }
    };

    ScopeUi(Activity host) {
        this.host=host;
        this.context=host;
    }

    View create() {
        fullScreen();
        active=true;
        View content=createContentView();
        ui.postDelayed(noCapture,1200);
        return content;
    }

    void showScreenshot(Bitmap screenshot) {
        if(!active) return;
        ui.removeCallbacks(noCapture);
        pending=screenshot;
        root.setBackgroundColor(0xff101010);
        setPreviewScreen(pending,null);
        if(screenshot!=null) preview.playIntroScan();
        analyze();
    }

    boolean back() {
        if(confirmation!=null) dismissConfirmation();
        else if(languagePicker!=null) closeLanguagePicker();
        else if(resultsSheet!=null) resultsSheet.back();
        else if(findOpen) setFindOpen(false);
        else return false;
        return true;
    }

    void dispose() {
        setFindOpen(false);
        if(textPopup!=null) textPopup.dismiss();
        closeResultsSheet();
        closeLanguagePicker();
        active=false; pending=null; generation++; ui.removeCallbacks(noCapture);
        stopWork();
        if(identifier!=null) { identifier.close(); identifier=null; }
        if(recognizer!=null) { recognizer.close(); recognizer=null; }
        if(preview!=null) setPreviewScreen(null,null);
        clearContent();
    }

    private void stopWork() {
        if(readAloud!=null) readAloud.close();
        translationRequest++;
        cancelLibreWork();
        if(translator!=null) { translator.close(); translator=null; }
        if(qrJob!=null) { qrJob.cancel(); qrJob=null; }
    }
    private void clearContent() {
        extracted=""; translated=""; detected=""; textHits=List.of();
        translationBlocks=List.of(); qrPayload=null; rawVisible=false; selectionWasSet=false;
        dismissConfirmation();
        dismissInfo();
    }

    private void fullScreen() {
        var window=host.getWindow();
        var attrs=window.getAttributes();
        attrs.setFitInsetsTypes(0);
        attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        window.setAttributes(attrs);
        window.setLayout(-1,-1);
        window.setDecorFitsSystemWindows(false);
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setNavigationBarContrastEnforced(false);
        var controller=window.getInsetsController();
        if(controller!=null) {
            controller.show(WindowInsets.Type.statusBars());
            controller.setSystemBarsAppearance(0,android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                | android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        }
    }

    private View createContentView() {
        root=new FrameLayout(context) {
            @Override public void onWindowFocusChanged(boolean focused) {
                super.onWindowFocusChanged(focused);
                if(focused && findKeyboardRequested) post(ScopeUi.this::showFindKeyboardIfReady);
            }
        };
        // Keep the underlying app visible until the assistant provides its screenshot.
        root.setBackgroundColor(Color.TRANSPARENT);
        preview=new SelectionView(context,this::analyze,this::textSelectionChanged,this::syncCropToolbar,
            () -> setFindOpen(false));
        root.addView(preview,new FrameLayout.LayoutParams(-1,-1));

        top=new LinearLayout(context);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        TextView title=label("ScreenScope",17,R.attr.colorOnSurface);
        title.setTextColor(0xbfffffff);
        title.setShadowLayer(dp(4),0,dp(1),0xdd111111);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        title.setIncludeFontPadding(false);
        title.setPadding(dp(6),0,dp(6),0);
        FrameLayout heading=new FrameLayout(context);
        // Keep the action row where it was while pinning the title to the safe top edge.
        heading.setMinimumHeight(dp(44)+dp(5));
        heading.addView(title,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        FrameLayout headingActions=new FrameLayout(context);
        heading.addView(headingActions,new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM));
        copyAll=GlassUi.pillAction(context,"Copy all");
        copyAll.setVisibility(View.GONE);
        copyAll.setOnClickListener(v -> copy(wholeText(),false));
        copyAllPosition=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        headingActions.addView(copyAll,copyAllPosition);
        textMenu=new ScopeIconButton(context,io.github.l0stbyte001.screenscope.R.drawable.ic_scope_overflow,"Text options",23);
        textMenu.setDarkCircle();
        textMenu.setOnClickListener(v -> showTextMenu());
        textMenu.setVisibility(View.GONE);
        headingActions.addView(textMenu,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.RIGHT|Gravity.CENTER_VERTICAL));
        top.addView(heading,new LinearLayout.LayoutParams(-1,-2));

        languageRow=new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                if(MeasureSpec.getMode(widthSpec)==MeasureSpec.AT_MOST) {
                    int width=Math.min(dp(320),MeasureSpec.getSize(widthSpec));
                    widthSpec=MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY);
                }
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        languageRow.setGravity(Gravity.CENTER_VERTICAL);
        languageRow.setPadding(dp(6),dp(6),dp(6),dp(6));
        languageRow.setBaselineAligned(false);
        LinearLayout.LayoutParams languageLp=new LinearLayout.LayoutParams(-2,-2);
        languageLp.topMargin=dp(SECTION_GAP_DP);
        top.addView(languageRow,languageLp);
        languageRow.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> refreshLanguagePalette());
        setupLanguages();

        actionScroll=new HorizontalScrollView(context);
        actionScroll.setHorizontalScrollBarEnabled(true);
        actionScroll.setHorizontalFadingEdgeEnabled(true);
        actionScroll.setFadingEdgeLength(dp(14));
        actionScroll.setFillViewport(true);
        actionScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        actionScroll.setOnScrollChangeListener((v,x,y,oldX,oldY) -> scheduleHudInk());
        actions=new LinearLayout(context);
        actions.setGravity(Gravity.CENTER);
        actionScroll.addView(actions,new HorizontalScrollView.LayoutParams(-2,-2));
        top.addView(actionScroll,new LinearLayout.LayoutParams(-1,-2));
        createFindRow();

        bottom=new LinearLayout(context);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        qrSources=row(bottom);
        LinearLayout.LayoutParams qrLp=(LinearLayout.LayoutParams)qrSources.getLayoutParams();
        qrLp.setMargins(dp(12),0,dp(12),dp(20));
        qrSources.setLayoutParams(qrLp);
        int size=dp(58);
        camera=new ScopeIconButton(context,io.github.l0stbyte001.screenscope.R.drawable.ic_mode_camera,"Camera",32);
        camera.setDarkCircle();
        camera.setOnClickListener(v -> openQrSource(QrSourceActivity.CAMERA));
        qrSources.addView(camera,new LinearLayout.LayoutParams(size,size));
        qrSources.addView(new Space(context),new LinearLayout.LayoutParams(0,1,1));
        gallery=new ScopeIconButton(context,io.github.l0stbyte001.screenscope.R.drawable.ic_mode_gallery,"Gallery",32);
        gallery.setDarkCircle();
        gallery.setOnClickListener(v -> openQrSource(QrSourceActivity.GALLERY));
        qrSources.addView(gallery,new LinearLayout.LayoutParams(size,size));
        selectionActions=new LinearLayout(context);
        selectionActions.setGravity(Gravity.CENTER_VERTICAL);
        selectionActions.setBackground(GlassUi.panel(context,0xfffcfcfe,0,24));
        selectionActions.setElevation(dp(4));
        Button copyHere=GlassUi.pillAction(context,"Copy");
        copyHere.setOnClickListener(v -> copy(activeText(),false));
        selectionActions.addView(copyHere,new LinearLayout.LayoutParams(-2,dp(48)));
        root.addView(selectionActions,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
        selectionActions.setVisibility(View.GONE);

        readAloud=new ReadAloudPanel(context);
        var playerLp=new LinearLayout.LayoutParams(-1,-2);
        playerLp.setMargins(0,0,0,dp(10));
        bottom.addView(readAloud,playerLp);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> { syncCropToolbar(); refreshModePalette(); refreshLanguagePalette(); });
        top.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> { syncCropToolbar(); refreshLanguagePalette(); });
        bottom.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> { syncCropToolbar(); refreshModePalette(); });

        status=label("",13,R.attr.colorOnSurface);
        status.setTextColor(GlassUi.PAPER);
        status.setBackground(GlassUi.glass(context,19));
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(13),dp(6),dp(13),dp(6));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(-2,-2);
        statusLp.setMargins(0,dp(4),0,dp(8));
        bottom.addView(status,0,statusLp);
        setStatus("");

        info=new ScrollView(context);
        info.setBackground(GlassUi.glass(context,23));
        info.setClipToOutline(true);
        infoText=label("",15,R.attr.colorOnSurface);
        infoText.setTextColor(GlassUi.PAPER);
        infoText.setPadding(dp(18),dp(16),dp(18),dp(16));
        info.addView(infoText);
        info.setVisibility(View.GONE);
        info.setClickable(true);
        FrameLayout.LayoutParams card=new FrameLayout.LayoutParams(-1,dp(170),Gravity.CENTER);
        card.setMargins(dp(24),0,dp(24),0);
        root.addView(info,1,card);

        statusBackdrop=new View(context);
        statusBackdrop.setBackgroundColor(0xff101010);
        statusBackdrop.setElevation(dp(32));
        statusBackdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(statusBackdrop,new FrameLayout.LayoutParams(-1,0,Gravity.TOP));
        root.getViewTreeObserver().addOnGlobalLayoutListener(this::scheduleHudInk);
        root.setOnApplyWindowInsetsListener((view,insets) -> {
            safe=insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            keyboardInset=insets.getInsets(WindowInsets.Type.ime()).bottom;
            updateSafeAreas();
            return insets;
        });
        updateSafeAreas();
        setupCarousel();
        setPreviewScreen(pending,null);
        refreshActions();
        return root;
    }

    private void createFindRow() {
        findRow=new LinearLayout(context);
        findRow.setOrientation(LinearLayout.VERTICAL);
        findRow.setPadding(dp(14),dp(7),dp(14),dp(8));
        findRow.setBackground(GlassUi.glass(context,23));
        var input=new TextInputLayout(context);
        input.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_NONE);
        input.setHint("Find on screen");
        input.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        input.setEndIconTintList(android.content.res.ColorStateList.valueOf(GlassUi.PAPER));
        input.setHintTextColor(android.content.res.ColorStateList.valueOf(0xffdddddd));
        input.setDefaultHintTextColor(android.content.res.ColorStateList.valueOf(0xffdddddd));
        findEdit=new TextInputEditText(input.getContext());
        findEdit.setBackground(null);
        findEdit.setTextColor(GlassUi.PAPER);
        findEdit.setHintTextColor(0xffdddddd);
        findEdit.setPadding(dp(4),dp(12),dp(34),dp(10));
        findEdit.setSingleLine(true);
        findEdit.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        findEdit.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        findEdit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        findEdit.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        input.addView(findEdit,new LinearLayout.LayoutParams(-1,-2));
        findRow.addView(input,new LinearLayout.LayoutParams(-1,-2));
        findCount=label("",13,R.attr.colorOnSurface);
        findCount.setTextColor(GlassUi.PAPER);
        findCount.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        findCount.setPadding(dp(4),dp(4),dp(4),dp(2));
        findRow.addView(findCount,new LinearLayout.LayoutParams(-1,-2));
        findRow.setVisibility(View.GONE);
        var findRowParams=new LinearLayout.LayoutParams(-1,-2);
        findRowParams.topMargin=dp(10);
        top.addView(findRow,findRowParams);
        findEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) { updateFind(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        findEdit.setOnEditorActionListener((view,action,event) -> {
            if(action!=EditorInfo.IME_ACTION_DONE) return false;
            findKeyboardRequested=false;
            hideFindKeyboard();
            findEdit.clearFocus();
            return true;
        });
    }

    private void showTextMenu() {
        if(!active || mode!=TEXT || textMenu==null) return;
        if(textPopup!=null) textPopup.dismiss();
        var menu=new PopupMenu(context,textMenu,Gravity.END);
        textPopup=menu;
        menu.setForceShowIcon(true);
        var tint=android.content.res.ColorStateList.valueOf(MaterialUi.color(context,R.attr.colorOnSurface));
        menu.getMenu().add(0,MENU_FIND,0,"Find on screen")
            .setIcon(io.github.l0stbyte001.screenscope.R.drawable.ic_mode_search)
            .setIconTintList(tint)
            .setEnabled(preview.hasOcrLines() || findOpen);
        menu.getMenu().add(0,MENU_LISTEN,1,"Listen")
            .setIcon(io.github.l0stbyte001.screenscope.R.drawable.ic_listen)
            .setIconTintList(tint)
            .setEnabled(!extracted.isBlank());
        menu.setOnMenuItemClickListener(item -> {
            int id=item.getItemId();
            if(id!=MENU_FIND && id!=MENU_LISTEN) return false;
            // Menu actions run after dismissal; the popup must release the input window.
            menu.setOnDismissListener(closed -> {
                if(textPopup!=closed) return;
                textPopup=null;
                int session=generation;
                root.post(() -> {
                    if(!active || mode!=TEXT || session!=generation) return;
                    if(id==MENU_FIND) setFindOpen(true);
                    else listen();
                });
            });
            return true;
        });
        menu.setOnDismissListener(closed -> { if(textPopup==closed) textPopup=null; });
        menu.show();
    }

    private void setFindOpen(boolean open) {
        if(findEdit==null || findRow==null) return;
        if(!open) {
            if(!findOpen) return;
            findOpen=false;
            findKeyboardRequested=false;
            hideFindKeyboard();
            findEdit.clearFocus();
            findRow.setVisibility(View.GONE);
            findEdit.setText("");
            return;
        }
        findOpen=true;
        findKeyboardRequested=true;
        prepareOverlayKeyboard(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED);
        findRow.setVisibility(View.VISIBLE);
        updateFind();
        findEdit.requestFocus();
        findEdit.post(this::showFindKeyboardIfReady);
    }

    private void showFindKeyboardIfReady() {
        if(!findKeyboardRequested || !findOpen || !active || mode!=TEXT
            || !findEdit.isShown() || !findEdit.hasWindowFocus()) return;
        if(!findEdit.hasFocus() && !findEdit.requestFocus()) return;
        var controller=findEdit.getWindowInsetsController();
        if(controller!=null) {
            findKeyboardRequested=false;
            controller.show(WindowInsets.Type.ime());
        } else {
            var input=context.getSystemService(InputMethodManager.class);
            if(input!=null && input.showSoftInput(findEdit,InputMethodManager.SHOW_IMPLICIT))
                findKeyboardRequested=false;
        }
    }

    private void hideFindKeyboard() {
        if(findEdit==null) return;
        var controller=findEdit.getWindowInsetsController();
        if(controller!=null) controller.hide(WindowInsets.Type.ime());
    }

    private void updateFind() {
        if(findEdit==null || preview==null) return;
        String query=findOpen && findEdit.getText()!=null?findEdit.getText().toString():"";
        int count=preview.updateFind(query);
        findCount.setText(query.isBlank()?"":count==1?"1 match":count+" matches");
        findCount.setVisibility(query.isBlank()?View.GONE:View.VISIBLE);
    }

    private void updateSafeAreas() {
        if(statusBackdrop!=null && statusBackdrop.getLayoutParams().height!=safe.top) {
            var params=statusBackdrop.getLayoutParams(); params.height=safe.top; statusBackdrop.setLayoutParams(params);
        }
        top.setPadding(dp(14)+safe.left,safe.top,dp(14)+safe.right,0);
        bottom.setPadding(dp(14)+safe.left,0,dp(14)+safe.right,dp(34)+safe.bottom);
        if(resultsSheet!=null) resultsSheet.setSafe(safe);
        if(languagePicker!=null) languagePicker.setSafe(safe,keyboardInset);
        syncCropToolbar();
    }

    private void syncCropToolbar() {
        if(selectionActions==null || copyAll==null || preview==null || info==null || root==null) return;
        CropBox crop=preview.cropBoxForActions();
        boolean canCopy=(mode==TEXT || mode==TRANSLATE) && !wholeText().isEmpty();
        boolean canShow=active && languagePicker==null && resultsSheet==null && info.getVisibility()!=View.VISIBLE;
        // The header can lay out its own actions, even before the screenshot arrives.
        updateVisibility(textMenu,canShow && mode==TEXT);
        CropBox selected=canCopy && selectionWasSet ? preview.selectedVisualLine() : null;
        boolean contextual=canShow && root.getWidth()>0 && canCopy && (selected!=null || crop!=null);
        int copyGap=mode==TEXT?dp(50):0;
        if(copyAllPosition.rightMargin!=copyGap) {
            copyAllPosition.rightMargin=copyGap;
            copyAll.setLayoutParams(copyAllPosition);
        }
        updateVisibility(copyAll,canShow && canCopy && selectionWasSet);
        updateVisibility(selectionActions,contextual);
        scheduleHudInk();
        if(!contextual) return;

        float left=dp(8)+safe.left, right=root.getWidth()-safe.right-dp(8);
        float yTop=Math.max(safe.top+dp(4),top.getBottom()+dp(3));
        float yBottom=(bottom.getTop()>yTop?bottom.getTop():root.getHeight()-safe.bottom)-dp(4);
        CropBox bounds=new CropBox(left,yTop,right,Math.max(yTop,yBottom));
        positionSelectionToolbar(selected!=null?selected:crop,bounds,selected!=null);
    }

    private void listen() {
        if(!active || mode!=TEXT || readAloud==null) return;
        String snapshot=SpeechPlan.readingText(preview.selectedText(),extracted);
        if(!snapshot.isBlank()) readAloud.open(snapshot);
    }

    private static void updateVisibility(View v,boolean visible) {
        int wanted=visible?View.VISIBLE:View.GONE;
        if(v.getVisibility()!=wanted) v.setVisibility(wanted);
    }

    private void positionSelectionToolbar(CropBox anchor,CropBox bounds,boolean textLine) {
        selectionActions.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0,(int)bounds.width()),View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        float width=selectionActions.getMeasuredWidth(),height=selectionActions.getMeasuredHeight(),gap=dp(4);
        CropBox.Anchor position=textLine?anchor.anchorSelectedLine(bounds,width,height,gap)
            :anchor.anchorActions(bounds,width,height,gap);
        selectionActions.setTranslationX(position.x());
        selectionActions.setTranslationY(position.y());
    }

    private void scheduleHudInk() {
        if(root==null || hudInkScheduled) return;
        hudInkScheduled=true;
        root.postOnAnimation(() -> {
            hudInkScheduled=false;
            if(root==null || preview==null || !root.isLaidOut()) return;
            applyHudInk(copyAll,null);
            applyHudInk(camera,null);
            applyHudInk(gallery,null);
            if(actionScroll!=null && actions!=null && actions.isShown()) {
                var clip=new android.graphics.Rect(0,0,actionScroll.getWidth(),actionScroll.getHeight());
                root.offsetDescendantRectToMyCoords(actionScroll,clip);
                for(int i=0;i<actions.getChildCount();i++) applyHudInk(actions.getChildAt(i),clip);
            }
        });
    }

    private void applyHudInk(View view,android.graphics.Rect clip) {
        if(view==null || !view.isShown() || view.getWidth()==0 || view.getHeight()==0) return;
        if(view instanceof ScopeIconButton icon && icon.usesDarkCircle()) return;
        var bounds=new android.graphics.Rect(0,0,view.getWidth(),view.getHeight());
        root.offsetDescendantRectToMyCoords(view,bounds);
        if(clip!=null && !bounds.intersect(clip)) return;
        var palette=preview.paletteInView(bounds.left-preview.getLeft(),bounds.top-preview.getTop(),
            bounds.width(),bounds.height());
        if(view instanceof ScopeIconButton icon) icon.setIconColor(palette.ink);
        else if(view instanceof GlassUi.AdaptivePill pill) pill.setPalette(palette);
        else if(view instanceof Button button) {
            button.setTextColor(palette.ink);
            button.setShadowLayer(dp(1),0,0,palette==OverlayPalette.LIGHT?0xbfffffff:0xbf000000);
        }
    }

    private void setPreviewScreen(Bitmap bitmap,CropBox crop) {
        preview.setScreen(bitmap,crop);
        refreshModePalette();
        refreshLanguagePalette();
    }

    private void refreshModePalette() {
        if(carousel==null || preview==null || bottom==null || carousel.getWidth()==0) return;
        carousel.setPalette(preview.paletteInView(
            bottom.getLeft()+carousel.getLeft()-preview.getLeft(),
            bottom.getTop()+carousel.getTop()-preview.getTop(),
            carousel.getWidth(),carousel.getHeight()));
    }

    private void setupCarousel() {
        if(carousel!=null) bottom.removeView(carousel);
        carousel=new ModeCarousel(context,mode,index -> {
            if(index!=TEXT) setFindOpen(false);
            mode=index;
            preview.clearTextSelection();
            analyze();
        });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(58));
        carousel.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> refreshModePalette());
        bottom.addView(carousel,lp);
    }

    private void openQrSource(String source) {
        Intent intent=new Intent(context,QrSourceActivity.class).putExtra(QrSourceActivity.SOURCE,source);
        try { host.startActivity(intent); }
        catch(RuntimeException error) { setStatus("Could not open the QR source."); }
    }

    private static List<Language> languageOptions() {
        List<Language> result=new ArrayList<>();
        for(String tag:TranslateLanguage.getAllLanguages()) {
            String name=Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH);
            result.add(new Language(tag,name));
        }
        result.sort(Comparator.comparing(Language::name));
        return List.copyOf(result);
    }
    private void refreshLanguagePalette() {
        if(languageRow==null || from==null || to==null || languageSwap==null) return;
        OverlayPalette next=preview!=null && languageRow.getWidth()>0
            ?preview.paletteInView(top.getLeft()+languageRow.getLeft()-preview.getLeft(),
                top.getTop()+languageRow.getTop()-preview.getTop(),languageRow.getWidth(),languageRow.getHeight())
            :OverlayPalette.DARK;
        if(languagePalette==next) return;
        languagePalette=next;
        languageRow.setBackground(GlassUi.panel(context,next.barSurface,0,30));
        for(Button field:new Button[]{from,to}) {
            field.setTextColor(next.ink);
            field.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(next.ink));
        }
        languageSwap.setIconColor(next.ink);
        languageSwap.setSurface(0,0);
    }

    private void setupLanguages() {
        languageRow.removeAllViews();
        if(indexOf(sourceTag)<0) sourceTag="";
        if(indexOf(targetTag)<0) targetTag=indexOf("it")>=0?"it":indexOf("en")>=0?"en":languages.get(0).tag();
        List<String> options=new ArrayList<>();
        for(Language l:languages) options.add(l.name());
        List<String> sourceOptions=new ArrayList<>();
        sourceOptions.add("Auto detect"); sourceOptions.addAll(options);
        from=dropdown(languageRow,sourceOptions,"From",sourceOptions.get(indexOf(sourceTag)+1),position -> {
            sourceTag=position==0?"":languages.get(position-1).tag();
            translateCurrent();
        });
        languageSwap=new ScopeIconButton(context,io.github.l0stbyte001.screenscope.R.drawable.ic_language_direction,
            "Swap languages",21);
        languageRow.addView(languageSwap,new LinearLayout.LayoutParams(dp(48),dp(48)));
        to=dropdown(languageRow,options,"To",options.get(Math.max(0,indexOf(targetTag))),position -> {
            targetTag=languages.get(position).tag();
            translateCurrent();
        });
        languagePalette=null;
        refreshLanguagePalette();
        languageSwap.setOnClickListener(v -> {
            String oldSource=sourceTag.isEmpty()?detected:sourceTag;
            int destination=indexOf(oldSource);
            if(destination<0) { setStatus("Choose a source language or wait for detection before swapping."); return; }
            String oldTarget=targetTag;
            sourceTag=oldTarget; targetTag=oldSource;
            setLanguageLabel(from,"From",languages.get(indexOf(sourceTag)).name());
            setLanguageLabel(to,"To",languages.get(destination).name());
            translateCurrent();
        });
    }

    private void setLanguageLabel(Button view,String caption,String value) {
        view.setText(value);
        int sparkle=caption.equals("From") && value.equals("Auto detect")
            ?io.github.l0stbyte001.screenscope.R.drawable.ic_language_detect:0;
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(sparkle,0,0,0);
        view.setContentDescription(caption+": "+value);
    }

    private Button dropdown(LinearLayout parent,List<String> items,String label,String initial,java.util.function.IntConsumer chosen) {
        Button field=GlassUi.pillAction(context,"");
        field.setTextSize(15);
        field.setSingleLine(true);
        field.setEllipsize(android.text.TextUtils.TruncateAt.END);
        field.setPadding(dp(9),0,dp(9),0);
        field.setCompoundDrawablePadding(dp(4));
        parent.addView(field,new LinearLayout.LayoutParams(0,dp(48),label.equals("From")?1.18f:1f));
        setLanguageLabel(field,label,initial);
        field.setOnClickListener(v -> {
            boolean source=label.equals("From");
            int selected=source?indexOf(sourceTag)+1:Math.max(0,indexOf(targetTag));
            openLanguagePicker(source,items,selected,index -> {
                setLanguageLabel(field,label,items.get(index));
                chosen.accept(index);
            });
        });
        return field;
    }
    private void prepareOverlayKeyboard() {
        prepareOverlayKeyboard(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    private void prepareOverlayKeyboard(int visibilityState) {
        var window=host.getWindow();
        window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            | visibilityState);
    }

    private void openLanguagePicker(boolean source,List<String> items,int current,java.util.function.IntConsumer chosen) {
        if(root==null || !active || mode!=TRANSLATE) return;
        closeLanguagePicker();
        for(int i=0;i<root.getChildCount();i++) {
            View view=root.getChildAt(i);
            languageHidden.put(view,view.getImportantForAccessibility());
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        languagePicker=new LanguagePicker(context,source,items,current,this::closeLanguagePicker,this::prepareOverlayKeyboard,index -> {
            if(languagePicker==null || !active || mode!=TRANSLATE) return;
            closeLanguagePicker();
            chosen.accept(index);
        });
        languagePicker.setSafe(safe,keyboardInset);
        root.addView(languagePicker,new FrameLayout.LayoutParams(-1,-1));
        languagePicker.requestFocus();
        var controller=root.getWindowInsetsController();
        if(controller!=null) {
            int light=android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(light,light);
        }
        syncCropToolbar();
    }

    private void closeLanguagePicker() {
        if(languagePicker==null) return;
        languagePicker.hideKeyboard();
        if(root!=null) {
            root.removeView(languagePicker);
            var controller=root.getWindowInsetsController();
            if(controller!=null) controller.setSystemBarsAppearance(0,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }
        languagePicker=null;
        languageHidden.forEach(View::setImportantForAccessibility);
        languageHidden.clear();
        syncCropToolbar();
    }

    private int indexOf(String tag) {
        for(int i=0;i<languages.size();i++) if(languages.get(i).tag().equals(tag)) return i;
        return -1;
    }

    private void analyze() {
        if(!active || preview==null) return;
        int req=++generation;
        stopWork(); clearContent();
        if(mode==TRANSLATE) refreshTranslationConfig();
        preview.clearOcr();
        preview.showOcr(mode==TEXT);
        updateFind();
        if(actionScroll!=null) actionScroll.scrollTo(0,0);
        refreshActions();
        SelectionView.Crop crop=preview.selection();
        if(crop==null) { setStatus(mode==QR?"Take a photo or choose an image.":NO_SCREEN); return; }
        if(mode==QR) {
            setStatus("Scanning for a QR code locally…");
            qrJob=new QrJob(context,crop.bitmap(),(raw,error) -> {
                if(!current(req)) return;
                qrJob=null;
                if(raw==null) { setStatus(error==null?"No QR found.":error); return; }
                qrPayload=QrPayload.parse(raw);
                setStatus("QR found. Nothing has been opened.");
                showQrDetails();
                refreshActions();
            });
            qrJob.start();
            return;
        }
        setStatus("");
        if(recognizer==null) recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(InputImage.fromBitmap(crop.bitmap(),0)).addOnSuccessListener(doc -> {
            if(!current(req)) return;
            extracted=doc.getText().trim();
            if(mode==TEXT) {
                preview.setOcr(doc,crop);
                textHits=preview.indexOcrActions();
                updateFind();
            }
            if(mode==TRANSLATE) translationBlocks=SelectionView.translationBlocks(doc,crop);
            if(mode==SEARCH) setStatus("");
            else if(extracted.isEmpty()) setStatus("No text found. Circle another area.");
            else if(mode==TEXT) setStatus("");
            else translateCurrent();
            refreshActions();
        }).addOnFailureListener(error -> {
            if(current(req)) setStatus("Text recognition failed. Try another selection.");
        });
    }

    private void refreshTranslationConfig() {
        var next=TranslationPreferences.get(context);
        if(next.equals(translationConfig)) return;
        translationConfig=next;
        libreCatalog=null;
        languages=googleLanguages;
        if(languageRow!=null) setupLanguages();
    }

    private void cancelLibreWork() {
        if(libreWork!=null) { libreWork.cancel(true); libreWork=null; }
    }

    private void translateLibre(TranslationPreferences.Config config,int sel,int req,String from,String to,
                                List<SelectionView.Block> blocks) {
        var catalog=libreCatalog;
        if(catalog!=null && !catalog.supports(from,to)) {
            setStatus("This LibreTranslate server does not support that language pair.");
            return;
        }
        if(config.server().isBlank()) {
            setStatus("Set a LibreTranslate server in ScreenScope Settings.");
            return;
        }
        if(catalog!=null && from.equals(to)) {
            detected=from;
            translatedResult(sel,req,blocks,blocks.stream().map(SelectionView.Block::text).toList(),
                "Already in the selected language.");
            return;
        }
        setStatus(catalog==null?"Loading LibreTranslate languages…":"Translating with LibreTranslate…");
        libreWork=LibreTranslate.WORKER.submit(() -> {
            try {
                if(catalog==null) {
                    var loaded=LibreTranslate.catalog(config);
                    var available=loaded.names().entrySet().stream()
                        .map(e -> new Language(e.getKey(),e.getValue()))
                        .sorted(Comparator.comparing(Language::name,String.CASE_INSENSITIVE_ORDER)).toList();
                    ui.post(() -> {
                        if(!translationCurrent(sel,req)) return;
                        libreWork=null;
                        libreCatalog=loaded;
                        languages=available;
                        closeLanguagePicker();
                        setupLanguages();
                        translateCurrent();
                    });
                    return;
                }
                var answer=LibreTranslate.translate(config,from,to,blocks.stream().map(SelectionView.Block::text).toList());
                ui.post(() -> {
                    if(!translationCurrent(sel,req)) return;
                    libreWork=null;
                    detected=from.isEmpty()?answer.source():from;
                    translatedResult(sel,req,blocks,answer.texts(),"");
                });
            } catch(InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch(Exception failure) {
                ui.post(() -> {
                    if(!translationCurrent(sel,req)) return;
                    libreWork=null;
                    setStatus(failure instanceof LibreTranslate.Failure response?response.userMessage()
                        :"Could not reach LibreTranslate. Check the server URL and connection.");
                });
            }
        });
    }

    private void translateCurrent() {
        if(!active || mode!=TRANSLATE || extracted.isEmpty() || translationBlocks.isEmpty()) return;
        refreshTranslationConfig();
        cancelLibreWork();
        int sel=generation, req=++translationRequest;
        String original=extracted, a=sourceTag, b=targetTag;
        List<SelectionView.Block> blocks=translationBlocks;
        translated=""; preview.showOcr(false); selectionWasSet=false;
        if(translator!=null) { translator.close(); translator=null; }
        refreshActions(); dismissInfo();
        if(translationConfig.libre()) { translateLibre(translationConfig,sel,req,a,b,blocks); return; }
        if(!a.isEmpty()) translatePair(sel,req,a,b,blocks);
        else {
            if(identifier==null) identifier=LanguageIdentification.getClient();
            setStatus("Detecting the source language…");
            identifier.identifyLanguage(original).addOnSuccessListener(code -> {
                if(!translationCurrent(sel,req)) return;
                String tag=TranslateLanguage.fromLanguageTag(code);
                if(tag==null) setStatus("Language not detected. Choose the source language manually.");
                else translatePair(sel,req,tag,b,blocks);
            }).addOnFailureListener(e -> {
                if(translationCurrent(sel,req)) setStatus("Choose the source language manually.");
            });
        }
    }

    private void translatePair(int sel,int req,String a,String b,List<SelectionView.Block> blocks) {
        detected=a;
        if(a.equals(b)) {
            List<String> unchanged=new ArrayList<>();
            for(var block:blocks) unchanged.add(block.text());
            translatedResult(sel,req,blocks,unchanged,"Already in the selected language.");
            return;
        }
        Translator client=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(a).setTargetLanguage(b).build());
        translator=client;
        setStatus("Preparing local translation… First use may download a model.");
        client.downloadModelIfNeeded().onSuccessTask(unused -> {
            if(!translationCurrent(sel,req)) return Tasks.forCanceled();
            ArrayList<Task<String>> parts=new ArrayList<>();
            for(var block:blocks) parts.add(client.translate(block.text()));
            return Tasks.whenAll(parts).onSuccessTask(ignored -> {
                List<String> out=new ArrayList<>();
                for(var part:parts) out.add(part.getResult());
                return Tasks.forResult(out);
            });
        }).addOnSuccessListener(texts -> translatedResult(sel,req,blocks,texts,
            ""))
        .addOnFailureListener(error -> {
            if(translationCurrent(sel,req)) setStatus("Translation unavailable. First model download needs network access.");
        });
    }
    private boolean translationCurrent(int sel,int req) {
        return current(sel) && mode==TRANSLATE && translationRequest==req;
    }
    private void translatedResult(int sel,int req,List<SelectionView.Block> blocks,List<String> texts,String message) {
        if(!translationCurrent(sel,req)) return;
        translated=String.join("\n\n",texts).trim();
        if(translated.isEmpty()) { setStatus("No translated text."); return; }
        preview.setTranslation(blocks,texts); preview.showTranslation();
        if(translator!=null) { translator.close(); translator=null; }
        setStatus(message); refreshActions();
    }

    private void textSelectionChanged() {
        boolean has=preview.selectedText().codePoints().anyMatch(Character::isLetterOrDigit);
        if(has!=selectionWasSet) { selectionWasSet=has; refreshActions(); }
    }
    private String wholeText() { return mode==TRANSLATE?translated:extracted; }
    private String activeText() {
        String selected=preview.selectedText();
        return selected.isEmpty()?wholeText():selected;
    }
    private void refreshActions() {
        if(actions==null || languageRow==null) return;
        actions.removeAllViews();
        int align=mode==SEARCH?Gravity.END:mode==TEXT && textHits.isEmpty()?Gravity.START:Gravity.CENTER_HORIZONTAL;
        actions.setGravity(align|Gravity.CENTER_VERTICAL);
        languageRow.setVisibility(mode==TRANSLATE?View.VISIBLE:View.GONE);
        qrSources.setVisibility(mode==QR?View.VISIBLE:View.GONE);
        actions.setVisibility(View.GONE);
        var lp=(LinearLayout.LayoutParams)actionScroll.getLayoutParams();
        int margin=mode==SEARCH || mode==TEXT?dp(SECTION_GAP_DP):0;
        if(lp.topMargin!=margin) { lp.topMargin=margin; actionScroll.setLayoutParams(lp); }
        syncCropToolbar();
        if(pending==null) return;
        if(mode==TEXT) {
            addTextActions();
        } else if(mode==SEARCH) {
            if(!extracted.isEmpty()) addHudActionIcon(
                io.github.l0stbyte001.screenscope.R.drawable.ic_search_text,
                "Search text on "+SearchPreferences.engine(context).label+" in the results panel.",null,this::searchText);
            addHudActionIcon(io.github.l0stbyte001.screenscope.R.drawable.ic_google_lens,
                "Search image with Google Lens. Sends the selected crop to Google.","Search image with Google Lens",
                this::confirmImageSearch);
            addHudActionIcon(io.github.l0stbyte001.screenscope.R.drawable.ic_share_image,
                "Share selected image",null,this::shareSelection);
        } else if(qrPayload!=null) {
            if(qrPayload.web()!=null || qrPayload.usableWifi()) {
                addAction(rawVisible?"QR details":"Raw data",() -> {
                    if(rawVisible) showQrDetails();
                    else { rawVisible=true; showInfo(qrPayload.raw()); }
                    refreshActions();
                });
            }
            if(rawVisible) addAction("Copy raw",() -> copy(qrPayload.raw(),qrPayload.raw().startsWith("WIFI:")));
            else if(qrPayload.web()!=null) addAction("Open link",this::confirmQrWeb);
            else if(qrPayload.usableWifi()) addAction("Add Wi-Fi",this::confirmQrWifi);
            if(info.getVisibility()==View.VISIBLE) addAction("Back to image",() -> { dismissInfo(); rawVisible=false; refreshActions(); });
            else addAction("QR details",() -> { showQrDetails(); refreshActions(); });
        }
    }
    private void addTextActions() {
        // Actions and on-image markers share the same OCR category and optional number.
        for(var action:textHits) {
            var hit=action.hit();
            String label=switch(hit.kind()) {
                case EMAIL -> "Copy email";
                case PHONE -> "Copy phone";
                case OTP -> "Copy OTP";
                case LINK -> "Open link";
            };
            Button chip;
            if(hit.kind()==TextIntel.Kind.LINK) {
                Uri uri=Uri.parse(hit.link().toString()).normalizeScheme();
                chip=addAction(label,() -> {
                    hideFindKeyboard();
                    confirm("Open in your default browser?",uri.toString(),"Open link",() -> openInBrowser(uri));
                },true);
            } else {
                chip=addAction(label,() -> copy(hit.value(),hit.kind()==TextIntel.Kind.OTP),true);
            }
            if(chip instanceof com.google.android.material.button.MaterialButton material) {
                material.setIconTint(null);
                material.setIcon(new ActionNumberDrawable(context,hit.kind(),action.number()));
                material.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
                material.setIconPadding(dp(4));
                if(action.number()>0) chip.setContentDescription(label+" "+action.number());
            }
        }
    }

    private void showQrDetails() {
        rawVisible=false;
        if(qrPayload.web()!=null) showInfo("Web link\n\n"+qrPayload.web());
        else if(qrPayload.usableWifi()) {
            showInfo("Wi-Fi network\n\n"+qrPayload.wifi().getSsid()+"\nAndroid can add this network after you confirm.");
        } else {
            rawVisible=true;
            showInfo((qrPayload.wifi()!=null?"Unsupported Wi-Fi details.":"No supported action.")
                +"\n\nRaw data\n"+qrPayload.raw());
        }
    }
    private void confirmQrWeb() {
        if(qrPayload==null || qrPayload.web()==null) return;
        Uri uri=Uri.parse(qrPayload.web().toString());
        confirm("Open in your default browser?",uri.toString(),"Open link",() -> openInBrowser(uri));
    }
    private void confirmQrWifi() {
        if(qrPayload==null || !qrPayload.usableWifi()) return;
        QrPayload payload=qrPayload;
        confirm("Add Wi-Fi network?",payload.wifi().getSsid()
            +"\n\nAndroid will ask you to confirm. Your phone may connect if the network is in range.",
            "Continue",() -> addWifi(payload));
    }
    private void addWifi(QrPayload payload) {
        try { launch(QrActions.wifiIntent(payload)); }
        catch(IllegalArgumentException ex) { setStatus("Android could not use these Wi-Fi details."); }
    }
    private void searchText() {
        if(!active || mode!=SEARCH || resultsSheet!=null) return;
        SearchEngine engine=SearchPreferences.engine(context);
        var target=engine.queryUri(extracted);
        if(target==null) return;
        mountResultsSheet(new SearchResultsSheet(resultsContext(),engine,Uri.parse(target.toString()),
            safe,this::openSheetLink,this::closeResultsSheet));
    }
    private void openInBrowser(Uri uri) {
        Intent intent=QrActions.browserIntent(context,uri);
        if(intent==null) {
            setStatus("Choose a default browser in Android settings first."); return;
        }
        launch(intent);
    }
    private void confirmImageSearch() {
        SelectionView.Crop crop=preview.selection();
        if(crop==null) return;
        Bitmap input=crop.bitmap();
        setStatus("Preparing the selected image…");
        int token=generation;
        new Thread(() -> {
            int w=input.getWidth(),h=input.getHeight(),edge=Math.max(w,h);
            Bitmap scaled=edge<=1600?input:Bitmap.createScaledBitmap(input,Math.max(1,(int)(1600L*w/edge)),Math.max(1,(int)(1600L*h/edge)),true);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            boolean encoded;
            try { encoded=scaled.compress(Bitmap.CompressFormat.JPEG,92,bytes); }
            finally { if(scaled!=input) scaled.recycle(); }
            ui.post(() -> {
                if(!current(token) || mode!=SEARCH) return;
                if(!encoded) { setStatus("Could not prepare the image."); return; }
                showImageSheet(input,bytes.toByteArray());
            });
        },"image-search-crop").start();
    }

    private void showImageSheet(Bitmap crop,byte[] jpeg) {
        if(resultsSheet!=null) return;
        mountResultsSheet(new SearchResultsSheet(resultsContext(),crop,jpeg,safe,this::openSheetLink,this::closeResultsSheet));
    }

    private Context resultsContext() {
        var dayConfig=new android.content.res.Configuration(context.getResources().getConfiguration());
        dayConfig.uiMode=(dayConfig.uiMode & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK)
            | android.content.res.Configuration.UI_MODE_NIGHT_NO;
        return new ContextThemeWrapper(context.createConfigurationContext(dayConfig),
            io.github.l0stbyte001.screenscope.R.style.ScopeResultsTheme);
    }

    SearchResultsSheet beforeWindowTouch(android.view.MotionEvent event) {
        var sheet=resultsSheet;
        if(sheet!=null) sheet.beforeWindowTouch(event);
        return sheet;
    }

    private void mountResultsSheet(SearchResultsSheet sheet) {
        setStatus("");
        resultsSheet=sheet;
        syncCropToolbar();
        top.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        bottom.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        root.addView(sheet,new FrameLayout.LayoutParams(-1,-1));
    }

    private void openSheetLink(Uri uri) {
        Intent browser=QrActions.browserIntent(context,uri);
        if(browser==null) {
            closeResultsSheet();
            setStatus("Choose a default browser in Android settings first.");
            return;
        }
        try {
            host.startActivity(browser);
        } catch(RuntimeException failure) {
            Toast.makeText(context,"Could not open the default browser.",Toast.LENGTH_SHORT).show();
        }
    }

    private void closeResultsSheet() {
        if(resultsSheet==null) return;
        var sheet=resultsSheet;
        resultsSheet=null;
        root.removeView(sheet);
        sheet.release();
        top.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        bottom.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        syncCropToolbar();
    }

    private void confirm(String title,String detail,String label,Runnable action) {
        if(!active || host.isFinishing() || host.isDestroyed()) return;
        dismissConfirmation();
        // Keep the command buttons inside the modal. OCR refreshes replace the
        // scrolling HUD's children and must not remove confirmation controls.
        var dialog=MaterialUi.confirmation(context,title,detail,label,() -> {
            dismissConfirmation();
            if(active) action.run();
        });
        confirmation=dialog;
        dialog.setOnDismissListener(ignored -> {
            if(confirmation==dialog) confirmation=null;
        });
        dialog.show();
    }

    private void dismissConfirmation() {
        var dialog=confirmation;
        confirmation=null;
        if(dialog!=null) dialog.dismiss();
    }

    private void showInfo(String message) {
        infoText.setText(message); info.setVisibility(View.VISIBLE); info.scrollTo(0,0); syncCropToolbar();
    }
    private void dismissInfo() {
        if(info!=null) info.setVisibility(View.GONE);
        if(infoText!=null) infoText.setText("");
        syncCropToolbar();
    }
    private void copy(String value,boolean sensitive) {
        ClipboardManager manager=context.getSystemService(ClipboardManager.class);
        if(manager==null || value.isEmpty()) return;
        ClipData data=ClipData.newPlainText("ScreenScope",value);
        if(sensitive) {
            PersistableBundle extras=new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
            data.getDescription().setExtras(extras);
        }
        manager.setPrimaryClip(data);
        setStatus("Copied.");
    }
    private ScopeIconButton addHudActionIcon(int icon,String description,String tooltip,Runnable run) {
        var button=new ScopeIconButton(context,icon,description,22);
        if(tooltip!=null) button.setTooltipText(tooltip);
        button.setDarkCircle();
        button.setOnClickListener(v -> run.run());
        var params=new LinearLayout.LayoutParams(dp(48),dp(48));
        if(mode==SEARCH) {
            if(actions.getChildCount()>0) params.setMarginStart(dp(10));
        } else params.setMarginEnd(dp(4));
        actions.addView(button,params);
        actions.setVisibility(View.VISIBLE);
        return button;
    }
    private Button addAction(String text,Runnable run) { return addAction(text,run,false); }
    private Button addAction(String text,Runnable run,boolean adaptive) {
        actions.setVisibility(View.VISIBLE);
        Button b=button(actions,text,true,adaptive);
        b.setOnClickListener(v -> run.run());
        return b;
    }
    private void shareSelection() {
        SelectionView.Crop crop=preview.selection();
        Bitmap bitmap=crop==null ? null : crop.bitmap();
        if(bitmap==null) return;
        File dir=new File(context.getCacheDir(),"selection");
        if(!dir.isDirectory() && !dir.mkdirs()) { setStatus("Could not prepare the selection."); return; }
        File[] old=dir.listFiles();
        if(old!=null) for(File file:old) if(System.currentTimeMillis()-file.lastModified()>3600000L) file.delete();
        File file=null;
        try {
            file=File.createTempFile("screenscope-",".png",dir);
            try(FileOutputStream s=new FileOutputStream(file)) {
                if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,s)) throw new IOException("Image encode failed");
            }
            Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".selection",file);
            Intent send=new Intent(Intent.ACTION_SEND).setType("image/png")
                .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri("Selection",uri));
            launch(Intent.createChooser(send,"Send selected image to"));
        } catch(IOException | IllegalArgumentException error) {
            if(file!=null) file.delete();
            setStatus("Could not prepare the selection.");
        }
    }

    private void launch(Intent intent) {
        try {
            host.startActivity(intent);
        } catch (RuntimeException error) {
            setStatus("Could not open another app.");
        }
    }
    private void setStatus(String message) {
        if(status==null) return;
        status.setText(message);
        status.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
    }
    private boolean current(int req) { return active && req==generation; }
    private int dp(int value) { return Math.round(context.getResources().getDisplayMetrics().density*value); }
    private TextView label(String value,int sp,int color) {
        return MaterialUi.text(context,value,sp,color);
    }
    private LinearLayout row(LinearLayout root) {
        LinearLayout row=new LinearLayout(context);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        root.addView(row,new LinearLayout.LayoutParams(-1,-2)); return row;
    }
    private Button button(LinearLayout root,String value,boolean weighted) {
        return button(root,value,weighted,false);
    }
    private Button button(LinearLayout root,String value,boolean weighted,boolean adaptive) {
        Button b=adaptive?GlassUi.adaptivePillAction(context,value):GlassUi.pillAction(context,value);
        b.setTextSize(13); b.setSingleLine(true);
        LinearLayout.LayoutParams lp=weighted && root!=actions ? new LinearLayout.LayoutParams(0,-2,1) : new LinearLayout.LayoutParams(-2,-2);
        lp.setMargins(dp(2),0,dp(2),0);
        root.addView(b,lp);
        return b;
    }
}
