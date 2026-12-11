package io.github.l0stbyte001.screenscope;

import java.util.List;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;

public final class ModesTest {
    public static void main(String[] args) throws Exception {
        expect(SearchEngine.fromKey(null)==SearchEngine.GOOGLE,"default search engine");
        expect(SearchEngine.fromKey("old-value")==SearchEngine.GOOGLE,"unknown stored search engine");
        expect(SearchEngine.fromKey("BRAVE")==SearchEngine.BRAVE,"stored search engine");
        for(var engine:SearchEngine.values()) {
            var uri=engine.uri("caffè & tea?#");
            expect(uri.getScheme().equals("https") && uri.getFragment()==null,"safe search query URL");
            expect(uri.getRawQuery().endsWith("caff%C3%A8+%26+tea%3F%23"),"encoded search terms");
            expect(engine.navigation(uri.toString(),false)==SearchEngine.Navigation.IN_SHEET,"provider result stays in sheet");
            expect(engine.navigation("https://example.com/result",true)==SearchEngine.Navigation.OPEN_BROWSER,"tapped web result opens externally");
            expect(engine.navigation("https://example.com/redirect",false)==SearchEngine.Navigation.BLOCK,"block automatic redirect off provider");
            expect(engine.navigation("file:///data/example",true)==SearchEngine.Navigation.BLOCK,"no file links");
            expect(engine.navigation("content://io.github.l0stbyte001.screenscope.lens/crop",true)==SearchEngine.Navigation.BLOCK,"no image content access");
            expect(engine.navigation("intent://play.google.com/#Intent;end",true)==SearchEngine.Navigation.BLOCK,"no app intents");
            expect(engine.navigation("https://play.google.com/store/apps",true)==SearchEngine.Navigation.BLOCK,"no store links");
            expect(engine.navigation("https://www.google.com@example.com/",true)==SearchEngine.Navigation.BLOCK,"no misleading user info");
        }
        expect(SearchEngine.GOOGLE.navigation("https://consent.google.com/m",false)==SearchEngine.Navigation.IN_SHEET,"provider consent page");
        expect(SearchEngine.BRAVE.navigation("https://search.brave.com.evil.example/search",false)==SearchEngine.Navigation.BLOCK,"no suffix confusion");
        expect(SearchEngine.BRAVE.navigation("https://search.brave.com:8443/search",false)==SearchEngine.Navigation.BLOCK,"no alternate port");
        expect(SearchEngine.GOOGLE.queryUri("  \n  ")==null,"skip empty OCR");
        expect(SearchEngine.GOOGLE.queryUri("  caffè  ").equals(SearchEngine.GOOGLE.uri("caffè")),"trim OCR outer whitespace");
        expect(SearchEngine.BING.queryUri("😀".repeat(501)).equals(SearchEngine.BING.uri("😀".repeat(500))),"cap without breaking a code point");
        cropTests();
        expect(LensWebFlow.isAiResults("https://www.google.com/search?vsrid=test&udm=50"),"accept Google AI search");
        expect(LensWebFlow.isAiResults("https://www.google.com/aimode"),"accept Google AI path");
        expect(!LensWebFlow.isAiResults("https://www.google.com/search?vsrid=test&udm=26"),"regular Lens page is not AI mode");
        expect(!LensWebFlow.isGoogleResultsPage("https://www.google.com/sorry/index"),"ignore verification pages");
        expect(!LensWebFlow.isGoogleResultsPage("https://consent.google.com/search?udm=50"),"ignore consent pages");
        expect(!LensWebFlow.isGoogleResultsPage("https://example.com/search?udm=50"),"ignore non-Google pages");
        String lensPage=LensWebFlow.landingPage(false);
        expect(lensPage.equals("https://www.google.com/?hl=en"),"automatic search must not request the upload dialog");
        expect(LensWebFlow.landingPage(true).equals("https://www.google.com/?hl=en&olud"),
            "explicit manual upload can request the dialog");
        expect(LensWebFlow.acceptsImage(lensPage,new String[]{"image/*"},false,true),"photo chooser on Google Images");
        expect(LensWebFlow.acceptsImage(lensPage,new String[]{"image/png,.jpg"},false,true),"JPEG member of a combined accept list");
        expect(LensWebFlow.acceptsImage(lensPage,new String[0],false,true),"official upload picker can omit accept");
        expect(!LensWebFlow.acceptsImage(lensPage,new String[]{"image/png"},false,true),"provider only supplies a JPEG");
        expect(!LensWebFlow.acceptsImage(lensPage,new String[]{"video/*"},false,true),"not an image chooser");
        expect(!LensWebFlow.acceptsImage(lensPage,null,true,true),"not a capture");
        expect(!LensWebFlow.acceptsImage(lensPage,null,false,false),"only file open modes");
        for(String page:List.of("https://www.google.com/search?vsrid=fixture","https://www.google.com/sorry/index",
            "https://consent.google.com/m","https://lens.google.com/imghp","http://www.google.com/imghp",
            "https://www.google.com.evil.example/imghp","https://example.org@www.google.com/imghp",
            "https://www.google.com:444/imghp")) {
            expect(!LensWebFlow.acceptsImage(page,null,false,true),"block unexpected crop origin/page: "+page);
        }
        var webViewAgent="Mozilla/5.0 (Linux; Android 17; Pixel 10; wv) AppleWebKit/537.36 Version/4.0 Chrome/145.0.0.0 Mobile Safari/537.36";
        var mobile=LensPageStyle.userAgent(webViewAgent,false);
        expect(mobile.contains("Android 17") && mobile.contains(" Mobile") && !mobile.contains("; wv")
            && !mobile.contains("Version/4.0"),"mobile Lens results user agent");
        var manual=LensPageStyle.userAgent(webViewAgent,true);
        expect(manual.contains("X11; Linux x86_64") && !manual.contains(" Mobile"),"desktop manual fallback only");
        expect(LensWebFlow.isVisualResults("https://www.google.com/search?hl=en&vsrid=fixture"),"recognized Google visual results");
        expect(LensWebFlow.isGoogleResultsPage("https://lens.google.com/search?vsrid=fixture"),"official Lens result host");
        expect(!LensWebFlow.isAiResults("https://lens.google.com/search?vsrid=fixture&udm=50"),"do not drive AI tabs on the Lens host");
        expect(!LensWebFlow.isVisualResults("https://consent.google.com/search?vsrid=fixture"),"consent cannot be a visual result");
        expect(!LensWebFlow.isGoogleResultsPage("https://lens.google.com/search?q=cat"),"Lens host requires evidence of a visual query");
        expect(!LensWebFlow.isVisualResults("https://www.google.com/search?q=cat"),"do not reload a text query as a Lens result");
        expect(!LensWebFlow.isVisualResults("https://elsewhere.example/search?vsrid=fixture"),"do not reload an unrelated site");
        var resultPage="https://www.google.com/search?vsrid=fixture";
        expect(LensWebFlow.appPromotion("market://details?id=com.google"),"block market URIs");
        expect(LensWebFlow.appPromotion("https://play.google.com/store/apps/details?id=com.google"),"block Play Store navigation");
        expect(LensWebFlow.appPromotion("intent://lens#Intent;scheme=googlelens;end"),"block app intents");
        expect(LensWebFlow.resultPreviewPopup("https://www.google.com/imgres?imgurl=https%3A%2F%2Fexample.com%2Fphone.jpg"),
            "Google image previews stay in the results sheet");
        expect(LensWebFlow.resultPreviewPopup(resultPage), "Google result tab stays in the results sheet");
        for(String target : new String[]{"https://example.com/imgres","https://www.google.com/?olud",
            "https://consent.google.com/imgres","https://www.google.com/url?q=https%3A%2F%2Fexample.com",
            "https://play.google.com/store","intent://store"}) {
            expect(!LensWebFlow.resultPreviewPopup(target), "Only an official result page or preview may load in the sheet");
        }
        expect(LensWebFlow.clickedResultLink(LensWebFlow.landingPage(false),"https://support.example.com/",true,true)==null,
            "do not open links from the upload page");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://play.google.com/store",true,true)==null,
            "never open the Play Store");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://example.com/",true,false)==null,
            "automatic redirects never leave the panel");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://example.com/",true,true).toString().equals("https://example.com/"),
            "tapped result opens directly in the browser");
        expect(LensWebFlow.clickedResultLink("https://www.google.com/search?q=all","https://example.com/",true,true)!=null,
            "a result tab does not need to preserve the visual token after a Lens result was shown");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://example.com/",false,true)==null,
            "initial Google navigation cannot launch external links");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://www.google.com/search?vsrid=test",true,true)==null,
            "search tabs stay in the panel");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://www.google.com/url?q=https%3A%2F%2Fexample.com%2Farticle",true,true)
            .toString().equals("https://example.com/article"),"unwrap Google result link before opening");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://www.google.com/url?url=https%3A%2F%2Fexample.com%2F%3Fa%3D1%26b%3D2",true,true)
            .toString().equals("https://example.com/?a=1&b=2"),"preserve query values on wrapped URL");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://www.google.com/url?q=intent%3A%2F%2Fexample.com",true,true)==null,
            "a wrapped app scheme cannot escape");
        expect(LensWebFlow.clickedResultLink(resultPage,"https://www.google.com/url?q=https%3A%2F%2Fplay.google.com%2Fstore",true,true)==null,
            "a wrapped store link cannot escape");
        var videoIntent="intent://www.youtube.com/watch?v=fixture#Intent;scheme=https;package=com.google.android.youtube;";
        var webFallback="S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3Dfixture;end";
        expect(LensWebFlow.clickedResultLink(resultPage,videoIntent+webFallback,true,true)
            .toString().equals("https://m.youtube.com/watch?v=fixture"),"YouTube app intent opens only the website fallback");
        expect(LensWebFlow.clickedResultLink(resultPage,videoIntent+webFallback,true,false)==null,
            "an automatic YouTube intent cannot open a browser");
        for(String unsafe : new String[]{"end","S.browser_fallback_url=https%3A%2F%2Fplay.google.com%2Fstore;end",
            "S.browser_fallback_url=javascript%3Aalert%281%29;end","S.browser_fallback_url=%;end"}) {
            expect(LensWebFlow.clickedResultLink(resultPage,videoIntent+unsafe,true,true)==null,"block store and intent-only results");
        }
        var relay=new LensLinkRedirect();
        String intermediate="https://www.google.com/local_url?opaque=1";
        String external="https://www.youtube.com/watch?v=fixture";
        expect(!relay.arm(resultPage,intermediate,false,0),"automatic Google navigation cannot arm a handoff");
        expect(relay.take(resultPage,external,true,true,15)==null,"no external redirect without a prior tap");
        expect(relay.arm(resultPage,intermediate,true,0),"tap on an opaque Google result link");
        var target=relay.take(resultPage,external,true,true,15);
        expect(target!=null && target.destination().toString().equals(external)
            && target.source().equals(resultPage),"same tapped result can redirect to a gestureless website");
        expect(relay.take(resultPage,external,true,true,20)==null,"handoff can be used once");
        expect(relay.arm(resultPage,intermediate,true,100),"arm for a client-side redirect");
        relay.pageStarted(intermediate);
        expect(relay.take(intermediate,external,false,true,130)!=null,"allow a navigation from the exact committed Google intermediate");
        expect(relay.arm(resultPage,intermediate,true,0),"arm for unrelated background calls");
        expect(relay.take(resultPage,external,false,true,10)==null,"a gestureless external navigation with no matching redirect is blocked");
        expect(relay.arm(resultPage,intermediate,true,0),"arm with a deadline");
        expect(relay.take(resultPage,external,true,true,3501)==null,"late redirects are blocked");
        expect(relay.arm(resultPage,intermediate,true,20),"arm before another page starts");
        relay.pageStarted("https://www.google.com/search?q=unrelated");
        expect(relay.take(intermediate,external,true,true,30)==null,"an unrelated navigation clears the handoff");
        expect(relay.arm(resultPage,intermediate,true,0),"arm before store redirect");
        expect(relay.take(resultPage,"https://play.google.com/store/apps",true,true,10)==null,"never launch the store");
        expect(!relay.arm(resultPage,"https://www.google.com/imgres?imgurl=https://example.com/image.jpg",true,0),
            "image previews remain inside Lens");
        expect(!relay.arm(LensWebFlow.landingPage(false),intermediate,true,0),"upload cannot arm a link");
        expect(!relay.arm(resultPage,"https://consent.google.com/",true,0),"consent cannot arm a link");
        expect(relay.arm(resultPage,intermediate,true,0),"arm for a second Google hop");
        String next="https://www.google.com/aclk?opaque=2";
        expect(relay.advance(resultPage,next,true,10),"follow a server redirect to another Google hop");
        expect(relay.take(next,external,true,true,20)!=null,"resolve the external redirect after two Google hops");
        var restore=new OneTimeResume<String>();
        restore.put("old","old screen",200);
        restore.put("new","same screenshot",300);
        restore.clear("old");
        expect(restore.take("old",100)==null,"older QR callback cannot replace a current screenshot");
        expect("same screenshot".equals(restore.take("new",101)) && restore.take("new",102)==null,"QR return consumes the snapshot once");
        restore.put("late","expired screen",200);
        expect(restore.take("late",200)==null,"expired snapshot is discarded");
        textIntelTests();
        badgeTests();
        var lines=List.of("Take the blue train","to the old town");
        expect(TextRange.between(new TextRange.Hit(0,10),new TextRange.Hit(0,10),lines)
            .extract(lines).equals("blue"),"word snapped");
        expect(TextRange.between(new TextRange.Hit(1,8),new TextRange.Hit(0,10),lines)
            .extract(lines).equals("blue train\nto the old"),"reverse selection across lines");
        expect(QrPayload.parse("https://example.com/a?q=b").web()!=null,"web URL");
        for(String bad:List.of("javascript:alert(1)","intent://example.com","file:///etc/hosts",
            "https://safe.com@other.example","https://example.com:70000","https://exa mple.com",
            "https://example.com/\u202eabc","tel:+123","not a URL"))
            expect(QrPayload.safeWeb(bad)==null,"blocked "+bad);
        String wifi="WIFI:T:WPA;S:Cafe\\; Upstairs;P:password123;H:true;;";
        var parsed=QrPayload.parse(wifi);
        expect(parsed.usableWifi() && parsed.wifi().getSsid().equals("Cafe; Upstairs") && parsed.wifi().isHidden(),"Wi-Fi escape and hidden");
        expect(QrPayload.parse("WIFI:T:nopass;S:Public;;").usableWifi(),"open network");
        expect(!QrPayload.parse("WIFI:T:WEP;S:Old;P:password123;;").usableWifi(),"unsupported security");
        expect(!QrPayload.parse("WIFI:T:WPA;S:Broken;P:short;;").usableWifi(),"invalid passphrase");
        expect(QrPayload.parse(wifi).raw().equals(wifi),"raw preserved");
        for(String text:List.of("https://example.org/a",wifi,"plain sample")) {
            int side=280;
            var grid=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,side,side);
            for(boolean inverted:new boolean[]{false,true}) {
                int[] pixels=new int[side*side];
                for(int y=0;y<side;y++) for(int x=0;x<side;x++)
                    pixels[y*side+x]=(grid.get(x,y)^inverted)?0xff000000:0xffffffff;
                expect(QrImageDecoder.decode(side,side,pixels).equals(text),"QR pixel roundtrip");
            }
        }
        System.out.println("Mode checks passed: crop handles and coordinates, text ranges, search engine routing, Lens picker restrictions, QR pixel decoding, safe URL and Wi-Fi classification.");
    }
    private static void textIntelTests() {
        var found=TextFind.find(List.of("caffè CAFFÈ caffeina","Il caffè, decaffeinato"),"caffè");
        expect(found.count()==3 && found.lines().get(0).equals(List.of(new TextFind.Span(0,5),new TextFind.Span(6,11))),
            "substring search, case folding, and every occurrence");
        expect(TextFind.find(List.of("tea teapot téa Tea tea"),"tea").count()==4,"partial matches and case folding");
        expect(TextFind.find(List.of("Swiss swissness SWISS"),"swis").count()==3,"swis matches Swiss as a substring");
        expect(TextFind.find(List.of("C++ and C#"),"C++").count()==1,"literal regex punctuation");
        expect(TextFind.find(List.of("anything")," ").count()==0,"empty find");
        var hits=TextIntel.scan("Scrivi a mario.rossi+news@example.it (o mario.rossi+news@example.it).\n"
            +"Cell: +39 333 123 4567\nTelefono: 02 12345678\n"
            +"Il codice di verifica è 473810\nYour OTP: 82 31 76\nA9BC12 is your security code\n"
            +"https://www.example.org/page(1). e www.example.it/contatti.");
        expect(count(hits,TextIntel.Kind.EMAIL)==1,"email detection and duplicates");
        expect(count(hits,TextIntel.Kind.PHONE)==2,"international and local phone detection");
        expect(count(hits,TextIntel.Kind.OTP)==3 && contains(hits,TextIntel.Kind.OTP,"823176") &&
            contains(hits,TextIntel.Kind.OTP,"A9BC12"),"labeled OTPs, including spacing and alphanumeric");
        expect(count(hits,TextIntel.Kind.LINK)==2 &&
            hits.stream().anyMatch(x->x.link()!=null && x.link().toString().equals("https://www.example.org/page(1)")) &&
            hits.stream().anyMatch(x->x.link()!=null && x.link().toString().equals("https://www.example.it/contatti")),
            "links, punctuation trimming and added HTTPS");
        var incidental=TextIntel.scan("2026-12-10\nOrdine: 3331234567\n123456\n"
            +"Card: 4111 1111 1111 1111\nhttps://public.example@somewhere.example/");
        expect(incidental.isEmpty(),"dates, order numbers, unlabeled short codes, PANs and deceptive links");
        expect(contains(TextIntel.scan("Your one-time code:\n2149"),TextIntel.Kind.OTP,"2149"),"OCR label and OTP on neighboring lines");
        expect(TextIntel.scan("https://example.org/?value=foo@example.com").size()==1,"no spurious email inside URL");
        expect(contains(TextIntel.scan("Visita esempio.it/contatti."),TextIntel.Kind.LINK,"esempio.it/contatti"),"bare web links");
        expect(TextIntel.scan("Scrivi a foo@example.com.").size()==1,"no spurious link inside email");
        for(String line : List.of("123456 è il tuo codice di verifica.", "123456è il tuo codice di verifica.",
                                   "123456èil tuo codice di verifica.", "123 456È il tuo codice di verifica.",
                                   "123456e\u0300 il tuo codice di verifica.")) {
            var page=TextIntel.indexPage(List.of(line));
            expect(page.actions().size()==1 && page.actions().get(0).hit().kind()==TextIntel.Kind.OTP
                && page.actions().get(0).hit().value().equals("123456"),"copy only the OTP despite missing OCR spacing");
            var badge=page.badges().get(0);
            expect(badge.start()==0 && line.substring(badge.start(),badge.end()).replace(" ","").equals("123456"),
                "OTP badge ends before the joined sentence");
        }
        for(String line : List.of("123456è il tuo ordine.", "123456789è il tuo codice di verifica.",
                                   "123 456789è il tuo codice di verifica.", "ID123456è il tuo codice di verifica.",
                                   "123456è il tuo codice di verificato.",
                                   "https://example.org/123456è il tuo codice di verifica.")) {
            expect(count(TextIntel.scan(line),TextIntel.Kind.OTP)==0,"do not extract code from unrelated or oversized tokens");
        }
        System.out.println("OCR text tests passed: substring highlights, email, phone, OTP and safe link actions.");
    }
    private static void badgeTests() {
        var lines=List.of("https://a.example.org https://b.example.org",
            "mario@example.org luisa@example.org mario@example.org",
            "Tel +39 333 123 4567",
            "Tel +39 347 456 7890",
            "OTP 482171", "OTP 621812", "https://a.example.org");
        var result=TextIntel.indexPage(lines);
        expect(result.actions().stream().map(TextIntel.Action::number).toList().equals(List.of(1,2,1,2,1,2,1,2)),
            "chips are independently numbered by type");
        var ids=result.badges().stream().map(TextIntel.Badge::number).toList();
        expect(ids.equals(List.of(1,2,1,2,1,1,2,1,2,1)),"duplicate occurrences use the same ordinal");
        expect(result.badges().get(0).kind()==TextIntel.Kind.LINK && result.badges().get(2).kind()==TextIntel.Kind.EMAIL,
            "the same number can identify different colored categories");
        expect(java.util.Arrays.stream(TextIntel.Kind.values()).map(kind -> kind.badgeColor).distinct().count()==4,
            "each OCR category uses a distinct badge color");
        for(var badge:result.badges()) {
            String span=lines.get(badge.line()).substring(badge.start(),badge.end());
            expect(!span.isBlank(),"badge points to visible OCR text");
        }
        expect(result.badges().get(6).line()==3,"phone mapped back to its own line");
        expect(result.badges().get(7).line()==4 && result.badges().get(7).start()==4,"OTP badge points to the code, not its label");
        var singles=TextIntel.indexPage(List.of("a@example.org","https://example.org","Tel +39 333 123 4567","OTP 482171"));
        expect(singles.actions().stream().allMatch(action -> action.number()==0),"each singleton has an unnumbered action marker");
        expect(singles.badges().size()==4 && singles.badges().stream().allMatch(badge -> badge.number()==0),
            "all four singleton categories receive on-image dots, never the number zero");
        expect(singles.badges().stream().map(TextIntel.Badge::kind).toList().equals(
            List.of(TextIntel.Kind.EMAIL,TextIntel.Kind.LINK,TextIntel.Kind.PHONE,TextIntel.Kind.OTP)),
            "singleton dots use their corresponding type colors");
        var mixed=TextIntel.indexPage(List.of("a@example.org https://a.example.org https://b.example.org",
            "a@example.org"));
        expect(mixed.badges().stream().map(TextIntel.Badge::number).toList().equals(List.of(0,1,2,0)),
            "singleton dots coexist with numbered types; repeated copies keep a shared marker");
    }

    private static long count(List<TextIntel.Hit> hits,TextIntel.Kind kind) {
        return hits.stream().filter(x -> x.kind()==kind).count();
    }
    private static boolean contains(List<TextIntel.Hit> hits,TextIntel.Kind kind,String value) {
        return hits.stream().anyMatch(x -> x.kind()==kind && x.value().equals(value));
    }

    private static void cropTests() {
        var box=new CropBox(20,30,120,110);
        var frame=new CropBox(0,0,180,180);
        int[] handles={CropBox.LEFT|CropBox.TOP,CropBox.TOP,CropBox.RIGHT|CropBox.TOP,CropBox.RIGHT,
            CropBox.RIGHT|CropBox.BOTTOM,CropBox.BOTTOM,CropBox.LEFT|CropBox.BOTTOM,CropBox.LEFT};
        float[][] points={{20,30},{70,30},{120,30},{120,70},{120,110},{70,110},{20,110},{20,70}};
        for(int i=0;i<handles.length;i++) {
            int hit=box.hit(points[i][0],points[i][1],12);
            expect(hit==handles[i],"edge or corner "+i);
            var resized=box.adjusted(hit,8,7,frame,18);
            expect(resized.l()==20+((hit&CropBox.LEFT)!=0?8:0) &&
                resized.r()==120+((hit&CropBox.RIGHT)!=0?8:0) &&
                resized.t()==30+((hit&CropBox.TOP)!=0?7:0) &&
                resized.b()==110+((hit&CropBox.BOTTOM)!=0?7:0),"only touched edges move "+i);
        }
        var safe=new CropBox(8,20,172,160);
        expect(new CropBox(20,66,120,110).anchorActions(safe,70,24,3)
            .equals(new CropBox.Anchor(50,39)),"toolbar is above and right-aligned");
        expect(box.anchorActions(safe,70,24,3).equals(new CropBox.Anchor(50,33)),
            "toolbar tucks below crop edge when header leaves no room");
        expect(new CropBox(0,1,25,60).anchorActions(safe,100,24,3).equals(new CropBox.Anchor(8,20)),
            "toolbar clamps to the upper-left safe boundary");
        expect(new CropBox(140,179,180,180).anchorActions(safe,70,24,3).equals(new CropBox.Anchor(102,136)),
            "toolbar clamps above the bottom controls and inside the right inset");
        expect(box.anchorClear(safe,60,24,4).equals(new CropBox.Anchor(40,114)),
            "Clear centered just under the crop");
        expect(new CropBox(20,115,120,155).anchorClear(safe,60,24,4).equals(new CropBox.Anchor(40,127)),
            "Clear tucks inside when the lower edge is near the mode bar");
        expect(new CropBox(30,80,90,100).anchorSelectedLine(safe,50,24,4).equals(new CropBox.Anchor(35,52)),
            "Copy centered above the focused line");
        expect(new CropBox(30,25,90,40).anchorSelectedLine(safe,50,24,4).equals(new CropBox.Anchor(35,44)),
            "Copy avoids the header by falling below the line");
        expect(box.hit(70,70,12)==CropBox.MOVE,"inside moves");
        expect(box.hit(174,172,12)==CropBox.NONE,"outside starts new lasso");
        expect(box.adjusted(CropBox.MOVE,500,-500,frame,18).equals(new CropBox(80,0,180,80)),"move clamps to preview bounds");
        expect(box.adjusted(CropBox.LEFT|CropBox.TOP,300,300,frame,30).equals(new CropBox(90,80,120,110)),"resize clamps to minimum");
        expect(box.adjusted(CropBox.RIGHT|CropBox.BOTTOM,300,300,frame,30).equals(new CropBox(20,30,180,180)),"resize clamps to preview bounds");
        expect(new CropBox(20,30,80,70).pixels(new CropBox(0,10,100,110),200,400)
            .equals(new CropBox.Pixels(40,80,120,160)),"crop maps through image scale and letterbox");
        expect(new CropBox(25,25,75,75).remap(new CropBox(0,0,100,100),new CropBox(10,20,210,220))
            .equals(new CropBox(60,70,160,170)),"crop reprojects across view resize");
    }
    private static void expect(boolean good,String test) { if(!good) throw new AssertionError(test); }
}
