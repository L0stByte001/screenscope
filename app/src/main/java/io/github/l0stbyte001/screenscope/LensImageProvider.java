package io.github.l0stbyte001.screenscope;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.ProxyFileDescriptorCallback;
import android.os.storage.StorageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.OpenableColumns;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;

/** App-private, read-only image, held in memory only. */
public final class LensImageProvider extends ContentProvider {
    private static volatile Image selected;
    private record Image(String id,byte[] jpg) {}
    static synchronized Uri prepare(Context context,byte[] jpg) {
        Image next=new Image(UUID.randomUUID().toString(),jpg);
        selected=next;
        return new Uri.Builder().scheme("content").authority(context.getPackageName()+".lens")
            .appendPath(next.id()).appendPath("selection.jpg").build();
    }
    static synchronized void release(Uri uri) {
        if(find(uri)!=null) selected=null;
    }
    private static Image find(Uri uri) {
        Image image=selected;
        return uri!=null && image!=null && uri.getPathSegments().size()==2
            && image.id().equals(uri.getPathSegments().get(0)) && "selection.jpg".equals(uri.getLastPathSegment())?image:null;
    }
    static boolean available(Uri uri) { return find(uri)!=null; }
    private Handler worker;
    @Override public boolean onCreate() {
        HandlerThread thread=new HandlerThread("lens-image-provider");
        thread.start();
        worker=new Handler(thread.getLooper());
        return true;
    }
    @Override public String getType(Uri uri) { return available(uri)?"image/jpeg":null; }
    @Override public Cursor query(Uri uri,String[] columns,String selection,String[] args,String order) {
        String[] result=columns==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:columns;
        MatrixCursor cursor=new MatrixCursor(result);
        Image image=find(uri);
        if(image!=null) {
            Object[] row=new Object[result.length];
            for(int i=0;i<row.length;i++) {
                if(OpenableColumns.DISPLAY_NAME.equals(result[i])) row[i]="selection.jpg";
                if(OpenableColumns.SIZE.equals(result[i])) row[i]=image.jpg().length;
            }
            cursor.addRow(row);
        }
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        Image image=find(uri);
        if(image==null || !"r".equals(mode)) throw new FileNotFoundException();
        try {
            return getContext().getSystemService(StorageManager.class).openProxyFileDescriptor(
                ParcelFileDescriptor.MODE_READ_ONLY,new ProxyFileDescriptorCallback() {
                    @Override public long onGetSize() { return image.jpg().length; }
                    @Override public int onRead(long offset,int size,byte[] buffer) {
                        if(offset<0 || offset>=image.jpg().length) return 0;
                        int count=Math.min(Math.min(size,buffer.length),image.jpg().length-(int)offset);
                        System.arraycopy(image.jpg(),(int)offset,buffer,0,count);
                        return count;
                    }
                    @Override public void onRelease() {}
                },worker);
        } catch(IOException | RuntimeException e) {
            throw new FileNotFoundException("Selected image cannot be opened");
        }
    }
    @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args) { throw new UnsupportedOperationException(); }
}
