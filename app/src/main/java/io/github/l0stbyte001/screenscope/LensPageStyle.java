package io.github.l0stbyte001.screenscope;

/** Keep result pages mobile and light, while retaining a desktop fallback for manual upload. */
final class LensPageStyle {
    private LensPageStyle() {}
    static String userAgent(String standard,boolean manualUpload) {
        String browser=standard.replace("; wv","").replaceAll("Version/[0-9.]+ ","");
        return manualUpload?browser.replaceFirst("\\(Linux; Android[^)]*\\)","(X11; Linux x86_64)")
            .replace(" Mobile",""):browser;
    }

    // Some pages choose a saved theme even with a light browser preference. Only normalize an
    // actually dark page; preserve colors in images and video by applying the reverse filter.
    static final String ENSURE_LIGHT="""
        (() => {
          const root=document.documentElement;
          if(!root) return;
          const marker='screenscope-light-results';
          const normalize=() => {
            if(document.getElementById(marker) || !document.body) return;
            root.style.setProperty('color-scheme','only light','important');
            const solid=(el) => {
              const m=getComputedStyle(el).backgroundColor.match(/[\\d.]+/g);
              if(!m || m.length<3 || (m.length>3 && Number(m[3])<.75)) return null;
              return .213*Number(m[0])+.715*Number(m[1])+.072*Number(m[2]);
            };
            const page=solid(document.body) ?? solid(root);
            if(page===null || page>=90) return;
            const style=document.createElement('style');
            style.id=marker;
            style.textContent='html { filter: invert(1) hue-rotate(180deg) !important; color-scheme: only light !important; } '+
              'img, video, canvas, picture > img { filter: invert(1) hue-rotate(180deg) !important; }';
            (document.head || root).append(style);
          };
          normalize();
          [180,650,1600].forEach(delay => setTimeout(normalize,delay));
        })();
        """;
}
