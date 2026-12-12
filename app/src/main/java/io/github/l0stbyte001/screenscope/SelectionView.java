package io.github.l0stbyte001.screenscope;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.animation.LinearInterpolator;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.HapticFeedbackConstants;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.ArrayList;
import java.util.List;
import com.google.mlkit.vision.text.Text;

final class SelectionView extends View {
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final ScanRipple scanRipple;
    private final Path scanReveal=new Path();
    private final ScanOrigin scanOrigin=ScanOrigin.FINAL;
    private ValueAnimator introScan;
    private float scanProgress;
    // Material Design swatches: Blue 300, Pink 200, Amber 300, Teal 200,
    // Deep Purple 200, Deep Orange 200, Light Green 300.
    private static final int[] LASSO_COLORS={
        0xff64b5f6,0xfff48fb1,0xffffd54f,0xff80cbc4,0xffb39ddb,0xffffab91,0xffaed581
    };
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineOutline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int lastLassoColor=-1;
    private final RectF displayed = new RectF();
    private final Path lasso = new Path();
    private Bitmap screen;
    record Crop(Bitmap bitmap,int x,int y) {}
    private List<TranslationBlock> ocrLines=List.of();
    private boolean ocrVisible;
    private static final float MEASURE_SIZE=128f;
    record Block(String text,OcrGeometry geometry,int sourceLines,float sourceSize) {}
    private record TranslationBlock(OcrGeometry geometry,float padding,StaticLayout layout,TextBackdrop backdrop,
                                    float xScale,float measuredTop,float measuredHeight,float yScaleLimit) {
        float scale() {
            return Math.min(yScaleLimit,OverlayTextFit.verticalScale(measuredHeight,geometry.height()-2*padding));
        }
        float scaleX() { return xScale; }
        float top() {
            return OverlayTextFit.centerInk(measuredTop,measuredHeight,scale(),geometry.height());
        }
        String text() { return layout.getText().toString(); }
    }
    private List<TranslationBlock> translated=List.of();
    private boolean translationVisible;
    private final Paint ocrText=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint ocrBackground=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlight=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint findInk=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path findPath=new Path();
    private List<List<TextFind.Span>> findMatches=List.of();
    private List<TextIntel.Badge> badges=List.of();
    private final Paint badgePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeText=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path selectionPath=new Path();
    private final Runnable textChanged;
    private final int slop;
    private float downX,downY,rawDownX,rawDownY;
    private boolean downOnImage,outsideTap,tapCandidate;
    private TextRange.Hit anchor, focusHit;
    private TextRange range;
    private boolean selecting;
    private final Runnable longPress=() -> beginTextSelection();
    private boolean drawing, editing;
    private CropBox box, startBox, queuedCrop;
    private int handle;
    private final Path boxShape=new Path();
    private final Paint glass=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boxRect=new RectF();
    private final Runnable changed, geometryChanged, blankTapped;
    SelectionView(Context c,Runnable changed,Runnable textChanged,Runnable geometryChanged,Runnable blankTapped) {
        super(c);
        this.changed=changed; this.textChanged=textChanged; this.geometryChanged=geometryChanged;
        this.blankTapped=blankTapped;
        slop=ViewConfiguration.get(c).getScaledTouchSlop();
        findInk.setColor(0xffffef9e);
        badgeText.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        badgeText.setTextAlign(Paint.Align.CENTER);
        badgeText.setTextSize(dp(11));
        badgeText.setColor(0xffffffff);
        setContentDescription("Screenshot. Circle an area, then drag the box or resize from its edges or corners.");
        line.setColor(0xfff8f8f8);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(dp(3));
        lineOutline.set(line);
        lineOutline.setStrokeWidth(dp(5));
        lineOutline.setColor(0xe6202020);
        scanRipple=new ScanRipple(c);
        handlePaint.setStrokeCap(Paint.Cap.ROUND);
        ocrText.setColor(0xfffafafa);
        ocrText.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
    }
    void setScreen(Bitmap bitmap) { setScreen(bitmap,null); }
    void setScreen(Bitmap bitmap,CropBox crop) {
        stopIntroScan();
        screen=bitmap;
        clearOcr();
        reset();
        measureImage();
        queuedCrop=crop;
        restoreQueuedCrop();
    }

    void playIntroScan() {
        if(screen==null || !ValueAnimator.areAnimatorsEnabled()) return;
        stopIntroScan();
        scanProgress=0;
        var animation=ValueAnimator.ofFloat(0f,1f);
        introScan=animation;
        RippleTuning tuning=RippleTuning.FINAL;
        scanRipple.configure(tuning);
        animation.setDuration(tuning.durationMs());
        animation.setInterpolator(new LinearInterpolator());
        animation.addUpdateListener(value -> {
            scanProgress=(float)value.getAnimatedValue();
            invalidate();
        });
        animation.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator ended) {
                if(introScan==ended) introScan=null;
                invalidate();
            }
        });
        animation.start();
    }

    private void stopIntroScan() {
        var animation=introScan;
        introScan=null;
        if(animation!=null) animation.cancel();
    }

    @Override protected void onDetachedFromWindow() {
        stopIntroScan();
        super.onDetachedFromWindow();
    }

    CropBox normalizedCrop() {
        return box==null || displayed.isEmpty()?null:box.remap(asBox(displayed),new CropBox(0,0,1,1));
    }

    private boolean restoreQueuedCrop() {
        if(queuedCrop==null || displayed.isEmpty()) return false;
        box=queuedCrop.remap(new CropBox(0,0,1,1),asBox(displayed));
        queuedCrop=null;
        invalidate();
        geometryChanged.run();
        return true;
    }
    void clearOcr() { ocrLines=List.of(); findMatches=List.of(); badges=List.of(); translated=List.of(); translationVisible=false; clearTextSelection(); invalidate(); }
    void showOcr(boolean visible) { ocrVisible=visible; translationVisible=false; clearTextSelection(); invalidate(); }
    void showTranslation() { translationVisible=true; ocrVisible=false; clearTextSelection(); invalidate(); }
    private static OcrGeometry geometry(Point[] corners,Rect box,Crop crop) {
        OcrGeometry geom=null;
        if(corners!=null && corners.length>=4 && corners[0]!=null && corners[1]!=null && corners[3]!=null)
            geom=OcrGeometry.rotated(corners[0].x,corners[0].y,corners[1].x,corners[1].y,
                corners[3].x,corners[3].y,crop.x(),crop.y());
        if(geom==null && box!=null)
            geom=OcrGeometry.axisAligned(box.left,box.top,box.right,box.bottom,crop.x(),crop.y());
        return geom;
    }

    private static Paint referencePaint() {
        var paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        paint.setTextSize(MEASURE_SIZE);
        return paint;
    }

    private static float measuredSize(Paint reference,String text,float height,Rect ink) {
        reference.getTextBounds(text,0,text.length(),ink);
        if(ink.height()==0) {
            ink.top=(int)Math.floor(reference.ascent());
            ink.bottom=(int)Math.ceil(reference.descent());
        }
        return OverlayTextFit.fontSize(height,ink.height(),MEASURE_SIZE);
    }

    private record SourceLine(String text,OcrGeometry geometry,float size) {}

    static List<Block> translationBlocks(Text doc,Crop crop) {
        ArrayList<Block> blocks=new ArrayList<>();
        Paint reference=referencePaint();
        Rect ink=new Rect();
        for(Text.TextBlock block:doc.getTextBlocks()) {
            String text=block.getText().trim();
            if(text.isEmpty()) continue;
            OcrGeometry geom=geometry(block.getCornerPoints(),block.getBoundingBox(),crop);
            if(geom==null) continue;
            ArrayList<SourceLine> lines=new ArrayList<>();
            for(Text.Line line:block.getLines()) {
                OcrGeometry lineBox=geometry(line.getCornerPoints(),line.getBoundingBox(),crop);
                if(lineBox!=null && !line.getText().isBlank()) {
                    lines.add(new SourceLine(line.getText(),lineBox,measuredSize(reference,line.getText(),lineBox.height(),ink)));
                }
            }
            // Keep wrapped prose together unless the OCR geometry shows a change in text size.
            ArrayList<Integer> breaks=new ArrayList<>();
            for(int i=1,start=0;i<lines.size();i++) {
                if(!TranslationFit.sameSize(lines.get(start).size(),lines.get(i).size())) {
                    breaks.add(i);
                    start=i;
                }
            }
            int count=Math.max(1,block.getLines().size());
            if(breaks.isEmpty() || lines.size()!=block.getLines().size()) {
                blocks.add(new Block(text,geom,count,medianSize(lines,geom.height()/count)));
            } else {
                breaks.add(lines.size());
                int start=0;
                for(int end:breaks) {
                    var group=lines.subList(start,end);
                    StringBuilder part=new StringBuilder();
                    for(var line:group) {
                        if(part.length()>0) part.append('\n');
                        part.append(line.text());
                    }
                    var groupBox=encloseLines(geom,group);
                    blocks.add(new Block(part.toString(),groupBox,group.size(),medianSize(group,groupBox.height()/group.size())));
                    start=end;
                }
            }
        }
        if(blocks.isEmpty() && !doc.getText().trim().isEmpty()) {
            OcrGeometry area=OcrGeometry.axisAligned(0,0,crop.bitmap().getWidth(),crop.bitmap().getHeight(),crop.x(),crop.y());
            if(area!=null) {
                int count=Math.max(1,doc.getText().split("\n").length);
                blocks.add(new Block(doc.getText(),area,count,area.height()/count));
            }
        }
        return List.copyOf(blocks);
    }

    private static float medianSize(List<SourceLine> lines,float fallback) {
        if(lines.isEmpty()) return fallback;
        var sizes=new ArrayList<Float>(lines.size());
        for(var line:lines) sizes.add(line.size());
        sizes.sort(Float::compare);
        return sizes.get((sizes.size()-1)/2);
    }

    private static OcrGeometry encloseLines(OcrGeometry parent,List<SourceLine> lines) {
        if(lines.size()==1) return lines.get(0).geometry();
        double angle=Math.toRadians(parent.angleDegrees()),cos=Math.cos(angle),sin=Math.sin(angle);
        float left=Float.POSITIVE_INFINITY,top=left,right=Float.NEGATIVE_INFINITY,bottom=right;
        for(var line:lines) {
            var g=line.geometry();
            double a=Math.toRadians(g.angleDegrees()),c=Math.cos(a),s=Math.sin(a);
            for(int corner=0;corner<4;corner++) {
                float u=(corner&1)==0?0:g.width(),v=(corner&2)==0?0:g.height();
                double dx=g.x()-parent.x()+u*c-v*s,dy=g.y()-parent.y()+u*s+v*c;
                float x=(float)(dx*cos+dy*sin),y=(float)(dy*cos-dx*sin);
                left=Math.min(left,x); right=Math.max(right,x); top=Math.min(top,y); bottom=Math.max(bottom,y);
            }
        }
        return new OcrGeometry(parent.x()+(float)(left*cos-top*sin),parent.y()+(float)(left*sin+top*cos),
            right-left,bottom-top,parent.angleDegrees());
    }

    private OcrGeometry translationFrame(OcrGeometry source,float size,List<Block> blocks) {
        if(screen==null || Math.abs(source.angleDegrees())>=1f) return source;
        float bottom=screen.getHeight();
        if(box!=null && !displayed.isEmpty()) {
            bottom=Math.min(bottom,(box.b()-displayed.top)*screen.getHeight()/displayed.height());
        }
        for(Block block:blocks) {
            OcrGeometry next=block.geometry();
            // The first OCR content in the same column is a hard boundary for wrapping.
            if(next.y()>=source.y()+source.height()-1 && TranslationFit.overlapsHorizontally(source,next))
                bottom=Math.min(bottom,next.y()-Math.min(4f,size*.15f));
        }
        return new OcrGeometry(source.x(),source.y(),source.width(),
            TranslationFit.frameHeight(source.y(),source.height(),size,bottom),source.angleDegrees());
    }

    void setTranslation(List<Block> blocks,List<String> translations) {
        ArrayList<TranslationBlock> frames=new ArrayList<>();
        for(int i=0;i<blocks.size();i++) {
            Block block=blocks.get(i);
            String translation=translations.get(i).trim();
            if(translation.isEmpty()) continue;
            OcrGeometry source=block.geometry();
            float size=Math.max(1,block.sourceSize());
            OcrGeometry frame=translationFrame(source,size,blocks);
            float pad=Math.min(size*.08f,Math.min(frame.width(),frame.height())*.08f);
            int width=Math.max(1,(int)(frame.width()-2*pad));
            float available=Math.max(1,frame.height()-2*pad);
            LayoutInk fitted=TranslationFit.largestFit(size,
                candidate -> measureInline(translation,width,(float)candidate),
                candidate -> candidate.height()<=available && candidate.lineWidth()<=width);
            // Even exceptionally dense translations keep every character. If a
            // 1px font cannot fit, scale the full layout once instead of truncating it.
            float scale=Math.min(OverlayTextFit.verticalScale(fitted.height(),available),
                OverlayTextFit.horizontalScale(fitted.lineWidth(),width));
            float needed=Math.max(source.height(),Math.min(frame.height(),fitted.height()*scale+2*pad));
            OcrGeometry drawnFrame=new OcrGeometry(frame.x(),frame.y(),frame.width(),needed,frame.angleDegrees());
            TextBackdrop backdrop=TextBackdrop.sample(this::screenPixel,source);
            fitted.layout().getPaint().setColor(backdrop.ink());
            frames.add(new TranslationBlock(drawnFrame,pad,fitted.layout(),backdrop,scale,fitted.top(),fitted.height(),scale));
        }
        translated=List.copyOf(frames);
        invalidate();
    }

    private record LayoutInk(StaticLayout layout,float top,float height,float lineWidth) {}

    private LayoutInk measureInline(String text,int width,float size) {
        var wrapped=layout(text,width,size);
        var bounds=new Rect();
        var paint=wrapped.getPaint();
        float top=Float.POSITIVE_INFINITY,bottom=Float.NEGATIVE_INFINITY,widest=0;
        for(int line=0;line<wrapped.getLineCount();line++) {
            int start=wrapped.getLineStart(line),end=wrapped.getLineVisibleEnd(line);
            if(end>start) paint.getTextBounds(text,start,end,bounds);
            else bounds.setEmpty();
            if(bounds.height()==0) {
                bounds.top=(int)Math.floor(paint.ascent());
                bounds.bottom=(int)Math.ceil(paint.descent());
            }
            int baseline=wrapped.getLineBaseline(line);
            top=Math.min(top,baseline+bounds.top);
            bottom=Math.max(bottom,baseline+bounds.bottom);
            widest=Math.max(widest,wrapped.getLineMax(line));
        }
        return new LayoutInk(wrapped,top,Math.max(1,bottom-top),widest);
    }

    private TranslationBlock styledBlock(OcrGeometry g,float pad,StaticLayout layout,
                                         float xScale,float inkTop,float inkHeight) {
        TextBackdrop backdrop=TextBackdrop.sample(this::screenPixel,g);
        layout.getPaint().setColor(backdrop.ink());
        return new TranslationBlock(g,pad,layout,backdrop,xScale,inkTop,inkHeight,1f);
    }

    private int screenPixel(float x,float y) {
        if(screen==null) return 0xff101010;
        int px=Math.max(0,Math.min(screen.getWidth()-1,(int)x));
        int py=Math.max(0,Math.min(screen.getHeight()-1,(int)y));
        return screen.getPixel(px,py);
    }

    OverlayPalette paletteInView(float x,float y,float width,float height) {
        if(screen==null || displayed.isEmpty()) return OverlayPalette.DARK;
        return OverlayPalette.sample((sx,sy) -> {
            if(!displayed.contains(sx,sy)) return 0xff101010;
            int pixel=screenPixel((sx-displayed.left)*screen.getWidth()/displayed.width(),
                (sy-displayed.top)*screen.getHeight()/displayed.height());
            if(box==null || drawing) return pixel;
            return OverlayPalette.composite(box.contains(sx,sy)?0x22eeeeee:0x58080808,pixel);
        },x,y,width,height,0);
    }

    private StaticLayout layout(CharSequence text,int width,float size) {
        TextPaint paint=new TextPaint(ocrText);
        paint.setTextSize(size);
        return StaticLayout.Builder.obtain(text,0,text.length(),paint,width)
            .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
    }
    boolean setOcr(Text doc,Crop crop) {
        ArrayList<TranslationBlock> lines=new ArrayList<>();
        Paint reference=referencePaint();
        Rect ink=new Rect();
        for(Text.TextBlock block:doc.getTextBlocks()) {
            for(Text.Line line:block.getLines()) {
                String original=line.getText().replace('\n',' ').replace('\r',' ');
                if(original.isBlank()) continue;
                OcrGeometry geom=geometry(line.getCornerPoints(),line.getBoundingBox(),crop);
                if(geom==null) continue;
                float size=measuredSize(reference,original,geom.height(),ink);
                float above=ink.top*size/MEASURE_SIZE, below=ink.bottom*size/MEASURE_SIZE;
                var styled=new SpannableString(original);
                int offset=0;
                for(Text.Element word:line.getElements()) {
                    String value=word.getText();
                    int start=original.indexOf(value,offset);
                    if(start<0 || value.isEmpty()) continue;
                    offset=start+value.length();
                    if(value.codePoints().filter(Character::isLetterOrDigit).limit(2).count()<2) continue;
                    OcrGeometry wordBox=geometry(word.getCornerPoints(),word.getBoundingBox(),crop);
                    if(wordBox==null) continue;
                    float wordSize=measuredSize(reference,value,wordBox.height(),ink);
                    float ratio=wordSize/size;
                    if(ratio<.24f || ratio>1.85f || Math.abs(1f-ratio)<.16f) continue;
                    styled.setSpan(new RelativeSizeSpan(ratio),start,offset,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    above=Math.min(above,ink.top*wordSize/MEASURE_SIZE);
                    below=Math.max(below,ink.bottom*wordSize/MEASURE_SIZE);
                }
                // Do not turn a single source line into two lines, or shrink its text
                // vertically merely because the overlay's typeface uses wider glyphs.
                TextPaint measure=new TextPaint(ocrText);
                measure.setTextSize(size);
                float desired=Layout.getDesiredWidth(styled,measure);
                int layoutWidth=Math.max(1,(int)Math.ceil(desired)+2);
                StaticLayout fitted=layout(styled,layoutWidth,size);
                float pad=Math.min(1f,geom.width()*.02f);
                float scale=OverlayTextFit.horizontalScale(desired,geom.width()-2*pad);
                lines.add(styledBlock(geom,pad,fitted,scale,fitted.getLineBaseline(0)+above,below-above));
            }
        }
        ocrLines=List.copyOf(lines);
        invalidate();
        return !ocrLines.isEmpty();
    }
    List<TextIntel.Action> indexOcrActions() {
        var lines=new ArrayList<String>(ocrLines.size());
        for(var line:ocrLines) lines.add(line.text());
        var page=TextIntel.indexPage(lines);
        badges=page.badges();
        invalidate();
        return page.actions();
    }

    int updateFind(String query) {
        List<String> lines=new ArrayList<>(ocrLines.size());
        for(var block:ocrLines) lines.add(block.text());
        var result=TextFind.find(lines,query);
        findMatches=result.lines();
        invalidate();
        return result.count();
    }

    boolean hasOcrLines() { return !ocrLines.isEmpty(); }
    void reset() {
        removeCallbacks(longPress); drawing=false; editing=false; box=null; startBox=null; queuedCrop=null; handle=CropBox.NONE; lasso.reset(); clearTextSelection(); invalidate(); geometryChanged.run();
    }
    CropBox cropBoxForActions() { return drawing || editing ? null : box; }
    boolean hasCrop() { return box!=null; }
    void clearTextSelection() {
        removeCallbacks(longPress);
        range=null; anchor=null; focusHit=null; selecting=false; invalidate();
    }
    private List<TranslationBlock> visibleText() {
        return translationVisible?translated:ocrVisible?ocrLines:List.of();
    }
    private List<String> visibleStrings() {
        List<String> strings=new ArrayList<>();
        for(TranslationBlock b:visibleText()) strings.add(b.text());
        return strings;
    }
    String selectedText() { return range==null ? "" : range.extract(visibleStrings()); }

    CropBox selectedVisualLine() {
        if(focusHit==null || range==null || screen==null || displayed.isEmpty() || drawing || editing) return null;
        List<TranslationBlock> blocks=visibleText();
        int index=focusHit.block();
        if(index<0 || index>=blocks.size()) return null;
        TranslationBlock block=blocks.get(index);
        StaticLayout layout=block.layout();
        int offset=Math.max(0,Math.min(focusHit.offset(),layout.getText().length()-1));
        int visualLine=layout.getLineForOffset(offset);
        float scale=block.scale();
        float left=block.padding()+layout.getLineLeft(visualLine)*block.scaleX();
        float right=block.padding()+layout.getLineRight(visualLine)*block.scaleX();
        float top=block.top()+layout.getLineTop(visualLine)*scale;
        float bottom=block.top()+layout.getLineBottom(visualLine)*scale;
        CropBox pixels=block.geometry().screenshotBounds(left,top,right,bottom);
        return pixels.remap(new CropBox(0,0,screen.getWidth(),screen.getHeight()),asBox(displayed));
    }
    private void measureImage() {
        displayed.setEmpty();
        if (screen == null || getWidth()==0 || getHeight()==0) return;
        float scale=Math.min((float)getWidth()/screen.getWidth(),(float)getHeight()/screen.getHeight());
        float w=scale*screen.getWidth(), h=scale*screen.getHeight();
        displayed.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        RectF old=new RectF(displayed);
        measureImage();
        if (!old.isEmpty() && !displayed.isEmpty()) {
            if(box!=null) box=box.remap(asBox(old),asBox(displayed));
            if(startBox!=null) startBox=startBox.remap(asBox(old),asBox(displayed));
            if(drawing) {
                Matrix reproject=new Matrix();
                reproject.setRectToRect(old,displayed,Matrix.ScaleToFit.FILL);
                lasso.transform(reproject);
            }
        }
        if(restoreQueuedCrop()) post(changed);
        geometryChanged.run();
    }

    private static CropBox asBox(RectF rect) { return new CropBox(rect.left,rect.top,rect.right,rect.bottom); }
    private float dp(float value) { return value*getResources().getDisplayMetrics().density; }

    @Override protected void onDraw(Canvas canvas) {
        if(screen==null || displayed.isEmpty()) return;
        if(introScan!=null) scanRipple.drawScene(canvas,screen,displayed,scanOrigin,scanProgress);
        else canvas.drawBitmap(screen,null,displayed,imagePaint);
        if(box!=null && !drawing) {
            boxRect.set(box.l(),box.t(),box.r(),box.b());
            boxShape.reset();
            boxShape.addRoundRect(boxRect,dp(9),dp(9),Path.Direction.CW);
            canvas.save();
            canvas.clipRect(displayed);
            canvas.clipOutPath(boxShape);
            canvas.drawColor(0x58080808);
            canvas.restore();
            glass.setColor(0x22eeeeee);
            canvas.drawPath(boxShape,glass);
        }
        if(!drawing && !editing) {
            if(ocrVisible && introScan!=null) {
                // Recognition runs as soon as the screenshot arrives. Only the
                // overlay is masked; the recognized, selectable text is not delayed.
                float radius=scanRipple.ocrRadius(displayed,scanOrigin,scanProgress);
                if(radius>0) {
                    scanReveal.rewind();
                    scanReveal.addCircle(displayed.left+displayed.width()*scanOrigin.x,
                        displayed.bottom,radius,Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(scanReveal);
                    drawTextOverlay(canvas);
                    drawBadges(canvas);
                    canvas.restore();
                }
            } else {
                drawTextOverlay(canvas);
                if(ocrVisible) drawBadges(canvas);
            }
        }
        if(drawing) {
            canvas.drawPath(lasso,lineOutline);
            canvas.drawPath(lasso,line);
        }
        else if(box!=null) drawHandles(canvas);
    }

    private void drawHandles(Canvas canvas) {
        handlePaint.setStyle(Paint.Style.STROKE);
        handlePaint.setColor(0xafffffff);
        handlePaint.setStrokeWidth(dp(1.3f));
        canvas.drawPath(boxShape,handlePaint);
        handlePaint.setStyle(Paint.Style.FILL);
        float span=Math.min(dp(19),Math.min(box.width(),box.height())*.26f);
        for(int x:new int[]{-1,1}) for(int y:new int[]{-1,1}) {
            float cx=x>0?box.r():box.l(),cy=y>0?box.b():box.t();
            float rr=Math.min(dp(8),span*.6f);
            Path corner=new Path();
            corner.moveTo(cx-x*span,cy);
            corner.lineTo(cx-x*rr,cy);
            corner.quadTo(cx,cy,cx,cy-y*rr);
            corner.lineTo(cx,cy-y*span);
            handlePaint.setStyle(Paint.Style.STROKE);
            handlePaint.setStrokeWidth(dp(5));
            handlePaint.setColor(0xbb1c1c1c);
            canvas.drawPath(corner,handlePaint);
            handlePaint.setStrokeWidth(dp(2.8f));
            handlePaint.setColor(0xfff8f8f8);
            canvas.drawPath(corner,handlePaint);
        }
        handlePaint.setStyle(Paint.Style.STROKE);
        float cx=(box.l()+box.r())/2,cy=(box.t()+box.b())/2;
        float half=Math.min(dp(8),span/2);
        for(int pass=0;pass<2;pass++) {
            handlePaint.setColor(pass==0?0xbb1c1c1c:0xfff8f8f8);
            handlePaint.setStrokeWidth(dp(pass==0?4.7f:2.4f));
            canvas.drawLine(cx-half,box.t(),cx+half,box.t(),handlePaint);
            canvas.drawLine(cx-half,box.b(),cx+half,box.b(),handlePaint);
            canvas.drawLine(box.l(),cy-half,box.l(),cy+half,handlePaint);
            canvas.drawLine(box.r(),cy-half,box.r(),cy+half,handlePaint);
        }
    }
    private void drawTextOverlay(Canvas canvas) {
        List<TranslationBlock> blocks=visibleText();
        if(blocks.isEmpty()) return;
        canvas.save();
        canvas.clipRect(displayed);
        if (box!=null) canvas.clipPath(boxShape);
        canvas.translate(displayed.left,displayed.top);
        canvas.scale(displayed.width()/screen.getWidth(),displayed.height()/screen.getHeight());
        for (int i=0;i<blocks.size();i++) {
            TranslationBlock block=blocks.get(i);
            OcrGeometry g=block.geometry();
            canvas.save();
            canvas.translate(g.x(),g.y());
            canvas.rotate(g.angleDegrees());
            // Cover the source lettering instead of letting it ghost through the overlay.
            float padding=Math.min(g.height()*.10f,6f);
            float corner=Math.min(8f,Math.min(g.height()*.22f,g.width()*.22f));
            ocrBackground.setColor(block.backdrop().surface());
            canvas.drawRoundRect(-padding,-padding,g.width()+padding,g.height()+padding,corner,corner,ocrBackground);
            canvas.clipRect(0,0,g.width(),g.height());
            StaticLayout text=block.layout();
            canvas.translate(block.padding(),block.top());
            canvas.scale(block.scaleX(),block.scale());
            if(range!=null && i>=range.first() && i<=range.last()) {
                selectionPath.reset();
                text.getSelectionPath(i==range.first()?range.start():0,
                    i==range.last()?range.end():text.getText().length(),selectionPath);
                highlight.setColor(block.backdrop().selection());
                canvas.drawPath(selectionPath,highlight);
            }
            List<TextFind.Span> found=ocrVisible && i<findMatches.size()?findMatches.get(i):List.of();
            if(found.isEmpty()) {
                text.draw(canvas);
            } else {
                findPath.reset();
                for(var span:found) {
                    selectionPath.reset();
                    text.getSelectionPath(span.start(),span.end(),selectionPath);
                    findPath.addPath(selectionPath);
                }
                canvas.drawPath(findPath,findInk);
                canvas.save();
                canvas.clipOutPath(findPath);
                text.draw(canvas);
                canvas.restore();
                canvas.save();
                canvas.clipPath(findPath);
                var paint=text.getPaint();
                int original=paint.getColor();
                try {
                    paint.setColor(0xff202020);
                    text.draw(canvas);
                } finally {
                    paint.setColor(original);
                    canvas.restore();
                }
            }
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawBadges(Canvas canvas) {
        if(badges.isEmpty()) return;
        float sx=displayed.width()/screen.getWidth(),sy=displayed.height()/screen.getHeight();
        for(var badge:badges) {
            if(badge.line()<0 || badge.line()>=ocrLines.size()) continue;
            var block=ocrLines.get(badge.line());
            var layout=block.layout();
            int line=layout.getLineForOffset(badge.start());
            int end=Math.min(badge.end(),layout.getLineEnd(line));
            float startX=layout.getPrimaryHorizontal(badge.start());
            float endX=layout.getPrimaryHorizontal(end);
            float scale=block.scale();
            var pos=block.geometry().screenshotBounds(
                block.padding()+Math.min(startX,endX)*block.scaleX(),block.top()+layout.getLineTop(line)*scale,
                block.padding()+Math.max(startX,endX)*block.scaleX(),block.top()+layout.getLineBottom(line)*scale);
            boolean numbered=badge.number()>0;
            String n=numbered?Integer.toString(badge.number()):"";
            float w=numbered?Math.max(dp(18),badgeText.measureText(n)+dp(8)):dp(10);
            float h=w;
            float left=Math.max(displayed.left,Math.min(displayed.right-w,displayed.left+pos.l()*sx));
            float top=displayed.top+pos.t()*sy-h-dp(2);
            if(top<displayed.top) top=Math.min(displayed.bottom-h,displayed.top+pos.b()*sy+dp(2));
            float x=left+w/2,y=top+h/2;
            badgePaint.setColor(0xdb171717);
            canvas.drawCircle(x,y,w/2+dp(1),badgePaint);
            badgePaint.setColor(badge.kind().badgeColor);
            canvas.drawCircle(x,y,w/2,badgePaint);
            if(numbered) canvas.drawText(n,x,y-(badgeText.ascent()+badgeText.descent())/2,badgeText);
        }
    }

    private TextRange.Hit hit(float x,float y,boolean nearest) {
        if(screen==null || displayed.isEmpty() || visibleText().isEmpty()) return null;
        float px=(x-displayed.left)*screen.getWidth()/displayed.width();
        float py=(y-displayed.top)*screen.getHeight()/displayed.height();
        TextRange.Hit best=null;
        float distance=Float.MAX_VALUE;
        List<TranslationBlock> blocks=visibleText();
        for(int i=0;i<blocks.size();i++) {
            TranslationBlock b=blocks.get(i);
            OcrGeometry g=b.geometry();
            double a=Math.toRadians(g.angleDegrees());
            double cos=Math.cos(a),sin=Math.sin(a);
            float dx=px-g.x(),dy=py-g.y();
            float bx=(float)(dx*cos+dy*sin),by=(float)(dy*cos-dx*sin);
            float outX=Math.max(-bx,Math.max(0,bx-g.width()));
            float outY=Math.max(-by,Math.max(0,by-g.height()));
            float d=outX*outX+outY*outY;
            if(d>=distance || (!nearest && d>0)) continue;
            StaticLayout l=b.layout();
            int line=l.getLineForVertical((int)((by-b.top())/b.scale()));
            int off=l.getOffsetForHorizontal(line,(bx-b.padding())/b.scaleX());
            if(off==l.getLineEnd(line) && off>l.getLineStart(line)) off--;
            best=new TextRange.Hit(i,off);
            distance=d;
        }
        return best;
    }
    private void beginTextSelection() {
        if(drawing || editing) return;
        TextRange.Hit h=hit(downX,downY,false);
        if(h==null) return;
        anchor=h; selecting=true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        extendText(h);
    }
    private void extendText(TextRange.Hit h) {
        if(h==null || anchor==null) return;
        range=TextRange.between(anchor,h,visibleStrings());
        focusHit=h;
        invalidate(); textChanged.run(); geometryChanged.run();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(screen==null || displayed.isEmpty()) return false;
        int action=event.getActionMasked();
        float px=event.getX(), py=event.getY();
        float x=Math.max(displayed.left,Math.min(displayed.right,px));
        float y=Math.max(displayed.top,Math.min(displayed.bottom,py));
        switch(action) {
            case MotionEvent.ACTION_DOWN:
                handle=box==null?CropBox.NONE:box.hit(px,py,dp(15));
                downOnImage=displayed.contains(px,py);
                rawDownX=px; rawDownY=py;
                tapCandidate=true;
                outsideTap=box!=null && !box.contains(px,py);
                downX=x; downY=y; startBox=box;
                if(downOnImage && ((handle==CropBox.NONE && box==null) || handle==CropBox.MOVE))
                    postDelayed(longPress,ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                if(selecting) { extendText(hit(x,y,true)); return true; }
                float dx=x-downX,dy=y-downY;
                if(!CropBox.isTap(rawDownX,rawDownY,px,py,slop)) {
                    outsideTap=false;
                    tapCandidate=false;
                }
                if(!downOnImage && handle==CropBox.NONE) return true;
                if(!drawing && !editing && Math.hypot(dx,dy)>slop) {
                    removeCallbacks(longPress);
                    clearTextSelection(); textChanged.run();
                    if(handle!=CropBox.NONE && startBox!=null) editing=true;
                    else {
                        int next=java.util.concurrent.ThreadLocalRandom.current()
                            .nextInt(lastLassoColor<0?LASSO_COLORS.length:LASSO_COLORS.length-1);
                        if(lastLassoColor>=0 && next>=lastLassoColor) next++;
                        lastLassoColor=next;
                        line.setColor(LASSO_COLORS[next]);
                        lasso.reset(); lasso.moveTo(downX,downY); drawing=true;
                    }
                    geometryChanged.run();
                }
                if(editing) {
                    box=startBox.adjusted(handle,dx,dy,asBox(displayed),dp(40));
                    invalidate();
                } else if(drawing) { lasso.lineTo(x,y); invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(longPress);
                if(selecting) {
                    extendText(hit(x,y,true)); selecting=false; anchor=null; startBox=null; return true;
                }
                boolean blankTap=tapCandidate && !drawing && !editing && CropBox.isTap(rawDownX,rawDownY,px,py,slop)
                    && (!displayed.contains(px,py) || hit(px,py,false)==null);
                if(editing) {
                    box=startBox.adjusted(handle,x-downX,y-downY,asBox(displayed),dp(40));
                    editing=false;
                    boolean moved=!box.equals(startBox);
                    startBox=null; invalidate();
                    if(moved) changed.run();
                    geometryChanged.run();
                } else if(drawing) {
                    lasso.lineTo(x,y); lasso.close(); drawing=false;
                    RectF bounds=new RectF(); lasso.computeBounds(bounds,true); lasso.reset();
                    if(bounds.width()>=dp(18) && bounds.height()>=dp(18)) {
                        box=asBox(bounds);
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        changed.run();
                    }
                    startBox=null; invalidate(); geometryChanged.run();
                } else if(outsideTap && box!=null && box.isOutsideTap(rawDownX,rawDownY,px,py,slop)) {
                    reset();
                    changed.run();
                } else {
                    startBox=null; clearTextSelection(); textChanged.run();
                }
                if(blankTap) blankTapped.run();
                performClick(); return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                outsideTap=false;
                tapCandidate=false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                if(drawing || editing) {
                    box=startBox; drawing=false; editing=false; lasso.reset(); invalidate();
                }
                startBox=null; selecting=false; anchor=null; geometryChanged.run();
                return true;
            default: return true;
        }
    }
    @Override public boolean performClick() { return super.performClick(); }
    Crop selection() {
        if(screen==null) return null;
        if(box==null || displayed.isEmpty()) return new Crop(screen,0,0);
        CropBox.Pixels p=box.pixels(asBox(displayed),screen.getWidth(),screen.getHeight());
        if(p.width()<=0 || p.height()<=0) return null;
        return new Crop(Bitmap.createBitmap(screen,p.x(),p.y(),p.width(),p.height()),p.x(),p.y());
    }
}
