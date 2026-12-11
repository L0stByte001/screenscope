package io.github.l0stbyte001.screenscope;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

enum SearchEngine {
    GOOGLE("Google","https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo","https://duckduckgo.com/?q="),
    BRAVE("Brave Search","https://search.brave.com/search?q="),
    BING("Bing","https://www.bing.com/search?q="),
    STARTPAGE("Startpage","https://www.startpage.com/sp/search?query=");
    final String label;
    private final String base;
    SearchEngine(String label,String base) { this.label=label; this.base=base; }
    URI uri(String query) { return URI.create(base+URLEncoder.encode(query,StandardCharsets.UTF_8)); }
    URI queryUri(String text) {
        String query=text.strip();
        int length=Math.min(500,query.codePointCount(0,query.length()));
        return length==0?null:uri(query.substring(0,query.offsetByCodePoints(0,length)));
    }

    enum Navigation { IN_SHEET, OPEN_BROWSER, BLOCK }

    Navigation navigation(String destination,boolean userGesture) {
        URI target;
        try { target=URI.create(destination); }
        catch(IllegalArgumentException | NullPointerException malformed) { return Navigation.BLOCK; }
        if(!"https".equalsIgnoreCase(target.getScheme()) || target.getHost()==null || target.getRawUserInfo()!=null
            || (target.getPort()!=-1 && target.getPort()!=443) || LensWebFlow.appPromotion(destination))
            return Navigation.BLOCK;
        String host=target.getHost().toLowerCase(java.util.Locale.ROOT);
        boolean provider=switch(this) {
            case GOOGLE -> host.equals("www.google.com") || host.equals("google.com") || host.equals("consent.google.com");
            case DUCKDUCKGO -> host.equals("duckduckgo.com") || host.equals("www.duckduckgo.com") || host.equals("html.duckduckgo.com");
            case BRAVE -> host.equals("search.brave.com");
            case BING -> host.equals("www.bing.com") || host.equals("bing.com") || host.equals("cn.bing.com");
            case STARTPAGE -> host.equals("www.startpage.com") || host.equals("startpage.com");
        };
        return provider?Navigation.IN_SHEET:userGesture?Navigation.OPEN_BROWSER:Navigation.BLOCK;
    }

    static SearchEngine fromKey(String key) {
        try { return valueOf(key); } catch(IllegalArgumentException | NullPointerException ignored) { return GOOGLE; }
    }
}
