package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.*;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import com.google.android.material.R;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import java.util.function.Consumer;

final class SearchResultsSheet extends CoordinatorLayout {
    private final BottomSheetBehavior<LinearLayout> behavior=new BottomSheetBehavior<>();
    private final LinearLayout panel, header;
    private final FrameLayout body;
    private final TextView label, hint;
    private final ImageView thumbnail;
    private final View scrim;
    private final Runnable dismissed;
    private final Consumer<Uri> openLink;
    private final Context context;
    private final SearchEngine textEngine;
    private final Uri textTarget;
    private byte[] jpg;
    private Uri imageUri;
    private WebView web;
    private boolean offered, desktopUpload, lensResultShown, lensAttention;
    private boolean lensWatchScheduled;
    private String lensFailedUrl;
    private WebView resultPopup;
    private String lastResultLink;
    private long lastResultLinkTime;
    private long resultTapTime=-10000;
    private int resultTouchSequence;
    private final LensLinkRedirect resultRedirect=new LensLinkRedirect();
    private float resultDownX,resultDownY;
    private boolean resultTapCandidate, webOwnsTouch;
    private WebView touchWeb;
    private final int[] webLocation=new int[2];
    private boolean allSelected, allProbing;
    private boolean autoUpload=true, manualUpload, probing, injecting;
    private boolean released;
    private Button providerFallback;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private Insets safe=Insets.NONE;

    SearchResultsSheet(Context context,Bitmap crop,byte[] jpg,Insets safe,
                       Consumer<Uri> openLink,Runnable dismissed) {
        this(context,crop,jpg,null,null,safe,openLink,dismissed);
    }

    SearchResultsSheet(Context context,SearchEngine engine,Uri target,Insets safe,
                       Consumer<Uri> openLink,Runnable dismissed) {
        this(context,null,null,engine,target,safe,openLink,dismissed);
    }

    private SearchResultsSheet(Context context,Bitmap crop,byte[] jpg,SearchEngine engine,Uri target,
                               Insets safe,Consumer<Uri> openLink,Runnable dismissed) {
        super(context);
        this.context=context;
        this.jpg=jpg;
        this.textEngine=engine;
        this.textTarget=target;
        this.openLink=openLink;
        this.dismissed=dismissed;
        scrim=new View(context);
        scrim.setBackgroundColor(0x00000000);
        scrim.setContentDescription("Dismiss search results");
        scrim.setOnClickListener(v -> dismissAnimated());
        addView(scrim,new CoordinatorLayout.LayoutParams(-1,-1));

        panel=new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(surface(context,Color.WHITE));
        panel.setClipToOutline(true);
        var lp=new CoordinatorLayout.LayoutParams(-1,-1);
        lp.gravity=Gravity.BOTTOM;
        lp.setBehavior(behavior);
        addView(panel,lp);
        behavior.setHideable(true);
        behavior.setSkipCollapsed(false);
        behavior.setFitToContents(true);
        behavior.setDraggableOnNestedScroll(false);
        behavior.setPeekHeight(dp(380));
        behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override public void onStateChanged(View sheet,int state) {
                if(state==BottomSheetBehavior.STATE_HIDDEN) dismissed.run();
                if(state==BottomSheetBehavior.STATE_EXPANDED || state==BottomSheetBehavior.STATE_COLLAPSED)
                    applySafeArea();
            }
            @Override public void onSlide(View sheet,float offset) {
                float normalized=Math.max(0,Math.min(1,(offset+1)/2));
                scrim.setBackgroundColor(((int)(0x79*normalized))<<24);
            }
        });

        FrameLayout grip=new FrameLayout(context);
        grip.setContentDescription("Expand or collapse search results");
        grip.setFocusable(true);
        grip.setOnClickListener(v -> toggle());
        View dash=new View(context);
        dash.setBackground(GlassUi.panel(context,MaterialUi.color(context,R.attr.colorOutline),0,4));
        grip.addView(dash,new FrameLayout.LayoutParams(dp(36),dp(4),Gravity.CENTER));
        panel.addView(grip,new LinearLayout.LayoutParams(-1,dp(44)));
        header=new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18),0,dp(18),dp(9));
        panel.addView(header,new LinearLayout.LayoutParams(-1,-2));
        label=MaterialUi.text(context,engine==null?"Google Lens":engine.label,20,R.attr.colorOnSurface);
        header.addView(label);
        hint=MaterialUi.text(context,"",14,R.attr.colorOnSurfaceVariant);
        header.addView(hint);
        body=new FrameLayout(context);
        panel.addView(body,new LinearLayout.LayoutParams(-1,0,1));

        if(crop!=null) {
            var intro=new LinearLayout(context);
            intro.setOrientation(LinearLayout.VERTICAL);
            intro.setPadding(dp(18),dp(4),dp(18),dp(16));
            thumbnail=new ImageView(context);
            thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
            thumbnail.setImageBitmap(crop);
            thumbnail.setContentDescription("Selected image");
            thumbnail.setBackground(GlassUi.panel(context,MaterialUi.color(context,R.attr.colorSurfaceContainerHigh),0,14));
            thumbnail.setClipToOutline(true);
            intro.addView(thumbnail,new LinearLayout.LayoutParams(-1,dp(115)));
            ScrollView introScroll=new ScrollView(context);
            introScroll.setFillViewport(false);
            introScroll.addView(intro,new ScrollView.LayoutParams(-1,-2));
            body.addView(introScroll,new FrameLayout.LayoutParams(-1,-1));
        } else thumbnail=null;

        this.safe=safe;
        applySafeArea();
        if(engine==null) post(this::showLens);
        else post(this::showTextResults);
    }

    /**
     * Classify at the Activity, before CoordinatorLayout or WebView can consume the
     * down event. A gesture that starts on the web content belongs to the page;
     * gestures that start on the handle or header still operate the sheet.
     */
    void beforeWindowTouch(MotionEvent event) {
        if(released || textEngine!=null) return;
        WebView view=web;
        final float x=event.getRawX(), y=event.getRawY();
        final int slop=ViewConfiguration.get(context).getScaledTouchSlop();
        switch(event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                resultRedirect.clear();
                invalidateResultTap();
                webOwnsTouch=insideWeb(view,x,y);
                touchWeb=webOwnsTouch?view:null;
                behavior.setDraggable(!webOwnsTouch);
                resultTapCandidate=webOwnsTouch && lensResultShown && currentResultsPage(view);
                resultDownX=x;
                resultDownY=y;
            }
            case MotionEvent.ACTION_MOVE -> {
                if(resultTapCandidate && Math.hypot(x-resultDownX,y-resultDownY)>slop)
                    resultTapCandidate=false;
            }
            case MotionEvent.ACTION_UP -> {
                if(resultTapCandidate && view==touchWeb && currentResultsPage(view) && insideWeb(view,x,y)
                    && Math.hypot(x-resultDownX,y-resultDownY)<=slop
                    && event.getEventTime()-event.getDownTime()<ViewConfiguration.getLongPressTimeout()) {
                    resultTapTime=android.os.SystemClock.uptimeMillis();
                    resolveTappedTitle(view,x-webLocation[0],y-webLocation[1]);
                }
                resultTapCandidate=false;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                resultTapCandidate=false;
            }
        }
    }

    void afterWindowTouch(MotionEvent event) {
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
            webOwnsTouch=false;
            touchWeb=null;
            behavior.setDraggable(true);
        }
    }

    private boolean insideWeb(WebView view,float rawX,float rawY) {
        if(view==null || !view.isShown() || view.getWidth()<=0 || view.getHeight()<=0) return false;
        view.getLocationOnScreen(webLocation);
        float x=rawX-webLocation[0], y=rawY-webLocation[1];
        return x>=0 && y>=0 && x<view.getWidth() && y<view.getHeight();
    }

    private static GradientDrawable surface(Context c,int color) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        int r=MaterialUi.dp(c,26);
        bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        return bg;
    }
    private int dp(int n) { return MaterialUi.dp(context,n); }
    private void toggle() {
        behavior.setState(behavior.getState()==BottomSheetBehavior.STATE_EXPANDED
            ?BottomSheetBehavior.STATE_COLLAPSED:BottomSheetBehavior.STATE_EXPANDED);
    }
    void back() {
        if(behavior.getState()==BottomSheetBehavior.STATE_EXPANDED) {
            behavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        } else dismissAnimated();
    }
    private void dismissAnimated() { behavior.setState(BottomSheetBehavior.STATE_HIDDEN); }
    void setSafe(Insets insets) { safe=insets; applySafeArea(); }
    private void applySafeArea() {
        panel.setPadding(safe.left,behavior.getState()==BottomSheetBehavior.STATE_EXPANDED?safe.top:0,safe.right,safe.bottom);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        if(h>0) post(() -> {
            if(!released) behavior.setPeekHeight(Math.max(1,Math.min(h-dp(42),Math.max(dp(390),Math.round(h*.57f)))));
        });
    }

    // The site’s desktop upload form works without the Google app. Display its results in mobile mode.
    private void showLens() { openLens(true); }
    private void openManualUpload() {
        autoUpload=false;
        manualUpload=true;
        openLens(true);
    }

    private void openLens(boolean desktop) {
        if(released || jpg==null) return;
        clearWeb();
        desktopUpload=desktop;
        showLensPage();
    }

    private void showProviderNotice(String message,boolean offerForm) {
        showProviderNotice(message,offerForm?"Open manual upload":null,this::openManualUpload);
    }

    private void showProviderNotice(String message,String action,Runnable onAction) {
        if(released) return;
        hint.setText(message);
        hint.setVisibility(message.isEmpty()?GONE:VISIBLE);
        if(providerFallback!=null) {
            header.removeView(providerFallback);
            providerFallback=null;
        }
        if(action!=null) {
            providerFallback=MaterialUi.button(context,action,false);
            header.addView(providerFallback,new LinearLayout.LayoutParams(-1,-2));
            providerFallback.setOnClickListener(v -> onAction.run());
        }
    }

    private void clearWeb() {
        resultRedirect.clear();
        invalidateResultTap();
        closeResultPopup();
        if(providerFallback!=null) { header.removeView(providerFallback); providerFallback=null; }
        if(web!=null) {
            WebView previous=web;
            web=null;
            previous.stopLoading();
            if(textEngine!=null) previous.clearHistory();
            if(previous.getParent() instanceof ViewGroup parent) parent.removeView(previous);
            previous.destroy();
        }
        LensImageProvider.release(imageUri);
        imageUri=null;
        offered=false;
        lensResultShown=false;
        lastResultLink=null;
        lensAttention=false;
        lensWatchScheduled=false;
        lensFailedUrl=null;
        allSelected=false;
        allProbing=false;
        probing=false;
        injecting=false;
    }

    private void showTextResults() {
        if(released || web!=null || textEngine==null || textTarget==null
            || textEngine.navigation(textTarget.toString(),false)!=SearchEngine.Navigation.IN_SHEET) return;
        showProviderNotice("Loading "+textEngine.label+" results…",null,() -> {});
        try { web=new WebView(context); }
        catch(RuntimeException unavailable) {
            textFailure("Android System WebView is not available.");
            return;
        }
        body.removeAllViews();
        body.addView(web,new FrameLayout.LayoutParams(-1,-1));
        web.setNestedScrollingEnabled(true);
        web.setBackgroundColor(Color.WHITE);
        web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings settings=web.getSettings();
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setDomStorageEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setUseWideViewPort(true);
        settings.setDisplayZoomControls(false);
        if(android.os.Build.VERSION.SDK_INT>=33) settings.setAlgorithmicDarkeningAllowed(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        applyLayout(web,false);
        // No image provider, upload bridge, file chooser, or Lens scripts in this client.
        web.setWebViewClient(new WebViewClient() {
            private boolean failed;
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
                if(!request.isForMainFrame()) return false;
                var route=textEngine.navigation(request.getUrl().toString(),
                    request.hasGesture() && "GET".equalsIgnoreCase(request.getMethod()));
                if(route==SearchEngine.Navigation.IN_SHEET) return false;
                if(route==SearchEngine.Navigation.OPEN_BROWSER) openLink.accept(request.getUrl());
                return true;
            }
            @Override public void onPageStarted(WebView view,String url,Bitmap favicon) {
                if(released || view!=web) return;
                failed=textEngine.navigation(url,false)!=SearchEngine.Navigation.IN_SHEET;
                if(failed) {
                    view.stopLoading();
                    textFailure("The search engine redirected outside its results page.");
                }
            }
            @Override public void onPageFinished(WebView view,String loaded) {
                if(released || view!=web || failed
                    || textEngine.navigation(loaded,false)!=SearchEngine.Navigation.IN_SHEET) return;
                view.evaluateJavascript(LensPageStyle.ENSURE_LIGHT,null);
                String path=Uri.parse(loaded).getPath();
                if(textEngine==SearchEngine.GOOGLE && path!=null && path.startsWith("/sorry/"))
                    textFailure("Google is asking for verification before showing results.");
                else showProviderNotice("",null,() -> {});
            }
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error) {
                if(!released && view==web && request.isForMainFrame()) {
                    failed=true;
                    textFailure("Could not load "+textEngine.label+" results.");
                }
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse error) {
                if(!released && view==web && request.isForMainFrame()) {
                    failed=true;
                    textFailure(textEngine.label+" returned an error ("+error.getStatusCode()+").");
                }
            }
            @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail) {
                body.removeView(view);
                view.destroy();
                if(view==web) web=null;
                textFailure("The results page closed.");
                return true;
            }
        });
        web.loadUrl(textTarget.toString());
    }

    private void textFailure(String message) {
        showProviderNotice(message,"Open in browser",() -> openLink.accept(textTarget));
    }

    private void showLensPage() {
        if(released || web!=null) return;
        label.setText("Google Lens");
        hint.setText(autoUpload?"Preparing to send the selected crop to Google…":
            "Tap Upload a file to send the selected crop. If needed, tap the camera icon first.");

        try { web=new WebView(context); }
        catch(RuntimeException e) {
            hint.setText("Android System WebView is not available.");
            return;
        }
        imageUri=LensImageProvider.prepare(context,jpg);
        body.removeAllViews();
        body.addView(web,new FrameLayout.LayoutParams(-1,-1));
        web.setNestedScrollingEnabled(true);
        web.setBackgroundColor(Color.WHITE);
        var settings=web.getSettings();
        settings.setAllowFileAccess(false);
        if(android.os.Build.VERSION.SDK_INT>=33) settings.setAlgorithmicDarkeningAllowed(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportMultipleWindows(false);
        settings.setUseWideViewPort(true);
        settings.setDisplayZoomControls(false);
        applyLayout(web,desktopUpload);
        observeResultKeyboard(web);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request) {
                if(!request.isForMainFrame()) return false;
                if(released || v!=web) return true;
                String destination=request.getUrl().toString();
                boolean get="GET".equalsIgnoreCase(request.getMethod());
                boolean userGet=get && request.hasGesture();
                boolean redirected=request.isRedirect();
                String visible=v.getUrl();
                long now=android.os.SystemClock.uptimeMillis();
                var clicked=LensWebFlow.clickedResultLink(visible,destination,offered && lensResultShown,userGet);
                if(clicked!=null) {
                    resultRedirect.clear();
                    openLensResult(clicked);
                    return true;
                }
                var relayed=resultRedirect.take(visible,destination,redirected,get,now);
                if(relayed!=null) {
                    if(relayed.intermediate().equals(LensLinkRedirect.key(visible))) {
                        // Only go back to the exact prior result already in this WebView.
                        v.post(() -> restoreLensAfterRedirect(v,relayed));
                    }
                    openLensResult(relayed.destination());
                    return true;
                }
                if(lensResultShown && offered && get && LensWebFlow.googlePage(destination)!=null) {
                    if(!resultRedirect.advance(visible,destination,redirected,now) && userGet && recentResultTap())
                        resultRedirect.arm(visible,destination,true,now);
                }
                if(LensWebFlow.appPromotion(destination)) {
                    if(!offered) {
                        showProviderNotice("Google is trying to open its app. Stay here to upload the crop.",
                            "Reopen the web form",SearchResultsSheet.this::showLens);
                    }
                    return true;
                }
                return LensWebFlow.googlePage(destination)==null;
            }
            @Override public void onPageStarted(WebView view,String url,Bitmap favicon) {
                if(released || view!=web) return;
                resultRedirect.pageStarted(url);
                invalidateResultTap();
                view.getSettings().setSupportMultipleWindows(false);
                lensFailedUrl=null;
                lensAttention=false;
            }
            @Override public void onPageCommitVisible(WebView view,String loaded) {
                if(released || view!=web || !LensWebFlow.isUploadPage(loaded)) return;
                if(!manualUpload && (autoUpload || injecting || offered))
                    view.evaluateJavascript(LensWebFlow.DISMISS_AUTO_LENS_PANEL,null);
                else if(manualUpload && !offered && !injecting)
                    view.evaluateJavascript(LensWebFlow.OPEN_CAMERA_PANEL,null);
            }
            @Override public void doUpdateVisitedHistory(WebView view,String url,boolean reloaded) {
                if(!offered && !injecting || !LensWebFlow.isGoogleResultsPage(url)) return;
                ui.post(() -> {
                    if(!released && view==web && url.equals(view.getUrl()))
                        presentLensResults(view,url);
                });
            }
            @Override public void onPageFinished(WebView view,String loaded) {
                if(released || view!=web) return;
                var page=LensWebFlow.googlePage(loaded);
                if(page==null) return;
                String path=page.getPath();
                if(path!=null && path.startsWith("/sorry/")) {
                    lensAttention=true;
                    showProviderNotice("Google is asking for verification before it will show the results.",false);
                    return;
                }
                if(!offered && !injecting && LensWebFlow.isUploadPage(loaded)) {
                    if(autoUpload) {
                        view.evaluateJavascript(LensWebFlow.DISMISS_AUTO_LENS_PANEL,null);
                        startAutoUpload(view);
                    }
                    else if(manualUpload) view.evaluateJavascript(LensWebFlow.OPEN_CAMERA_PANEL,null);
                    if(!desktopUpload) ui.postDelayed(() -> offerDesktopIfNeeded(view),3800);
                } else if("consent.google.com".equals(page.getHost())) {
                    probing=false;
                    lensAttention=true;
                    showProviderNotice("Choose your preferences on Google's consent page to continue.",false);
                } else if((offered || injecting) && LensWebFlow.isGoogleResultsPage(loaded)) {
                    presentLensResults(view,loaded);
                }
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest request,WebResourceError error) {
                if(request.isForMainFrame() && v==web) {
                    lensAttention=true;
                    lensFailedUrl=request.getUrl().toString();
                    showProviderNotice("Could not load Google Lens. Check your connection.",true);
                }
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse error) {
                if(released || view!=web || !request.isForMainFrame()) return;
                lensAttention=true;
                lensFailedUrl=request.getUrl().toString();
                showProviderNotice("Google Lens returned an error ("+error.getStatusCode()+").",true);
            }
            @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail) {
                invalidateResultTap();
                closeResultPopup();
                body.removeView(view);
                view.destroy();
                web=null;
                LensImageProvider.release(imageUri);
                imageUri=null;
                showProviderNotice("The web page closed.",true);
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean gesture,android.os.Message message) {
                if(!gesture || !currentResultsPage(view) || !lensResultShown || !recentResultTap()
                    || !(message.obj instanceof WebView.WebViewTransport transport)) return false;
                closeResultPopup();
                final String source=view.getUrl();
                final WebView popup;
                try { popup=new WebView(context); }
                catch(RuntimeException unavailable) { return false; }
                resultPopup=popup;
                // Do not display or load the popup. Intercept its first navigation only.
                var settings=popup.getSettings();
                settings.setJavaScriptEnabled(false);
                settings.setAllowFileAccess(false);
                settings.setAllowContentAccess(false);
                settings.setBlockNetworkLoads(true);
                popup.setWebViewClient(new WebViewClient() {
                    private boolean handled;
                    private void route(String target) {
                        if(handled || resultPopup!=popup || "about:blank".equals(target)) return;
                        handled=true;
                        ui.post(() -> {
                            if(resultPopup!=popup) return;
                            closeResultPopup();
                            if(!currentResultsPage(view) || !source.equals(view.getUrl())) return;
                            var external=LensWebFlow.clickedResultLink(source,target,true,true);
                            if(external!=null) openLensResult(external);
                            else if(LensWebFlow.resultPreviewPopup(target)) view.loadUrl(target);
                        });
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView unused,WebResourceRequest request) {
                        if(request.isForMainFrame() && "GET".equalsIgnoreCase(request.getMethod()))
                            route(request.getUrl().toString());
                        return true;
                    }
                    @Override public void onPageStarted(WebView unused,String url,Bitmap favicon) {
                        unused.stopLoading();
                        route(url);
                    }
                    @Override public boolean onRenderProcessGone(WebView unused,RenderProcessGoneDetail detail) {
                        closeResultPopup();
                        return true;
                    }
                });
                transport.setWebView(popup);
                message.sendToTarget();
                ui.postDelayed(() -> { if(resultPopup==popup) closeResultPopup(); },2000);
                return true;
            }
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> cb,FileChooserParams params) {
                boolean pickFile=params!=null && (params.getMode()==FileChooserParams.MODE_OPEN ||
                    params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
                boolean send=manualUpload && !released && view==web && !offered && !injecting && params!=null
                    && LensWebFlow.acceptsImage(view.getUrl(),params.getAcceptTypes(),params.isCaptureEnabled(),pickFile)
                    && LensImageProvider.available(imageUri);
                if(send) {
                    offered=true;
                    lensAttention=false;
                    showProviderNotice("Google Lens is looking for matches…",false);
                    watchLensTransition(view);
                }
                cb.onReceiveValue(send?new Uri[]{imageUri}:null);
                if(send && currentUploadPage(view)) {
                    view.evaluateJavascript("""
                        if (location.origin === 'https://www.google.com' &&
                            ['/', '/imghp'].includes(location.pathname))
                            window.__screenScopeCropDelivered=true;
                        """,ignored -> probeStagedSearch(view,34));
                }
                return true;
            }
        });
        web.loadUrl(LensWebFlow.landingPage(manualUpload));
    }

    private void presentLensResults(WebView view,String url) {
        if(released || view!=web || !LensWebFlow.isGoogleResultsPage(url)
            || url.equals(lensFailedUrl) || (!offered && !injecting)) return;
        offered=true;
        injecting=false;
        lensAttention=false;
        boolean first=!lensResultShown;
        lensResultShown=true;
        view.getSettings().setSupportMultipleWindows(true);
        // Keep the response Google already gave us. Reissuing the URL with a different
        // user agent can lose the visual query. Fit the existing document to this WebView.
        if(first && desktopUpload) {
            view.getSettings().setUseWideViewPort(false);
            view.getSettings().setLoadWithOverviewMode(true);
        }
        view.evaluateJavascript(LensPageStyle.ENSURE_LIGHT,null);
        showProviderNotice("Google Lens results",false);
        if(LensWebFlow.isAiResults(url)) startAllProbe(view);
        checkAccessMessage(view);
        if(first) ui.postDelayed(() -> checkAccessMessage(view),1500);
    }

    private void observeResultKeyboard(WebView view) {
        view.setOnKeyListener((v,key,event) -> {
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 &&
                (key==KeyEvent.KEYCODE_ENTER || key==KeyEvent.KEYCODE_DPAD_CENTER) && currentResultsPage(view))
                resultTapTime=android.os.SystemClock.uptimeMillis();
            return false;
        });
    }

    private void restoreLensAfterRedirect(WebView view,LensLinkRedirect.External link) {
        if(released || view!=web || !link.intermediate().equals(LensLinkRedirect.key(view.getUrl()))) return;
        var history=view.copyBackForwardList();
        int prior=history.getCurrentIndex()-1;
        if(prior>=0 && link.source().equals(LensLinkRedirect.key(history.getItemAtIndex(prior).getUrl())))
            view.goBack();
    }

    private boolean recentResultTap() {
        return android.os.SystemClock.uptimeMillis()-resultTapTime<=1200;
    }

    private void openLensResult(java.net.URI destination) {
        long now=android.os.SystemClock.uptimeMillis();
        String url=destination.toString();
        if(url.equals(lastResultLink) && now-lastResultLinkTime<800) return;
        lastResultLink=url;
        lastResultLinkTime=now;
        invalidateResultTap();
        openLink.accept(Uri.parse(url));
    }

    private void closeResultPopup() {
        var popup=resultPopup;
        if(popup==null) return;
        resultPopup=null;
        popup.stopLoading();
        popup.destroy();
    }

    private void invalidateResultTap() {
        resultTapTime=-10000;
        resultTouchSequence++;
    }

    private void resolveTappedTitle(WebView view,float x,float y) {
        int width=view.getWidth();
        if(width<=0) return;
        String source=view.getUrl();
        int sequence=resultTouchSequence;
        // Submit this while dispatching ACTION_UP, before forwarding the event to
        // Chromium. Leave the touch itself alone so preview and tab clicks still work.
        String script=LensWebFlow.RESULT_LINK_AT_POINT+"("+((double)x/width)+","+((double)y/width)+")";
        view.evaluateJavascript(script,reply -> {
            if(sequence!=resultTouchSequence || !recentResultTap() || !lensResultShown
                || !currentResultsPage(view) || !java.util.Objects.equals(source,view.getUrl())) return;
            try {
                Object result=new org.json.JSONTokener(reply==null?"null":reply).nextValue();
                if(!(result instanceof String link)) return;
                var url=LensWebFlow.clickedResultLink(source,link,true,true);
                if(url!=null) openLensResult(url);
            } catch(org.json.JSONException ignored) { /* No readable website link. */ }
        });
    }

    private void watchLensTransition(WebView view) {
        if(lensWatchScheduled) return;
        lensWatchScheduled=true;
        ui.postDelayed(() -> {
            if(released || view!=web || lensResultShown || lensAttention || !offered) return;
            if(currentUploadPage(view)) return; // the staged-search check handles this page
            showProviderNotice("Google Lens did not return a results page.",
                "Open manual upload",this::openManualUpload);
        },16_000);
    }

    private boolean currentResultsPage(WebView view) {
        return !released && view==web && (offered || injecting) && LensWebFlow.isGoogleResultsPage(view.getUrl());
    }

    private void startAllProbe(WebView view) {
        if(allSelected || allProbing || !currentResultsPage(view)) return;
        allProbing=true;
        probeAll(view,34);
    }

    private void probeAll(WebView view,int remaining) {
        if(released || view!=web) return;
        if(!allProbing || allSelected || !currentResultsPage(view)) { allProbing=false; return; }
        view.evaluateJavascript(LensWebFlow.SELECT_ALL_RESULTS,result -> {
            if(released || view!=web) return;
            if("\"switched\"".equals(result)) {
                allSelected=true;
                allProbing=false;
            } else if(remaining>1 && "\"wait\"".equals(result) && currentResultsPage(view)) {
                ui.postDelayed(() -> probeAll(view,remaining-1),250);
            } else {
                allProbing=false;
                if(currentResultsPage(view) && LensWebFlow.isAiResults(view.getUrl()) && !allSelected)
                    showProviderNotice("Tap All to see the standard Google results.",false);
            }
        });
    }

    private void startAutoUpload(WebView view) {
        if(!autoUpload || probing || injecting || offered || released || view!=web) return;
        if(jpg==null || jpg.length>2_000_000) {
            manualUploadNotice();
            return;
        }
        probing=true;
        probeUpload(view,34);
    }

    private boolean currentUploadPage(WebView view) {
        return !released && view==web && LensWebFlow.isUploadPage(view.getUrl());
    }

    private void probeUpload(WebView view,int remaining) {
        if(!autoUpload || !probing || view!=web || released) return;
        if(!currentUploadPage(view) || offered || injecting) { probing=false; return; }
        view.evaluateJavascript(LensWebFlow.CROP_UPLOAD_SCRIPT+"(null)",result -> {
            if(view!=web || released || !probing) return;
            if(!autoUpload || !currentUploadPage(view) || offered || injecting) {
                probing=false;
                return;
            }
            if("\"ready\"".equals(result)) {
                probing=false;
                autoUpload=false;
                injecting=true;
                String data=android.util.Base64.encodeToString(jpg,android.util.Base64.NO_WRAP);
                view.evaluateJavascript(LensWebFlow.DISMISS_AUTO_LENS_PANEL+LensWebFlow.CROP_UPLOAD_SCRIPT+"('"+data+"')",sent -> {
                    if(view!=web || released || !injecting) return;
                    injecting=false;
                    if("\"delivered\"".equals(sent)) {
                        offered=true;
                        lensAttention=false;
                        watchLensTransition(view);
                        if(currentUploadPage(view)) {
                            showProviderNotice("Google Lens is looking for matches…",false);
                            probeStagedSearch(view,34);
                        }
                    } else if(currentUploadPage(view)) manualUploadNotice();
                });
            } else if("\"wait\"".equals(result) && remaining>1) {
                ui.postDelayed(() -> probeUpload(view,remaining-1),300);
            } else manualUploadNotice();
        });
    }

    private void probeStagedSearch(WebView view,int remaining) {
        if(!offered || !currentUploadPage(view)) return;
        view.requestFocus();
        view.evaluateJavascript(LensWebFlow.SUBMIT_STAGED_CROP+"(false)",result -> {
            if(!offered || !currentUploadPage(view)) return;
            boolean enter="\"enter\"".equals(result);
            if(enter) sendSearchEnter(view);
            if(enter || "\"submitted\"".equals(result)) {
                ui.postDelayed(() -> {
                    if(currentUploadPage(view) && offered && !lensAttention) {
                        if(enter) showProviderNotice("The image is ready, but Google has not opened the results.",
                            "Search uploaded image",() -> retryStagedImage(view));
                        else showStagedFallback();
                    }
                },8_000);
            } else if("\"wait\"".equals(result) && remaining>1) {
                ui.postDelayed(() -> probeStagedSearch(view,remaining-1),300);
            } else if(!lensAttention) {
                showStagedFallback();
            }
        });
    }

    private void retryStagedImage(WebView view) {
        if(!offered || !currentUploadPage(view) || lensAttention) return;
        showProviderNotice("Waiting for Google Lens results…",false);
        view.requestFocus();
        view.evaluateJavascript(LensWebFlow.SUBMIT_STAGED_CROP+"(true)",result -> {
            if(!offered || !currentUploadPage(view) || lensAttention) return;
            if("\"enter\"".equals(result)) sendSearchEnter(view);
            if("\"enter\"".equals(result) || "\"submitted\"".equals(result)) {
                ui.postDelayed(() -> {
                    if(currentUploadPage(view) && !lensAttention) showStagedFallback();
                },8_000);
            } else showStagedFallback();
        });
    }

    private void sendSearchEnter(WebView view) {
        if(!offered || !currentUploadPage(view)) return;
        long time=android.os.SystemClock.uptimeMillis();
        view.dispatchKeyEvent(new KeyEvent(time,time,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ENTER,0));
        if(currentUploadPage(view))
            view.dispatchKeyEvent(new KeyEvent(time,time,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ENTER,0));
    }

    private void showStagedFallback() {
        showProviderNotice("If the image appears in Google's search bar, tap Search or press Enter.",
            "Use manual upload",this::openManualUpload);
    }

    private void manualUploadNotice() {
        autoUpload=false;
        probing=false;
        showProviderNotice("The automatic upload could not start.",
            "Open manual upload",this::openManualUpload);
    }

    private void applyLayout(WebView view,boolean desktop) {
        var settings=view.getSettings();
        settings.setLoadWithOverviewMode(desktop);
        settings.setBuiltInZoomControls(desktop);
        settings.setUserAgentString(LensPageStyle.userAgent(WebSettings.getDefaultUserAgent(context),desktop));
    }

    private void offerDesktopIfNeeded(WebView view) {
        if(released || view!=web || desktopUpload || offered || !LensWebFlow.isUploadPage(view.getUrl())) return;
        view.evaluateJavascript(LensWebFlow.HAS_UPLOAD_CONTROL,present -> {
            if(released || view!=web || desktopUpload || offered || !LensWebFlow.isUploadPage(view.getUrl())) return;
            if(!"true".equals(present)) showProviderNotice(
                "If the mobile page does not show Upload a file, use the desktop upload form. Results stay in this panel.",
                "Use desktop upload form",() -> openLens(true));
        });
    }

    private void checkAccessMessage(WebView view) {
        if(released || view!=web) return;
        String url=view.getUrl();
        if(url==null) return;
        var page=LensWebFlow.googlePage(url);
        if(page==null || !"/search".equals(page.getPath())) return;
        view.evaluateJavascript("""
            (()=> {
              const text=(document.body?.innerText || '').toLowerCase();
              return /you (?:don.t|do not) have access to the uploaded content|non hai accesso ai contenuti caricati/.test(text);
            })();
            """,denied -> {
                if(!released && view==web && "true".equals(denied))
                    showProviderNotice("Google could not access the uploaded crop.",true);
            });
    }

    void release() {
        if(released) return;
        released=true;
        ui.removeCallbacksAndMessages(null);
        clearWeb();
        jpg=null;
        if(thumbnail!=null) thumbnail.setImageDrawable(null);
    }
}
