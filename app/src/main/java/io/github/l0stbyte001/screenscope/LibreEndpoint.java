package io.github.l0stbyte001.screenscope;

import java.net.URI;

final class LibreEndpoint {
    private LibreEndpoint() {}
    static String server(String value) {
        String base=value.strip();
        while(base.endsWith("/")) base=base.substring(0,base.length()-1);
        URI url=URI.create(base);
        String path=url.getRawPath();
        if(!"https".equals(url.getScheme()) || url.getHost()==null || url.getRawUserInfo()!=null
            || url.getRawQuery()!=null || url.getRawFragment()!=null || url.getPort()>65535
            || !base.equals(url.normalize().toString()) || base.length()>1024
            || (path!=null && (path.contains("%") || path.contains("//")
                || java.util.Arrays.stream(path.split("/")).anyMatch(segment -> segment.equals(".") || segment.equals("..")))))
            throw new IllegalArgumentException("Enter an HTTPS server URL without credentials or query parameters.");
        if(base.endsWith("/translate")) base=base.substring(0,base.length()-"/translate".length());
        return base;
    }
}
