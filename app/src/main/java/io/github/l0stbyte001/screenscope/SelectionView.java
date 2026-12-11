package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.HapticFeedbackConstants;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.ArrayList;
import java.util.List;
import com.google.mlkit.vision.text.Text;

final class SelectionView extends View {
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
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
    record Block(String text,OcrGeometry geometry,int sourceLines) {}
    private record TranslationBlock(OcrGeometry geometry,float padding,StaticLayout layout,OverlayPalette palette) {
        float scale() { return Math.min(1,Math.max(1,geometry.height()-2*padding)/Math.max(1,layout.getHeight())); }
        float top() { return (geometry.height()-layout.getHeight()*scale())/2; }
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
        setBackgroundColor(0xff101010);
        handlePaint.setStrokeCap(Paint.Cap.ROUND);
        ocrText.setColor(0xfffafafa);
        ocrText.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
    }
    void setScreen(Bitmap bitmap) { setScreen(bitmap,null); }
    void setScreen(Bitmap bitmap,CropBox crop) {
        screen=bitmap;
        clearOcr();
        reset();
        measureImage();
        queuedCrop=crop;
        restoreQueuedCrop();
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
    static List<Block> translationBlocks(Text doc,Crop crop) {
        ArrayList<Block> blocks=new ArrayList<>();
        for (Text.TextBlock block:doc.getTextBlocks()) {
            String text=block.getText().trim();
            if (text.isEmpty()) continue;
            Point[] c=block.getCornerPoints();
            OcrGeometry geometry=null;
            if (c!=null && c.length>=4 && c[0]!=null && c[1]!=null && c[3]!=null)
                geometry=OcrGeometry.rotated(c[0].x,c[0].y,c[1].x,c[1].y,c[3].x,c[3].y,crop.x(),crop.y());
            Rect box=block.getBoundingBox();
            if (geometry==null && box!=null)
                geometry=OcrGeometry.axisAligned(box.left,box.top,box.right,box.bottom,crop.x(),crop.y());
            if (geometry!=null) blocks.add(new Block(text,geometry,Math.max(1,block.getLines().size())));
        }
        if (blocks.isEmpty() && !doc.getText().trim().isEmpty()) {
            // A recognizer can omit positioning; use the OCR crop rather than dropping the text.
            OcrGeometry area=OcrGeometry.axisAligned(0,0,crop.bitmap().getWidth(),crop.bitmap().getHeight(),crop.x(),crop.y());
            if (area!=null) blocks.add(new Block(doc.getText(),area,Math.max(1,doc.getText().split("\n").length)));
        }
        return List.copyOf(blocks);
    }
    void setTranslation(List<Block> blocks,List<String> translations) {
        ArrayList<TranslationBlock> frames=new ArrayList<>();
        for (int i=0;i<blocks.size();i++) {
            Block block=blocks.get(i);
            String translation=translations.get(i).trim();
            if (translation.isEmpty()) continue;
            OcrGeometry g=block.geometry();
            float lineHeight=g.height()/block.sourceLines();
            float pad=Math.min(lineHeight*0.10f,Math.min(g.width(),g.height())*0.10f);
            int width=Math.max(1,(int)(g.width()-2*pad));
            float height=Math.max(1,g.height()-2*pad);
            float max=Math.max(1,lineHeight*0.88f);
            float lo=1, hi=max;
            StaticLayout best=layout(translation,width,lo);
            for (int step=0;step<9;step++) {
                float size=(lo+hi)/2;
                StaticLayout candidate=layout(translation,width,size);
                if (candidate.getHeight()<=height) { best=candidate; lo=size; }
                else hi=size;
            }
            frames.add(styledBlock(g,pad,best));
        }
        translated=List.copyOf(frames);
        invalidate();
    }
    private TranslationBlock styledBlock(OcrGeometry g,float pad,StaticLayout layout) {
        OverlayPalette palette=OverlayPalette.sample(this::screenPixel,g.x(),g.y(),g.width(),g.height(),g.angleDegrees());
        layout.getPaint().setColor(palette.ink);
        return new TranslationBlock(g,pad,layout,palette);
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

    private StaticLayout layout(String text,int width,float size) {
        TextPaint paint=new TextPaint(ocrText);
        paint.setTextSize(size);
        return StaticLayout.Builder.obtain(text,0,text.length(),paint,width)
            .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
    }
    boolean setOcr(Text doc,Crop crop) {
        ArrayList<TranslationBlock> lines=new ArrayList<>();
        for (Text.TextBlock block:doc.getTextBlocks()) {
            for (Text.Line ln:block.getLines()) {
                if (ln.getText().trim().isEmpty()) continue;
                OcrGeometry geom=null;
                Point[] corners=ln.getCornerPoints();
                if (corners!=null && corners.length>=4 && corners[0]!=null && corners[1]!=null && corners[3]!=null) {
                    geom=OcrGeometry.rotated(corners[0].x,corners[0].y,corners[1].x,corners[1].y,
                        corners[3].x,corners[3].y,crop.x(),crop.y());
                }
                Rect box=ln.getBoundingBox();
                if (geom==null && box!=null)
                    geom=OcrGeometry.axisAligned(box.left,box.top,box.right,box.bottom,crop.x(),crop.y());
                if (geom!=null) {
                    float pad=Math.min(geom.height()*0.10f,geom.width()*0.10f);
                    int width=Math.max(1,(int)(geom.width()-2*pad));
                    float size=geom.height()*0.79f;
                    ocrText.setTextSize(size);
                    float measured=ocrText.measureText(ln.getText());
                    if(measured>width-1) size*=Math.max(1,width-1)/measured;
                    lines.add(styledBlock(geom,pad,layout(ln.getText(),width,Math.max(1,size))));
                }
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
        float left=block.padding()+layout.getLineLeft(visualLine)*scale;
        float right=block.padding()+layout.getLineRight(visualLine)*scale;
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
        canvas.drawBitmap(screen,null,displayed,imagePaint);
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
            drawTextOverlay(canvas);
            if(ocrVisible) drawBadges(canvas);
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
            canvas.clipRect(0,0,g.width(),g.height());
            ocrBackground.setColor(block.palette().textSurface);
            canvas.drawRect(0,0,g.width(),g.height(),ocrBackground);
            StaticLayout text=block.layout();
            canvas.translate(block.padding(),block.top());
            canvas.scale(block.scale(),block.scale());
            if(range!=null && i>=range.first() && i<=range.last()) {
                selectionPath.reset();
                text.getSelectionPath(i==range.first()?range.start():0,
                    i==range.last()?range.end():text.getText().length(),selectionPath);
                highlight.setColor(block.palette().selection);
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
                block.padding()+Math.min(startX,endX)*scale,block.top()+layout.getLineTop(line)*scale,
                block.padding()+Math.max(startX,endX)*scale,block.top()+layout.getLineBottom(line)*scale);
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
            int off=l.getOffsetForHorizontal(line,(bx-b.padding())/b.scale());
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
