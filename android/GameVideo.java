package vn.blockiq.assist;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;

// All calls run on the capture worker. Only publish a finalized MP4.
final class GameVideo {
    private final ContentResolver store;
    private final MediaRecorder encoder=new MediaRecorder();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect src=new Rect(),dst=new Rect();
    private Uri uri;
    private ParcelFileDescriptor file;
    private Surface surface;
    private Bitmap bitmap;
    private int[] rgb;
    private long last;
    private boolean started;

    GameVideo(ContentResolver store){this.store=store;}

    void start(int width,int height,Runnable failed) throws IOException {
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,"BlockIQ-"+System.currentTimeMillis()+".mp4");
        values.put(MediaStore.MediaColumns.MIME_TYPE,"video/mp4");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/BlockIQ");
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        uri=store.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
        if(uri==null) throw new IOException("No video entry");
        file=store.openFileDescriptor(uri,"rw");
        if(file==null) throw new IOException("No video file");
        src.set(0,0,width,height);
        dst.set(0,0,width,Math.round(height/16f)*16);
        encoder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        encoder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        encoder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        encoder.setVideoSize(dst.width(),dst.height());
        encoder.setVideoFrameRate(24);
        encoder.setVideoEncodingBitRate(3000000);
        encoder.setOutputFile(file.getFileDescriptor());
        encoder.setOnErrorListener((r,what,extra)->failed.run());
        encoder.prepare();
        surface=encoder.getSurface();
        encoder.start();
        started=true;
    }

    void frame(Image image){
        long now=SystemClock.elapsedRealtime();
        if(now-last<40) return;
        Image.Plane plane=image.getPlanes()[0];
        ByteBuffer buf=plane.getBuffer();
        int stride=plane.getRowStride(),step=plane.getPixelStride(),h=image.getHeight(),w=image.getWidth();
        boolean packed=step==4 && stride%4==0 && buf.remaining()>=stride*h;
        int wide=packed?stride/4:w;
        if(bitmap==null || bitmap.getWidth()!=wide){
            bitmap=Bitmap.createBitmap(wide,h,Bitmap.Config.ARGB_8888);
            bitmap.setHasAlpha(false);
        }
        if(packed) bitmap.copyPixelsFromBuffer(buf.duplicate());
        else{
            if(rgb==null) rgb=new int[w*h];
            Vision.copyRgb(buf,stride,step,w,h,rgb);
            bitmap.setPixels(rgb,0,w,0,0,w,h);
        }
        draw(now);
    }

    void tick(){
        long now=SystemClock.elapsedRealtime();
        if(bitmap!=null && now-last>=500) draw(now);
    }

    private void draw(long now){
        Canvas canvas=surface.lockHardwareCanvas();
        try{canvas.drawBitmap(bitmap,src,dst,paint);}
        finally{surface.unlockCanvasAndPost(canvas);}
        last=now;
    }

    boolean finish(boolean publish){
        boolean ok=false;
        try{
            if(started){
                if(publish && bitmap!=null) draw(SystemClock.elapsedRealtime());
                encoder.stop();
                ok=publish && last!=0;
            }
        }catch(RuntimeException e){android.util.Log.w("BlockIQ","Video stop",e);}
        finally{
            if(surface!=null) surface.release();
            encoder.release();
            if(file!=null) try{file.close();}catch(IOException e){ok=false;}
        }
        if(uri==null) return false;
        try{
            if(ok){
                ContentValues done=new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING,0);
                if(store.update(uri,done,null,null)==1) return true;
            }
        }catch(RuntimeException e){android.util.Log.w("BlockIQ","Video publish",e);}
        try{store.delete(uri,null,null);}catch(RuntimeException ignored){}
        return false;
    }
}
