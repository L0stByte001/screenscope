package io.github.l0stbyte001.screenscope;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.google.android.material.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.io.IOException;

public final class QrSourceActivity extends Activity {
    static final String SOURCE="source", CAMERA="camera", GALLERY="gallery";
    private static final int CAPTURE=201, PICK=202;
    private LinearLayout results;
    private ImageView image;
    private TextView status;
    private File cameraFile;
    private QrJob job;
    private int request;
    private boolean returning;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        var page=MaterialUi.page(this);
        page.addView(MaterialUi.text(this,"Scan QR code",27,R.attr.colorOnSurface));
        var back=MaterialUi.button(this,"Back to screenshot",false);
        back.setOnClickListener(v -> returnToScreenshot());
        page.addView(back);
        if(android.os.Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::returnToScreenshot);
        status=MaterialUi.text(this,"Opening image source…",15,R.attr.colorOnSurfaceVariant);
        page.addView(status);
        image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("Image selected for QR scanning");
        page.addView(image,new LinearLayout.LayoutParams(-1,MaterialUi.dp(this,230)));
        results=new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        page.addView(results);
        var scroll=new ScrollView(this);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
        if(state==null) {
            String source=getIntent().getStringExtra(SOURCE);
            if(source!=null) page.post(() -> choose(source));
        } else {
            String name=state.getString("cameraFile");
            if(name!=null && name.matches("photo-[0-9]+\\.jpg")) cameraFile=new File(cameraDir(),name);
        }
    }
    private File cameraDir() { return new File(getCacheDir(),"qr-camera"); }
    private void choose(String source) {
        try {
            if(CAMERA.equals(source)) {
                File dir=cameraDir();
                if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cache unavailable");
                File[] old=dir.listFiles();
                if(old!=null) for(File f:old) if(System.currentTimeMillis()-f.lastModified()>3600000L) f.delete();
                clearCameraFile();
                cameraFile=File.createTempFile("photo-",".jpg",dir);
                Uri output=FileProvider.getUriForFile(this,getPackageName()+".selection",cameraFile);
                Intent intent=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,output)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("QR photo",output));
                startActivityForResult(intent,CAPTURE);
            } else {
                if(android.os.Build.VERSION.SDK_INT>=33) {
                    try {
                        startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"),PICK);
                        return;
                    } catch(android.content.ActivityNotFoundException ignored) {}
                }
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);
            }
        } catch(IOException | RuntimeException error) {
            clearCameraFile();
            status.setText(CAMERA.equals(source)?"Could not open the camera.":"Could not open the image picker.");
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if(cameraFile!=null) out.putString("cameraFile",cameraFile.getName());
    }
    @Override @SuppressWarnings("deprecation") protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code!=CAPTURE && code!=PICK) return;
        File photo=code==CAPTURE?cameraFile:null;
        if(code==CAPTURE) cameraFile=null;
        if(result!=RESULT_OK) {
            if(photo!=null) photo.delete();
            returnToScreenshot();
            return;
        }
        Uri uri=data==null?null:data.getData();
        Bitmap thumb=code==CAPTURE && data!=null && data.getExtras()!=null ? data.getExtras().getParcelable("data",Bitmap.class):null;
        if(job!=null) { job.cancel(); job=null; }
        results.removeAllViews();
        image.setImageDrawable(null);
        status.setText("Reading image…");
        int token=++request;
        new Thread(() -> {
            Bitmap bitmap=null;
            try {
                if(photo!=null && photo.length()>0) bitmap=readImage(ImageDecoder.createSource(photo));
                else if(code==PICK && uri!=null && "content".equals(uri.getScheme()))
                    bitmap=readImage(ImageDecoder.createSource(getContentResolver(),uri));
                else bitmap=thumb;
            } catch(IOException | RuntimeException ignored) {
                if(code==CAPTURE) bitmap=thumb;
            } finally { if(photo!=null) photo.delete(); }
            Bitmap prepared=bitmap;
            runOnUiThread(() -> scan(token,prepared));
        },"qr-import").start();
    }
    private static Bitmap readImage(ImageDecoder.Source input) throws IOException {
        return ImageDecoder.decodeBitmap(input,(decoder,metadata,source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w=metadata.getSize().getWidth(), h=metadata.getSize().getHeight(), edge=Math.max(w,h);
            if(edge>1600) decoder.setTargetSize(Math.max(1,(int)(1600L*w/edge)),Math.max(1,(int)(1600L*h/edge)));
        });
    }
    private void scan(int token,Bitmap bitmap) {
        if(token!=request || isDestroyed()) return;
        if(bitmap==null) { status.setText("Could not read the image. Try another one."); return; }
        image.setImageBitmap(bitmap);
        status.setText("Scanning for a QR code locally…");
        job=new QrJob(this,bitmap,(raw,error) -> {
            job=null;
            if(token!=request || isDestroyed()) return;
            if(raw==null) { status.setText(error==null?"No QR found. Try a closer photo.":error); return; }
            status.setText("QR found. Nothing has been opened.");
            show(QrPayload.parse(raw));
        });
        job.start();
    }
    private void show(QrPayload qr) {
        results.addView(MaterialUi.text(this,QrActions.describe(qr),16,R.attr.colorOnSurface));
        if(qr.web()!=null)
            action("Open link",() -> confirm("Open in your default browser?",""+qr.web(),() -> {
                Intent intent=QrActions.browserIntent(this,Uri.parse(qr.web().toString()));
                if(intent==null) status.setText("Choose a default browser in Android settings first.");
                else launch(intent);
            }));
        else if(qr.usableWifi())
            action("Add Wi-Fi",() -> confirm("Add Wi-Fi network?",qr.wifi().getSsid()+"\nAndroid will ask you to confirm.",() -> {
                try { launch(QrActions.wifiIntent(qr)); }
                catch(IllegalArgumentException ex) { status.setText("Android could not use these Wi-Fi details."); }
            }));
        if(qr.web()!=null || qr.usableWifi()) action("Raw data",() -> {
            TextView raw=MaterialUi.text(this,qr.raw(),15,R.attr.colorOnSurface);
            int inset=MaterialUi.dp(this,24);
            raw.setPadding(inset,0,inset,0);
            ScrollView scroll=new ScrollView(this);
            scroll.addView(raw);
            new MaterialAlertDialogBuilder(this).setTitle("Raw data").setView(scroll).setPositiveButton("Done",null).show();
        });
    }
    private void confirm(String title,String detail,Runnable approved) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail).setNegativeButton("Cancel",null)
            .setPositiveButton("Continue",(d,n) -> approved.run()).show();
    }
    private void action(String label,Runnable next) {
        var b=MaterialUi.button(this,label,false);
        results.addView(b,new LinearLayout.LayoutParams(-1,-2));
        b.setOnClickListener(v -> next.run());
    }
    private void launch(Intent i) {
        try { startActivity(i); } catch(RuntimeException e) { status.setText("Could not open another app."); }
    }
    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        returnToScreenshot();
    }

    private void returnToScreenshot() {
        if(returning) return;
        returning=true;
        finish();
    }

    private void clearCameraFile() {
        if(cameraFile!=null) { cameraFile.delete(); cameraFile=null; }
    }
    @Override protected void onDestroy() {
        if(job!=null) job.cancel();
        if(!isChangingConfigurations()) clearCameraFile();
        super.onDestroy();
    }
}
