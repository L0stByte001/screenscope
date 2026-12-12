package io.github.l0stbyte001.screenscope;

final class RippleProfileTest {
    private static void check(boolean yes,String scenario) {
        if(!yes) throw new AssertionError(scenario);
    }
    public static void main(String[] args) {
        var p=RippleTuning.FINAL;
        check(ScanOrigin.FINAL==ScanOrigin.RIGHT,"bottom-right origin");
        check(p.distortion()==30 && p.backdrop()==40,"wave distortion and rainbow backdrop");
        check(p.speed()==125 && p.durationMs()==736 && p.count()==880,"wave speed and density");
        check(p.radius()==230 && p.endRadius()==5 && p.glow()==70 && p.opacity()==55,"dot and halo appearance");
        check(p.motion()==95 && p.elasticity()==60 && p.travel()==120,"particle movement, recoil and travel");
        check(p.rainbow() && p.core()==ParticleGlow.Core.MATCH_GLOW,"colors follow the rainbow halo");
        System.out.println("Fixed ripple profile matches the final settings.");
    }
}
