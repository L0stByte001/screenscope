package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ComposeShader;
import android.graphics.Matrix;
import android.graphics.PorterDuff;
import android.graphics.SweepGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.RectF;
import java.util.Random;

/** Glowing particles over an independently tunable, feathered rainbow wave. */
final class ScanRipple {
    private static final float TAU=(float)(2*Math.PI);
    private static final int STRANDS=10;
    private static final int SPRITE_SIZE=48;
    private static final Bitmap[][] SPRITES=new Bitmap[4][];
    private static final int[] MASK={0,0,0x48000000,0xff000000,0x79000000,0};
    private final float[] maskStops=new float[MASK.length];
    private final Paint backdropInk=new Paint(Paint.ANTI_ALIAS_FLAG);
    private SweepGradient spectrum;
    private float spectrumX,spectrumY;
    private ScanOrigin spectrumOrigin;
    private final Paint coreInk=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF spriteRect=new RectF();
    private Particle[] particles=new Particle[0];
    private RippleTuning tuning;
    private boolean separateCore;
    private Bitmap[] sprites;
    private final float density;
    private final RippleMesh mesh;
    private record Particle(float angle,float dx,float dy,float strand,boolean reverse,
                            float spread,float size,float phase,float rate,int glow,boolean bright) {}

    ScanRipple(Context context) {
        density=context.getResources().getDisplayMetrics().density;
        mesh=new RippleMesh(density);
    }

    void configure(RippleTuning next) {
        tuning=next;
        separateCore=next.glow()!=100 || next.radius()!=100 || next.endRadius()!=100 || next.core()!=ParticleGlow.Core.WHITE;
        int slot=(next.rainbow()?2:0)+(separateCore?1:0);
        if(SPRITES[slot]==null) SPRITES[slot]=makeGlows(next.rainbow(),separateCore);
        sprites=SPRITES[slot];
        if(particles.length==next.count()) return;
        particles=new Particle[next.count()];
        var random=new Random(0x5ca7ce46L);
        int index=0;
        for(int strand=0;strand<STRANDS;strand++) {
            boolean reverse=(strand&1)!=0;
            float phase=(strand/2)/5f;
            int points=next.count()/STRANDS+(strand<next.count()%STRANDS?1:0);
            for(int i=0;i<points;i++) {
                float angle=TAU*(i+.1f+.8f*random.nextFloat())/points;
                float spread=(random.nextFloat()-.5f)*.34f;
                float radius=.38f+.96f*random.nextFloat();
                int glow=(strand*3+(i/3)+random.nextInt(7))%ParticleGlow.COUNT;
                particles[index++]=new Particle(angle,(float)Math.cos(angle),(float)Math.sin(angle),
                    phase,reverse,spread,radius,random.nextFloat(),1.4f+2.7f*random.nextFloat(),
                    glow,random.nextFloat()>.76f);
            }
        }
    }

    private static Bitmap[] makeGlows(boolean rainbow,boolean haloOnly) {
        Bitmap[] result=new Bitmap[rainbow?ParticleGlow.RAINBOW_COUNT:ParticleGlow.COUNT];
        float radius=SPRITE_SIZE*.5f;
        float[] stops=ParticleGlow.stops();
        var paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        for(int i=0;i<result.length;i++) {
            var sprite=Bitmap.createBitmap(SPRITE_SIZE,SPRITE_SIZE,Bitmap.Config.ARGB_8888);
            paint.setShader(new RadialGradient(radius,radius,radius,ParticleGlow.colors(i,rainbow,haloOnly),stops,Shader.TileMode.CLAMP));
            new Canvas(sprite).drawCircle(radius,radius,radius,paint);
            result[i]=sprite;
        }
        return result;
    }

    private float extent(RectF page,ScanOrigin origin) {
        float x=page.width()*origin.x;
        return (float)Math.hypot(Math.max(x,page.width()-x),page.height());
    }

    private float band(float extent) {
        return Math.max(50*density,Math.min(108*density,extent*.18f));
    }

    float ocrRadius(RectF page,ScanOrigin origin,float progress) {
        float extent=extent(page,origin);
        return RadialRipple.revealFront(progress,extent,band(extent));
    }

    private void drawBackdrop(Canvas canvas,float x,float y,ScanOrigin origin,float front,float band,float alpha) {
        if(alpha<=0 || front<=0) return;
        if(spectrum==null || x!=spectrumX || y!=spectrumY || origin!=spectrumOrigin) {
            int[] colors=ParticleGlow.spectrum();
            float[] positions=new float[colors.length];
            float span=ParticleGlow.sweepFraction(origin.x);
            for(int i=0;i<positions.length;i++) positions[i]=span*i/(positions.length-1);
            spectrum=new SweepGradient(x,y,colors,positions);
            var matrix=new Matrix();
            matrix.setRotate(ParticleGlow.sweepStart(origin.x),x,y);
            spectrum.setLocalMatrix(matrix);
            spectrumX=x;
            spectrumY=y;
            spectrumOrigin=origin;
        }
        // Feather both edges; keep the gradient on the travelling front, not the whole image.
        float width=Math.min(band*.92f,front*.85f);
        float outer=front+width*.66f;
        maskStops[1]=(front-width)/outer;
        maskStops[2]=(front-width*.57f)/outer;
        maskStops[3]=(front-width*.10f)/outer;
        maskStops[4]=(front+width*.25f)/outer;
        maskStops[5]=1f;
        var mask=new RadialGradient(x,y,outer,MASK,maskStops,Shader.TileMode.CLAMP);
        backdropInk.setShader(new ComposeShader(spectrum,mask,PorterDuff.Mode.DST_IN));
        backdropInk.setAlpha(Math.round(255*alpha));
        canvas.drawCircle(x,y,outer,backdropInk);
        backdropInk.setShader(null);
    }

    void drawScene(Canvas canvas,Bitmap bitmap,RectF page,ScanOrigin origin,float progress) {
        float extent=extent(page,origin),band=band(extent);
        float front=RadialRipple.front(progress,extent,band);
        if(bitmap!=null) {
            float amplitude=tuning==null ? 0f
                : RippleRefraction.amplitude(tuning.distortion(),density)*ParticleFlow.fade(progress);
            mesh.draw(canvas,bitmap,page,origin.x,front,RippleRefraction.span(band,density),amplitude);
        }
        draw(canvas,page,origin,progress);
    }

    private void draw(Canvas canvas,RectF page,ScanOrigin origin,float progress) {
        if(tuning==null || sprites==null) return;
        float fade=ParticleFlow.fade(progress);
        if(fade<=0 || page.isEmpty()) return;
        float x0=page.left+page.width()*origin.x,y0=page.bottom;
        float extent=extent(page,origin),band=band(extent);
        float front=RadialRipple.front(progress,extent,band);
        if(front>extent+band*.92f) return;
        // Start compact. Then nearby points roll together, alternating direction
        // by filament, with small independent wander superimposed.
        float open=Math.min(1,front/(band*1.35f));
        float local=tuning.localProgress(progress);
        float elasticStrength=tuning.elasticStrength();
        float maxTravel=tuning.travel()*density;
        canvas.save();
        canvas.clipRect(page);
        drawBackdrop(canvas,x0,y0,origin,front,band,tuning.backdropAlpha(fade));
        float particleFade=fade*tuning.alpha();
        for(Particle p:particles) {
            float fold=ParticleFlow.fold(p.angle(),local);
            float roll=ParticleFlow.phase(p.angle(),local,p.strand(),p.reverse());
            float curl=(float)Math.cos(roll);
            float tangent=(float)Math.sin(roll);
            // The curve changes only the positions. Keep the wavefront, size pulse
            // and shimmer on their existing independent timings.
            float elasticCurl=RippleGlintMotion.elastic(roll+(float)Math.PI*.5f,curl,p.reverse(),p.phase(),elasticStrength);
            float elasticTangent=RippleGlintMotion.elastic(roll,tangent,p.reverse(),p.phase(),elasticStrength);
            float activeBand=band*open;
            float anchor=front+activeBand*p.spread();
            float radial=activeBand*(fold+.29f*elasticCurl)
                +RippleGlintMotion.offset(local,p.rate(),p.phase(),density*6f*open);
            float sideways=activeBand*.31f*elasticTangent
                +RippleGlintMotion.offset(local,p.rate()*.67f,p.phase()+.29f,density*5f*open);
            float limit=RippleGlintMotion.travelScale(radial,sideways,maxTravel);
            float distance=anchor+radial*limit;
            if(distance<0) continue;
            float side=sideways*limit;
            float x=x0+p.dx()*distance-p.dy()*side,y=y0+p.dy()*distance+p.dx()*side;
            float shimmer=.72f+RippleGlintMotion.offset(local,1.8f+p.rate()*.32f,p.phase(),.24f);
            float alpha=particleFade*shimmer*(.83f+.17f*curl);
            float radius=density*(3f+p.size()*2.2f)*(p.bright()?1.15f:1f)*(.95f+.09f*curl);
            // The sideways offset is perpendicular to distance, so this is the
            // particle's actual distance from the origin, not animation time.
            float fromOrigin=tuning.endRadius()==100 ? 0f : (float)Math.sqrt(distance*distance+side*side);
            float coreRadius=tuning.coreRadius(radius,tuning.radialScale(fromOrigin,extent));
            float glowRadius=coreRadius+tuning.glowReach(radius);
            spriteRect.set(x-glowRadius,y-glowRadius,x+glowRadius,y+glowRadius);
            if(!RectF.intersects(page,spriteRect)) continue;
            int opacity=Math.round((p.bright()?255:230)*alpha);
            ink.setAlpha(opacity);
            int color=tuning.rainbow()?ParticleGlow.rainbowIndex(x-x0,y-y0,origin.x):p.glow();
            canvas.drawBitmap(sprites[color],null,spriteRect,ink);
            if(separateCore) {
                // Each size control gets its own radius, without scaling the other.
                coreInk.setColor(tuning.core().tint(ParticleGlow.hue(color,tuning.rainbow())));
                coreInk.setAlpha(opacity);
                canvas.drawCircle(x,y,coreRadius,coreInk);
            }
        }
        canvas.restore();
    }
}
