package io.github.l0stbyte001.screenscope;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.Result;
import com.google.zxing.client.result.ResultParser;
import com.google.zxing.client.result.WifiParsedResult;

/** Passive classification only. No decoding of intent URIs, execution, or network access. */
record QrPayload(String raw, URI web, WifiParsedResult wifi, boolean usableWifi) {
    static QrPayload parse(String raw) {
        WifiParsedResult wifi=null;
        if(raw.startsWith("WIFI:")) {
            var parsed=ResultParser.parseResult(new Result(raw,null,null,BarcodeFormat.QR_CODE));
            if(parsed instanceof WifiParsedResult network) wifi=network;
        }
        return new QrPayload(raw,safeWeb(raw),wifi,isUsable(wifi));
    }

    static URI safeWeb(String raw) {
        if(raw==null || raw.length()>4096 || raw.codePoints().anyMatch(c ->
            Character.isWhitespace(c) || Character.isISOControl(c)
            || Character.getType(c)==Character.FORMAT || c=='\\')) return null;
        try {
            URI uri=URI.create(raw);
            String scheme=uri.getScheme();
            if(scheme==null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
               || uri.getRawUserInfo()!=null || uri.getHost()==null || uri.getPort()>65535) return null;
            return uri;
        } catch(IllegalArgumentException ex) { return null; }
    }

    static String encryption(WifiParsedResult w) {
        return w==null || w.getNetworkEncryption()==null ? "" : w.getNetworkEncryption().toUpperCase(Locale.ROOT);
    }
    private static boolean isUsable(WifiParsedResult w) {
        if(w==null || w.getSsid()==null || w.getSsid().isEmpty() ||
           w.getSsid().getBytes(StandardCharsets.UTF_8).length>32 ||
           w.getSsid().codePoints().anyMatch(c -> Character.isISOControl(c) || Character.getType(c)==Character.FORMAT)) return false;
        String t=encryption(w), p=w.getPassword();
        if(t.equals("NOPASS")) return p==null || p.isEmpty();
        if(!t.equals("WPA") && !t.equals("WPA2") && !t.equals("SAE") && !t.equals("WPA3")) return false;
        return p!=null && p.length()>=8 && p.length()<=63 && p.chars().allMatch(c->c>=32&&c<=126);
    }
}
