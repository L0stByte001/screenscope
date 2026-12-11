package io.github.l0stbyte001.screenscope;

import java.net.URI;
import java.util.Objects;
import java.util.Set;

/** Carries a real result tap across a short, main-frame Google redirect, once. */
final class LensLinkRedirect {
    private static final long TTL_MS=3500;
    private static final Set<String> NEVER_RELAY=Set.of("/","/imghp","/imgres","/preferences","/setprefs","/advanced_search");
    record External(URI destination,String source,String intermediate) {}
    private String source, intermediate;
    private long started;
    private int hops;

    boolean arm(String from,String via,boolean tapped,long now) {
        clear();
        if(!tapped || !LensWebFlow.isGoogleResultsPage(from) || !eligibleGoogleHop(via)
            || Objects.equals(key(from),key(via))) return false;
        source=key(from);
        intermediate=key(via);
        started=now;
        hops=1;
        return true;
    }

    boolean advance(String visible,String via,boolean redirected,long now) {
        if(!redirected || !activeFrom(visible,now) || hops>=3 || !eligibleGoogleHop(via)) return false;
        if(!Objects.equals(intermediate,key(via))) { intermediate=key(via); hops++; }
        return true;
    }

    External take(String visible,String target,boolean redirected,boolean mainFrameGet,long now) {
        if(source==null || LensWebFlow.googlePage(target)!=null) return null;
        // A server redirect can arrive before the intermediate commits. A scripted hop
        // is accepted only from the actual opened intermediate, never the source results page.
        boolean matches=activeFrom(visible,now) && (redirected || Objects.equals(intermediate,key(visible)));
        String origin=source, bridge=intermediate;
        clear();
        if(!mainFrameGet || !matches) return null;
        URI destination=LensWebFlow.clickedResultLink(origin,target,true,true);
        return destination==null?null:new External(destination,origin,bridge);
    }

    void pageStarted(String value) {
        if(source!=null && !Objects.equals(source,key(value)) && !Objects.equals(intermediate,key(value))) clear();
    }

    void clear() { source=null; intermediate=null; started=0; hops=0; }

    private boolean activeFrom(String page,long now) {
        if(source==null || now<started || now-started>TTL_MS) { clear(); return false; }
        String current=key(page);
        return source.equals(current) || intermediate.equals(current);
    }

    private static boolean eligibleGoogleHop(String raw) {
        URI page=LensWebFlow.googlePage(raw);
        if(page==null || "consent.google.com".equals(page.getHost())) return false;
        String path=page.getPath();
        return path!=null && !path.isEmpty() && !NEVER_RELAY.contains(path) && !path.startsWith("/sorry")
            && !path.startsWith("/upload") && !path.startsWith("/v3/upload");
    }

    static String key(String value) {
        if(value==null) return null;
        int hash=value.indexOf('#');
        return hash<0?value:value.substring(0,hash);
    }
}
