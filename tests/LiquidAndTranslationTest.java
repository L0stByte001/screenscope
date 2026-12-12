package io.github.l0stbyte001.screenscope;

final class LiquidAndTranslationTest {
    private static void check(boolean yes,String scenario) {
        if(!yes) throw new AssertionError(scenario);
    }
    private static void nearly(float want,float actual,String scenario) {
        check(Math.abs(want-actual)<.0001f,scenario+":"+actual);
    }
    private static float elastic(double cycles,boolean increasing,float variation) {
        return elastic(cycles,increasing,variation,.6f);
    }

    private static float elastic(double cycles,boolean increasing,float variation,float strength) {
        float radians=(float)(2*Math.PI*cycles);
        return RippleGlintMotion.elastic(radians,(float)Math.sin(radians),increasing,variation,strength);
    }

    public static void main(String[] args) {
        nearly(1,elastic(.25,true,.5f),"smoothly reaches the outward endpoint");
        nearly((float)Math.sin(.34*2*Math.PI),elastic(.34,true,.5f,0f),"zero removes the local recoil");
        check(elastic(.34,true,.5f,1f)<elastic(.34,true,.5f),"higher elasticity gives a deeper recoil");
        nearly(1,elastic(.25,true,.5f,1f),"strong recoil still has the same end of travel");
        nearly(-1,elastic(.75,true,.5f,1f),"strong recoil still has the same inward endpoint");
        nearly(-1,elastic(.75,true,.5f),"smoothly reaches the inward endpoint");
        check(elastic(.38,true,.5f)>elastic(.34,true,.5f),"outward turn has a visible inward recoil and follow-through");
        check(elastic(.88,true,.5f)<elastic(.84,true,.5f),"inward turn has the mirrored recoil and follow-through");
        nearly(elastic(.34,true,.5f),elastic(.16,false,.5f),"reversed filaments rebound after travelling in the opposite direction");
        nearly(elastic(.84,true,.5f),elastic(.66,false,.5f),"reversed inward recoil occurs on the correct side");
        nearly((float)Math.sin(.21*2*Math.PI),elastic(.21,true,.5f),"no recoil before the endpoint");
        check(Math.abs(elastic(.34,true,0)-elastic(.34,true,1))>.02f,"rebound varies by particle");
        for(int i=-1000;i<=1000;i++) {
            double cycles=i/1000.0;
            float actual=elastic(cycles,true,.5f),next=elastic(cycles+.001,true,.5f);
            check(Math.abs(actual)<=1f && Math.abs(next-actual)<.019f,"elastic turn stays bounded and continuous");
            float full=elastic(cycles,true,.5f,1f);
            check(Math.abs(full)<=1f && Math.abs(elastic(cycles+.001,true,.5f,1f)-full)<.028f,
                "even maximum elasticity stays bounded and continuous");
        }
        float mid=RadialRipple.front(.5f,400,40);
        check(mid>RadialRipple.front(.2f,400,40) && mid<RadialRipple.front(.8f,400,40),"outward front");
        nearly(440,RadialRipple.front(1,400,40),"front exits image");
        nearly(0,ParticleFlow.fade(0),"no lingering color at launch boundary");
        nearly(0,ParticleFlow.fade(1),"no lingering particles after arrival");
        nearly(1,ParticleFlow.fade(.5f),"fully visible mid-wave");
        check(Math.abs(ParticleFlow.fold(.7f,.5f))<=.38f,"bounded deformation");
        check(Math.abs(ParticleFlow.fold(.71f,.5f)-ParticleFlow.fold(.7f,.5f))<.04f,
            "neighboring particles share a continuous fold");
        check(ParticleFlow.phase(.7f,.43f,.2f,false)<ParticleFlow.phase(.7f,.42f,.2f,false)
            && ParticleFlow.phase(.7f,.43f,.2f,true)>ParticleFlow.phase(.7f,.42f,.2f,true),
            "filaments can roll in opposing directions");

        check(TranslationFit.sameSize(24,22),"similar font lines stay in one sentence");
        check(!TranslationFit.sameSize(44,22),"title and body fit independently");
        nearly(20,TranslationFit.frameHeight(50,20,18,70),"no extra space");
        nearly(47,TranslationFit.frameHeight(50,20,18,97),"wrap up to the next source block");
        nearly(74,TranslationFit.frameHeight(50,20,20,1000),"limit spread over blank area");
        check(!TranslationFit.overlapsHorizontally(new OcrGeometry(0,0,50,12,0),
            new OcrGeometry(60,40,50,12,0)),"different OCR columns");
        check(TranslationFit.overlapsHorizontally(new OcrGeometry(0,0,50,12,0),
            new OcrGeometry(5,40,50,12,0)),"same OCR column");
        var count=new java.util.concurrent.atomic.AtomicInteger();
        float normal=TranslationFit.largestFit(24,s -> { count.incrementAndGet(); return (float)s; },s -> s<=30);
        nearly(24,normal,"unchanged if source size fits");
        check(count.get()==1,"no binary search needed when text fits");
        float reduced=TranslationFit.largestFit(24,s -> (float)s,s -> s<=16);
        check(reduced<=16 && reduced>15.97f,"largest fitting size when text overflows");
        nearly(1,TranslationFit.largestFit(24,s -> (float)s,s -> false),"minimum layout for uniform scale fallback");
        nearly(0,RadialRipple.revealFront(.08f,400,40),"brief delay before OCR reveal");
        float reveal=RadialRipple.revealFront(.5f,400,40);
        check(reveal>0 && reveal<mid,"OCR is revealed behind the wave");
        check(RadialRipple.revealFront(.9f,400,40)>reveal,"reveal progresses radially");
        check(RadialRipple.revealFront(.99f,400,40)>=400,"all screen content is revealed by the end");
        nearly(0,RippleGlintMotion.offset(0,2,0,10),"particle starts at its local anchor for zero phase");
        nearly(10,RippleGlintMotion.offset(.125f,2,0,10),"forward half of local oscillation");
        nearly(-10,RippleGlintMotion.offset(.375f,2,0,10),"backward half of local oscillation");
        nearly(10,RippleGlintMotion.offset(.625f,2,0,10),"periodic, no drifting away from anchor");
        check(RippleGlintMotion.offset(.125f,2,.5f,10)<0,"neighbor can move in the opposite direction");
        check(Math.abs(RippleGlintMotion.offset(.125f,3,0,10)-10)>1,"different frequency, not synchronized");
        var haloColors=new java.util.HashSet<Integer>();
        for(int i=0;i<ParticleGlow.COUNT;i++) {
            int[] colors=ParticleGlow.colors(i);
            check(colors[0]==0xffffffff && colors[1]==0xffffffff,"each particle has a pure white center");
            check((colors[2]>>>24)>180 && (colors[colors.length-1]>>>24)==0,"visible rim with a transparent edge");
            haloColors.add(colors[3]);
        }
        check(haloColors.size()==ParticleGlow.COUNT,"individual halo shades remain distinct");
        var tuning=new RippleTuning(25,1120,150,160,40,100,35,true,100,25,ParticleGlow.Core.WHITE,30,60);
        check(tuning.durationMs()==3680,"quarter-speed ripple");
        nearly(2,tuning.localProgress(.5f),"slowing the front does not slow local particle movement");
        nearly(1.6f,tuning.glowScale(),"independent glow radius");
        nearly(.4f,tuning.alpha(),"opacity limit");
        var bounded=new RippleTuning(0,9999,999,500,0,-1,999,false,100,25,ParticleGlow.Core.WHITE,30,60);
        check(bounded.speed()==25 && bounded.count()==1920 && bounded.glow()==200 && bounded.opacity()==10 && bounded.motion()==0,
            "settings stay inside safe ranges");
        nearly(0,bounded.localProgress(.6f),"local motion can be stopped");
        for(float origin:new float[]{0f,.5f,1f}) {
            float leftX=origin==0?0:-100,leftY=origin==0?-100:-.001f;
            float rightX=origin==1?0:100,rightY=origin==1?-100:-.001f;
            check(ParticleGlow.rainbowIndex(leftX,leftY,origin)==0 &&
                ParticleGlow.rainbowIndex(rightX,rightY,origin)==ParticleGlow.RAINBOW_COUNT-1,
                "every epicenter shows the full spectrum");
            int first=ParticleGlow.rainbowIndex(-1,-100,origin);
            int second=ParticleGlow.rainbowIndex(1,-100,origin);
            check(first<=second,"rainbow hue follows angle in order");
        }
        nearly(1.5f,tuning.radiusScale(),"particle radius is independent of glow");
        check(tuning.travel()==35 && bounded.travel()==120 && bounded.radius()==600,"radius and travel limits");
        var slow=new RippleTuning(100,1120,100,100,100,5,90,false,100,25,ParticleGlow.Core.WHITE,30,60);
        nearly(.025f,slow.localProgress(.5f),"relative movement at 0.05×");
        nearly(.6f,RippleGlintMotion.travelScale(6,8,6),"diagonal travel is limited as a vector");
        nearly(1,RippleGlintMotion.travelScale(6,8,12),"no constraint inside allowed travel");
        nearly(0,RippleGlintMotion.travelScale(6,8,0),"zero movement leaves only the moving anchor");
        var large=new RippleTuning(100,1120,600,100,100,100,90,false,100,25,ParticleGlow.Core.WHITE,30,60);
        var normalRipple=new RippleTuning(100,1120,100,100,100,100,90,false,100,25,ParticleGlow.Core.WHITE,30,60);
        var saved=new RippleTuning(100,1120,250,100,100,100,90,false,100,25,ParticleGlow.Core.WHITE,30,60);
        nearly(6,large.coreRadius(10,1)/normalRipple.coreRadius(10,1),"six times the normal white radius");
        check(saved.radius()==250,"keep previously saved size");
        var tiny=new RippleTuning(100,1120,5,100,100,100,90,false,45,25,ParticleGlow.Core.WHITE,30,60);
        nearly(.05f,tiny.coreRadius(10,1)/normalRipple.coreRadius(10,1),"tiny white point is 5% of the standard radius");
        nearly(normalRipple.glowReach(10),tiny.glowReach(10),
            "smaller point leaves the glow thickness unchanged");
        nearly(1,normalRipple.radialScale(0,800),"start at full radius at the epicenter");
        nearly(.65f,normalRipple.radialScale(400,800),"smooth transition halfway across the screen");
        nearly(.30f,normalRipple.radialScale(800,800),"end at 30% of start");
        nearly(.30f,normalRipple.radialScale(1200,800),"radius stays above the assigned minimum");
        for(int i=1;i<=800;i++)
            check(normalRipple.radialScale(i,800)<=normalRipple.radialScale(i-1,800),"radius falls monotonically with distance");
        nearly(normalRipple.radialScale(400,800),normalRipple.radialScale(200,400),"same relative position at different screen sizes");
        var flat=new RippleTuning(100,1120,100,100,100,100,90,false,45,25,ParticleGlow.Core.WHITE,100,60);
        nearly(1,flat.radialScale(600,800),"minimum at 100% disables taper");
        check(RippleTuning.Control.RADIUS.snap(0)==5 && RippleTuning.Control.RADIUS.snap(17)==15,
            "small radius range offers finer adjustment");
        for(int oldRadius=50;oldRadius<=600;oldRadius+=10)
            check(RippleTuning.Control.RADIUS.snap(oldRadius)==oldRadius,"previously saved radii are preserved");
        nearly(normalRipple.glowReach(10),large.glowReach(10),
            "halo reach is independent of the configured starting radius");
        var strong=new RippleTuning(100,1120,100,100,100,100,90,false,250,0,ParticleGlow.Core.MATCH_GLOW,30,60);
        nearly(0,strong.backdropAlpha(.8f),"zero background leaves only particles");
        nearly(.2f,normalRipple.backdropAlpha(.8f),"background opacity follows wave fade");
        check(strong.distortion()==100,"distortion is bounded at 100%");
        check(strong.durationMs()==normalRipple.durationMs(),"distortion does not change propagation speed");
        float span=RippleRefraction.span(90,1);
        float maxWarp=RippleRefraction.amplitude(strong.distortion(),1);
        nearly(0,RippleRefraction.amplitude(0,1),"zero intensity leaves the source flat");
        float crest=RippleRefraction.offset(400+span*.45f,400,span,maxWarp);
        float trough=RippleRefraction.offset(400-span*.45f,400,span,maxWarp);
        check(crest>35 && trough< -35,"full strength bends up to 36 dp in either direction");
        nearly(crest*.45f,RippleRefraction.offset(400+span*.45f,400,span,RippleRefraction.amplitude(45,1)),
            "distortion slider scales the physical displacement");
        nearly(0,RippleRefraction.offset(200,400,span,maxWarp),"already passed area has no distortion");
        nearly(0,RippleRefraction.offset(600,400,span,maxWarp),"untouched area has no distortion");
        nearly(0,RippleRefraction.withinEdge(0,200,-36),"left edge cannot move outside bitmap");
        nearly(200,RippleRefraction.withinEdge(200,200,36),"right edge cannot move outside bitmap");
        for(int i=1;i<1000;i++) {
            float a=i-1+RippleRefraction.offset(i-1,400,span,maxWarp);
            float b=i+RippleRefraction.offset(i,400,span,maxWarp);
            check(b>a,"full strength wave does not fold the radial profile over");
        }
        int rainbowGlow=ParticleGlow.hue(11,true), randomGlow=ParticleGlow.hue(11,false);
        check(strong.core().tint(rainbowGlow)==rainbowGlow && strong.core().tint(randomGlow)==randomGlow,
            "match glow uses each particle's actual halo color");
        check(ParticleGlow.Core.CYAN.tint(rainbowGlow)==ParticleGlow.Core.CYAN.tint(randomGlow),
            "fixed particle color is independent of glow mode");
        check(ParticleGlow.Core.fromName("missing")==ParticleGlow.Core.WHITE,"unknown core color defaults to white");
        for(float origin:new float[]{0f,.5f,1f}) {
            float end=ParticleGlow.sweepStart(origin)+360*ParticleGlow.sweepFraction(origin);
            nearly(origin==1?-90:0,end,"rainbow backdrop ends at edge of visible arc");
        }
        System.out.println("Liquid wavefront and fixed-size translation geometry checks passed.");
    }
}
