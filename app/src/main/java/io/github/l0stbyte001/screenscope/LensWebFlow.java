package io.github.l0stbyte001.screenscope;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

final class LensWebFlow {
    private LensWebFlow() {}
    static final String GOOGLE_SEARCH="https://www.google.com/?hl=en";
    static final String GOOGLE_LENS_UPLOAD="https://www.google.com/?hl=en&olud";

    static String landingPage(boolean manualUpload) {
        return manualUpload?GOOGLE_LENS_UPLOAD:GOOGLE_SEARCH;
    }
    private static final Set<String> GOOGLE_HOSTS=Set.of("www.google.com","lens.google.com","consent.google.com");

    static boolean acceptsImage(String page,String[] types,boolean capture,boolean openMode) {
        if(capture || !openMode || !isUploadPage(page)) return false;
        if(types==null || types.length==0) return true;
        for(String type:types) if(type!=null) {
            for(String raw:type.split(",")) {
                String mime=raw.trim().toLowerCase(Locale.ROOT);
                if(mime.isEmpty() || "image/*".equals(mime) || "image/jpeg".equals(mime)
                    || ".jpeg".equals(mime) || ".jpg".equals(mime)) return true;
            }
        }
        return false;
    }

    static boolean isUploadPage(String page) {
        URI uri=googlePage(page);
        if(uri==null || !"www.google.com".equals(uri.getHost())) return false;
        return "/imghp".equals(uri.getPath()) || "/".equals(uri.getPath());
    }

    static boolean isGoogleResultsPage(String page) {
        URI uri=googlePage(page);
        if(uri==null) return false;
        if("lens.google.com".equals(uri.getHost())) return isVisualResults(page);
        return "www.google.com".equals(uri.getHost()) &&
            Set.of("/search","/aimode","/ai").contains(uri.getPath());
    }

    static boolean isAiResults(String page) {
        if(!isGoogleResultsPage(page)) return false;
        URI uri=URI.create(page);
        if(!"www.google.com".equals(uri.getHost())) return false;
        if(!"/search".equals(uri.getPath())) return true;
        String query=uri.getRawQuery();
        if(query!=null) for(String param:query.split("&")) if("udm=50".equals(param)) return true;
        return false;
    }

    // Use Google's own tab rather than constructing a new query or sending the crop twice.
    static final String SELECT_ALL_RESULTS="""
        (() => {
          if (location.origin!=='https://www.google.com' ||
              !['/search','/aimode','/ai'].includes(location.pathname) ||
              window.__screenScopeAllSelected) return 'stop';
          const current=new URL(location.href);
          const mode=current.searchParams.get('udm');
          const visualId=current.searchParams.get('vsrid');
          const aiRoute=location.pathname!=='/search' || mode==='50';
          const name=el=>(el.getAttribute('aria-label') || el.textContent || '').trim().toLowerCase();
          const active=el=>el.getAttribute('aria-selected')==='true' ||
              ['page','true'].includes(el.getAttribute('aria-current'));
          const visible=el=>{
            if(el.closest('[hidden],[aria-hidden="true"]')) return false;
            const r=el.getBoundingClientRect(), x=r.left+r.width/2, y=r.top+r.height/2;
            if(!r.width || !r.height || x<0 || y<0 || x>=innerWidth || y>=innerHeight) return false;
            const hit=document.elementFromPoint(x,y);
            return hit===el || (hit && el.contains(hit));
          };
          const nav='nav,[role="navigation"],[role="tablist"],#hdtb,#hdtb-sc';
          const entries=[...document.querySelectorAll('a,button,[role="tab"]')];
          const namedAi=entries.filter(el=>['ai mode','modalità ai'].includes(name(el)) &&
              el.closest(nav) && visible(el));
          const activeAi=namedAi.some(active);
          if(!aiRoute && !activeAi) return 'wait';
          for(const el of entries) {
            if(!['all','tutti'].includes(name(el)) || !visible(el) || active(el) ||
                el.disabled || el.getAttribute('aria-disabled')==='true') continue;
            const scope=el.closest(nav);
            const href=el.getAttribute('href');
            if(href && !href.startsWith('#')) {
              let target;
              try { target=new URL(href,location.href); } catch { continue; }
              if(target.origin!==location.origin || target.pathname!=='/search' ||
                 target.searchParams.get('udm')==='50' || !target.search ||
                 (visualId && target.searchParams.get('vsrid')!==visualId)) continue;
              if(!scope && !(aiRoute && namedAi.length)) continue;
            } else if(!scope) continue;
            window.__screenScopeAllSelected=true;
            el.click();
            return 'switched';
          }
          return 'wait';
        })();
        """;

    static boolean isVisualResults(String page) {
        URI uri=googlePage(page);
        if(uri==null || !"/search".equals(uri.getPath()) || uri.getRawQuery()==null
            || !Set.of("www.google.com","lens.google.com").contains(uri.getHost())) return false;
        for(String param:uri.getRawQuery().split("&")) {
            if(param.startsWith("vsrid=") && param.length()>6) return true;
        }
        return false;
    }

    static final String HAS_UPLOAD_CONTROL="""
        (()=> [...document.querySelectorAll('button,[role="button"],label')].some(el => {
          const label=(el.getAttribute('aria-label') || el.textContent || '').trim().toLowerCase();
          if (!['upload a file','carica un file'].includes(label)) return false;
          const box=el.getBoundingClientRect();
          return box.height > 0 && box.width > 0;
        }))();
        """;

    // Google can surface its legacy Lens uploader independently of ScreenScope. In automatic
    // mode close only that exact dialog as soon as its genuine Close button is actionable.
    static final String DISMISS_AUTO_LENS_PANEL="""
        (() => {
          function validPage() {
            return location.origin==='https://www.google.com' && location.pathname==='/';
          }
          if (!validPage() || !document.documentElement) return;
          if (window.__screenScopeLensGuard) { window.__screenScopeLensGuard(); return; }
          const selector='c-wiz[jsname="NctdXc"][jscontroller="ZaKEod"]';
          let lastClose, attempts=0, deadline;
          function stop() {
            observer.disconnect();
            clearInterval(timer);
            clearTimeout(deadline);
            delete window.__screenScopeLensGuard;
          }
          function visible(el) {
            if (!el || el.closest('[hidden],[aria-hidden="true"]')) return false;
            const r=el.getBoundingClientRect(), style=getComputedStyle(el);
            return r.width>0 && r.height>0 && style.visibility==='visible' && style.opacity!=='0';
          }
          function closeEarly() {
            if (!validPage() || window.__screenScopeCropSubmitted) { stop(); return; }
            const panel=[...document.querySelectorAll(selector)].find(el => {
              const title=el.querySelector('h1');
              return visible(title) && title.textContent.trim().toLowerCase()==='search any image with google lens';
            });
            if (!panel) { lastClose=null; return; }
            const button=panel.querySelector('button[jsname="tqp7ud"][aria-label="Close"]');
            if (attempts>=3 || button===lastClose || !visible(button) || button.disabled) return;
            const r=button.getBoundingClientRect(), x=r.left+r.width/2, y=r.top+r.height/2;
            if (x<0 || y<0 || x>=innerWidth || y>=innerHeight) return;
            const hit=document.elementFromPoint(x,y);
            if (hit!==button && (!hit || !button.contains(hit))) return;
            lastClose=button;
            attempts++;
            button.click();
          }
          const observer=new MutationObserver(closeEarly);
          observer.observe(document.documentElement,{
            childList:true,subtree:true,characterData:true,attributes:true,
            attributeFilter:['class','style','hidden','aria-hidden','open','disabled']
          });
          const timer=setInterval(closeEarly,80);
          window.__screenScopeLensGuard=() => {
            clearTimeout(deadline);
            deadline=setTimeout(stop,18000);
            closeEarly();
          };
          window.__screenScopeLensGuard();
        })();
        """;

    // Send only the in-memory crop to the existing search box paste handler. This does not
    // use Android's clipboard and does not press the Lens camera or open its upload dialog.
    static final String CROP_UPLOAD_SCRIPT="""
        ((jpeg) => {
          if (location.origin !== 'https://www.google.com' ||
              !['/', '/imghp'].includes(location.pathname) ||
              window.__screenScopeCropDelivered) return 'unavailable';
          const form = document.querySelector('form[role="search"][action="/search"]');
          const field = form?.querySelector('textarea[name="q"],input[name="q"]');
          const box = field?.closest('[jsname="gLFyf"][jsaction*="paste:"]');
          if (!box || field.value.trim()) return 'wait';
          const r=field.getBoundingClientRect();
          const x=r.left+r.width/2, y=r.top+r.height/2;
          if (!r.width || !r.height || x<0 || y<0 || x>=innerWidth || y>=innerHeight ||
              document.elementFromPoint(x,y)!==field) return 'wait';
          if (jpeg === null) return 'ready';
          try {
            const bytes=Uint8Array.from(atob(jpeg), c => c.charCodeAt(0));
            if (!bytes.length) return 'unavailable';
            const payload=new DataTransfer();
            payload.items.add(new File([bytes], 'screenscope-crop.jpg', {type:'image/jpeg'}));
            const event=new ClipboardEvent('paste',{clipboardData:payload,bubbles:true,cancelable:true});
            if (event.clipboardData?.files.length!==1) return 'unavailable';
            window.__screenScopeCropDelivered=true;
            field.dispatchEvent(event);
            return 'delivered';
          } catch(error) {
            return window.__screenScopeCropDelivered ? 'delivered' : 'unavailable';
          }
        })
        """;

    // Act once, only when there is visual-search state after the crop was supplied. Google can
    // keep the image in page state rather than a form field, so use its Search control or Enter.
    static final String SUBMIT_STAGED_CROP="""
        ((retry = false) => {
          if (location.origin !== 'https://www.google.com' ||
              !['/', '/imghp'].includes(location.pathname) ||
              !window.__screenScopeCropDelivered) return 'stop';
          const previous=window.__screenScopeCropSubmitted;
          if (previous && (!retry || previous!=='enter')) return 'stop';
          const form=document.querySelector('form:is([action="/search"],[action="https://www.google.com/search"])');
          if (!form) return 'wait';
          // Attaching an image can replace the original search box with a different composer.
          // The post-upload step must not depend on the old composer's paste listener.
          const editorSelector='textarea[name="q"],input[name="q"],textarea[aria-label="Search"],[contenteditable="true"][role="textbox"]';
          function rendered(el) {
            if(!el || !el.getClientRects().length || el.closest('[hidden],[aria-hidden="true"]')) return false;
            const r=el.getBoundingClientRect();
            const style=getComputedStyle(el);
            return r.width>0 && r.height>0 && style.visibility==='visible' && style.opacity!=='0';
          }
          function visible(el) {
            if(!rendered(el)) return false;
            const r=el.getBoundingClientRect(), x=r.left+r.width/2, y=r.top+r.height/2;
            if(x<0 || y<0 || x>=innerWidth || y>=innerHeight) return false;
            const hit=document.elementFromPoint(x,y);
            return hit===el || (hit && el.contains(hit));
          }
          const token=form.querySelector('input[type="hidden"][name="vsrid"]');
          const remove=[...form.querySelectorAll('button,[role="button"]')].some(el => {
            const name=(el.getAttribute('aria-label') || el.getAttribute('title') || '').trim().toLowerCase();
            return ['remove image','remove uploaded image','clear image','rimuovi immagine','rimuovi l’immagine',"rimuovi l'immagine"].includes(name) &&
                 rendered(el);
          });
          const preview=[...form.querySelectorAll('img')].some(img =>
              /^(blob:|data:image\\/)/i.test(img.currentSrc || img.src || '') &&
              img.complete && img.naturalWidth>0 && rendered(img));
          const busy=[...form.querySelectorAll('[aria-busy="true"],[role="progressbar"]')].some(rendered);
          if (busy || !(token?.value || remove || preview)) return 'wait';
          // The web page sometimes opens its old upload UI after accepting the crop. Close
          // only that exact Lens panel and only after the actual image is staged behind it.
          const panel=form.querySelector('c-wiz[jsname="NctdXc"][jscontroller="ZaKEod"]');
          const heading=panel?.querySelector('h1');
          if (rendered(heading) && heading.textContent.trim().toLowerCase()==='search any image with google lens') {
            const close=panel.querySelector('button[jsname="tqp7ud"][aria-label="Close"]');
            if (visible(close) && !window.__screenScopeLensPanelClosed) {
              window.__screenScopeLensPanelClosed=true;
              close.click();
              return 'wait';
            }
            return 'wait';
          }
          const editor=[...form.querySelectorAll(editorSelector)].find(visible);
          if (editor && (editor.value ?? editor.textContent ?? '').trim()) return 'wait';
          const control=[...form.querySelectorAll('input[type="submit"],button,[role="button"]')].find(el => {
            const name=(el.getAttribute('aria-label') || el.value || el.textContent || '').trim().toLowerCase();
            return (el.name==='btnK' || ['search','google search','cerca','cerca con google'].includes(name)) &&
                !el.disabled && el.getAttribute('aria-disabled')!=='true' && visible(el);
          });
          // The normal path uses the focused editor. On an explicit retry, prefer a visible
          // Search button on the same staged image; never paste or choose the file again.
          if (retry && control) {
            window.__screenScopeCropSubmitted='button';
            control.click();
            return 'submitted';
          }
          if (editor) {
            editor.focus({preventScroll:true});
            if (document.activeElement===editor) {
              window.__screenScopeCropSubmitted=retry?'retry':'enter';
              return 'enter';
            }
          }
          if (!control) return 'wait';
          window.__screenScopeCropSubmitted='button';
          control.click();
          return 'submitted';
        })
        """;

    static boolean appPromotion(String value) {
        if(value==null) return false;
        try {
            URI uri=URI.create(value);
            String scheme=uri.getScheme();
            String host=uri.getHost();
            if(scheme!=null && Set.of("intent","market","googleapp","googlelens","android-app")
                .contains(scheme.toLowerCase(Locale.ROOT))) return true;
            return "play.google.com".equalsIgnoreCase(host) || "market.android.com".equalsIgnoreCase(host)
                || "play.app.goo.gl".equalsIgnoreCase(host);
        } catch(IllegalArgumentException ignored) { return false; }
    }

    // Resolve the element under a real Android touch. This does not depend on Google
    // delivering a DOM click, retaining its gesture flag, or allowing target=_blank.
    static final String RESULT_LINK_AT_POINT="""
        ((xFraction,yInViewWidths) => {
          if (!['https://www.google.com','https://lens.google.com'].includes(location.origin) ||
              !['/search','/aimode','/ai'].includes(location.pathname)) return null;
          const viewport=window.visualViewport;
          const width=viewport?.width || innerWidth;
          const x=xFraction*width, y=yInViewWidths*width;
          if(x<0 || y<0 || x>=width || y>=(viewport?.height || innerHeight)) return null;
          const hit=document.elementFromPoint(x,y);
          if(!hit) return null;
          const internal=['www.google.com','lens.google.com','consent.google.com'];
          const candidates='a,[role="link"],[tabindex][data-href],[tabindex][data-url]';
          for(let node=hit;node;node=node.parentElement) {
            if(node.matches('button,input,select,textarea,video,img')) return null;
            if(!node.matches(candidates)) {
              if(node.matches('[role="button"]')) return null;
              continue;
            }
            const attrs=['href','data-href','data-url','data-link','data-dest-url'];
            for(const attr of attrs) {
              const raw=node.getAttribute(attr);
              if(!raw || raw.startsWith('#')) continue;
              if(raw.startsWith('intent://')) return raw;
              let url;
              try { url=new URL(raw,location.href); } catch { continue; }
              if(!['https:','http:'].includes(url.protocol) || url.username || url.password) continue;
              if(internal.includes(url.hostname) &&
                 (url.origin!=='https://www.google.com' || url.pathname!=='/url')) return null;
              return url.href;
            }
          }
          return null;
        })
        """;

    /** Only a user-tapped website result leaves the Lens panel, never its internal navigation. */
    static URI clickedResultLink(String current,String target,boolean showingLensResults,boolean userGesture) {
        if(!showingLensResults || !userGesture || !isGoogleResultsPage(current) || target==null || target.length()>8192)
            return null;
        URI provider=googlePage(target);
        if(provider!=null) {
            if(!"www.google.com".equals(provider.getHost()) || !"/url".equals(provider.getPath())) return null;
            // Keep the destination, not Google's tracking redirect.
            target=readQueryParam(provider,"url");
            if(target==null) target=readQueryParam(provider,"q");
        }
        // Some Android results (e.g. videos) are expressed as app intents. Use only a
        // declared HTTP(S) fallback; never launch the embedded app or its store page.
        if(target!=null && target.startsWith("intent://")) target=browserFallback(target);
        return target==null || appPromotion(target) || googlePage(target)!=null?null:QrPayload.safeWeb(target);
    }

    private static String browserFallback(String intent) {
        if(intent.length()>8192 || !intent.endsWith(";end")) return null;
        int marker=intent.indexOf("#Intent;");
        if(marker<0) return null;
        for(String field:intent.substring(marker+8).split(";")) {
            String prefix="S.browser_fallback_url=";
            if(!field.startsWith(prefix)) continue;
            try {
                return java.net.URLDecoder.decode(field.substring(prefix.length()),java.nio.charset.StandardCharsets.UTF_8);
            } catch(IllegalArgumentException malformed) { return null; }
        }
        return null;
    }

    static boolean resultPreviewPopup(String value) {
        URI uri=googlePage(value);
        return isGoogleResultsPage(value) || uri!=null && "www.google.com".equals(uri.getHost())
            && "/imgres".equals(uri.getPath());
    }

    private static String readQueryParam(URI uri,String wanted) {
        String query=uri.getRawQuery();
        if(query==null || query.length()>8192) return null;
        for(String param:query.split("&")) {
            int equals=param.indexOf('=');
            if(equals<=0 || !wanted.equals(param.substring(0,equals))) continue;
            try {
                return java.net.URLDecoder.decode(param.substring(equals+1),java.nio.charset.StandardCharsets.UTF_8);
            } catch(IllegalArgumentException malformed) { return ""; }
        }
        return null;
    }

    static URI googlePage(String value) {
        if(value==null) return null;
        try {
            URI uri=URI.create(value);
            String host=uri.getHost();
            if("https".equals(uri.getScheme()) && uri.getRawUserInfo()==null &&
                (uri.getPort()==-1 || uri.getPort()==443) && host!=null && GOOGLE_HOSTS.contains(host)) return uri;
        } catch(IllegalArgumentException ignored) {}
        return null;
    }

    // Open only the camera/search-by-image control; never synthesize a file-picker click.
    static final String OPEN_CAMERA_PANEL="""
        (() => {
          if (window.__screenScopeLensOpening) return;
          window.__screenScopeLensOpening = true;
          function name(el) {
            return (el.getAttribute('aria-label') || el.getAttribute('title') ||
              el.getAttribute('data-tooltip') || el.textContent || '')
              .trim().toLowerCase().replace(/\\s+/g,' ');
          }
          function visible(el) {
            const box = el.getBoundingClientRect();
            if (!box.width || !box.height) return false;
            const x = box.left + box.width/2, y = box.top + box.height/2;
            if (x < 0 || y < 0 || x >= innerWidth || y >= innerHeight) return false;
            const hit = document.elementFromPoint(x,y);
            return hit === el || (hit && el.contains(hit));
          }
          const uploads=['upload a file','carica un file'];
          const cameras=['search by image','google lens','ricerca tramite immagine','cerca per immagine','cerca tramite immagine'];
          let tries = 0;
          function open() {
            if (location.origin !== 'https://www.google.com' ||
                !['/', '/imghp'].includes(location.pathname)) return;
            const fileControls=[...document.querySelectorAll('button,[role="button"],label')];
            if (fileControls.some(el => uploads.includes(name(el)) && visible(el))) return;
            const controls=[...document.querySelectorAll('button,[role="button"]')];
            const camera=controls.find(el => {
              const cameraAction=cameras.includes(name(el)) ||
                (el.getAttribute('jsname')==='R5mgy' && el.getAttribute('role')==='button');
              return cameraAction && !uploads.includes(name(el)) && visible(el);
            });
            if (camera) { camera.click(); return; }
            if (++tries < 34) setTimeout(open, 300);
          }
          open();
        })();
        """;
}
