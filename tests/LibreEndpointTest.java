package io.github.l0stbyte001.screenscope;

public final class LibreEndpointTest {
    public static void main(String[] args) {
        expect(" https://translate.example:8443/lt/translate/ ","https://translate.example:8443/lt");
        expect("https://translate.example","https://translate.example");
        for(String invalid:new String[]{"","http://translate.example","https://user@translate.example",
            "https://translate.example/?key=x","https://translate.example/#test",
            "https://translate.example/../path","https://translate.example/%2e%2e/path","https://translate.example:99999"}) {
            try { LibreEndpoint.server(invalid); throw new AssertionError("Accepted: "+invalid); }
            catch(IllegalArgumentException expected) {}
        }
        System.out.println("LibreTranslate HTTPS endpoint and path validation passed.");
    }
    private static void expect(String raw,String normalized) {
        if(!LibreEndpoint.server(raw).equals(normalized)) throw new AssertionError(raw);
    }
}
