package vn.blockiq.assist;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import java.util.Arrays;

public class Reader extends Service {
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader frames;
    private HandlerThread worker;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Notification.Builder notice;
    private Notification.Action stopSession,stopVideo;
    private GameVideo video;
    private boolean recording;
    private String noticeText="Đang đọc bàn cờ";
    static boolean isRecording(){return running!=null && running.recording;}
    static void record(boolean start){
        Reader r=running;
        if(r==null || r.ended) return;
        r.bg.post(()->{
            if(r.ended) return;
            if(start) r.startVideo();
            else r.finishVideo(true);
        });
    }
    private void publishNotice(){
        notice.setContentTitle(recording?"BlockIQ · Đang quay video":"BlockIQ đang đọc màn hình")
            .setContentText(noticeText)
            .setActions(recording?new Notification.Action[]{stopVideo,stopSession}:new Notification.Action[]{stopSession});
        getSystemService(NotificationManager.class).notify(1,notice.build());
    }
    private void videoStatus(boolean active,String text){
        ui.post(()->{
            if(!ended){
                recording=active;
                Main main=Main.owner.get();
                if(main!=null) main.recording(active);
                BoardWindow.recording(active);
                publishNotice();
            }
            if(!active || !ended) android.widget.Toast.makeText(this,text,android.widget.Toast.LENGTH_LONG).show();
        });
    }
    private void startVideo(){
        if(video!=null || ended) return;
        try{
            GameVideo clip=new GameVideo(getContentResolver());
            video=clip;
            clip.start(frames.getWidth(),frames.getHeight(),()->{
                if(video==clip) finishVideo(false);
            });
            videoStatus(true,"Đang quay · Dừng quay trong thông báo BlockIQ");
            display.setSurface(null);
            display.setSurface(frames.getSurface());
        }catch(Exception e){
            android.util.Log.w("BlockIQ","Video start",e);
            if(video!=null) finishVideo(false);
            else videoStatus(false,"Không thể mở bộ quay video");
        }
    }
    private void finishVideo(boolean save){
        GameVideo clip=video;
        if(clip==null) return;
        video=null;
        boolean ok=clip.finish(save);
        videoStatus(false,ok?"Đã lưu video trong Movies/BlockIQ":"Không lưu được video. Kiểm tra dung lượng hoặc thử quay lâu hơn.");
    }
    private Solver lastPlan;
    private String lastIssue;
    private static Reader running;
    private volatile Vision manual;

    static boolean edit(Vision input){
        Reader reader=running;
        if(reader==null || reader.ended) return false;
        reader.manual=input;
        reader.bg.post(()->{
            reader.bg.removeCallbacks(reader.confirm);
            reader.stable.reset();
            if(input!=reader.manual || reader.ended) return;
            if(reader.latest!=null){reader.latest.close();reader.latest=null;}
            if(input==null){
                reader.idleTicks=0;
                reader.ui.post(()->reader.update(null,null));
            }else{
                Solver result=new Solver(input.board,input.codes,reader.combo,reader.miss);
                reader.ui.post(()->reader.update(input,result));
            }
        });
        return true;
    }
    private void update(Vision v,Solver plan){
        if(manual!=null && manual!=v || manual==null && v!=null && v.w==0) return;
        String issue=v==null?"Chưa nhận được hình":v.issue;
        if(ended || (plan==lastPlan && java.util.Objects.equals(lastIssue,issue))) return;
        lastIssue=issue;
        lastPlan=plan;
        Main main=Main.owner.get();
        if(main!=null) main.update(v,plan,issue);
        BoardWindow.render(v,plan,issue);
        String text=plan==null?issue:plan.slot<0?"Hết nước đi":
            "Khối "+new String[]{"trái","giữa","phải"}[plan.slot]+" → "+"ABCDEFGH".charAt(plan.anchor%8)+(plan.anchor/8+1);
        noticeText=(manual!=null?"Thủ công · ":"")+text;
        publishNotice();
    }
    private static final long SCAN_MS=1000;
    private Image latest;
    private int idleTicks;
    private int[] pixels;
    private volatile boolean ended;
    private Handler bg;
    private final StableBoard stable=new StableBoard();
    private final Runnable scan=new Runnable(){
        public void run(){
            if(ended) return;
            bg.postDelayed(this,SCAN_MS);
            if(video!=null) try{video.tick();}catch(RuntimeException e){finishVideo(false);}
            if(manual!=null) return;
            if(latest!=null){
                read();
                return;
            }
            // A static screen may stop producing frames. Reattach the same
            // surface before retiring a hint, without opening a new projection.
            if(++idleTicks%4!=0) return;
            if(idleTicks==8){
                bg.removeCallbacks(confirm);
                stable.reset();
                ui.post(()->update(null,null));
            }
            try{
                display.setSurface(null);
                display.setSurface(frames.getSurface());
            }catch(IllegalStateException | SecurityException e){stopSelf();}
        }
    };
    private final Runnable confirm=()->{
        if(ended || manual!=null) return;
        // Check for a newer frame, even if its normal sampling tick is still queued.
        if(read()) return;
        Vision v=stable.commit();
        if(v!=null) analyze(v);
    };
    private Vision previous;
    private Solver plan;
    private int combo,miss;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null && "save".equals(intent.getAction())){
            if(projection==null) stopSelf(); else record(false);
            return START_NOT_STICKY;
        }
        if(intent!=null && "stop".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(projection!=null) return START_NOT_STICKY;
        if(intent==null || !intent.hasExtra("grant")){stopSelf();return START_NOT_STICKY;}
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("live","Đọc bàn cờ",NotificationManager.IMPORTANCE_LOW));
            PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Reader.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
            PendingIntent save=PendingIntent.getService(this,3,new Intent(this,Reader.class).setAction("save"),PendingIntent.FLAG_IMMUTABLE);
            stopSession=new Notification.Action.Builder(null,"Dừng chia sẻ",stop).build();
            stopVideo=new Notification.Action.Builder(null,"Dừng quay",save).build();
            notice=new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentIntent(PendingIntent.getActivity(this,2,new Intent(this,Main.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE))
                .setContentTitle("BlockIQ đang đọc màn hình").setContentText("Phân tích trên điện thoại")
                .addAction(stopSession).setOngoing(true).setOnlyAlertOnce(true);
            startForeground(1,notice.build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Intent data=intent.getParcelableExtra("grant");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,data);
            projection.registerCallback(new MediaProjection.Callback(){
                @Override public void onStop(){
                    if(ended) return;
                    android.widget.Toast.makeText(Reader.this,"Chia sẻ đã ngừng. Mở BlockIQ để kết nối lại.",android.widget.Toast.LENGTH_LONG).show();
                    stopSelf();
                }
            },ui);
            WindowManager windows=getSystemService(WindowManager.class);
            Point size=new Point();
            windows.getDefaultDisplay().getRealSize(size);
            int w=480,h=Math.round(w*(float)Math.max(size.x,size.y)/Math.min(size.x,size.y));
            worker=new HandlerThread("BlockIQ");
            worker.start();
            frames=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
            bg=new Handler(worker.getLooper());
            frames.setOnImageAvailableListener(source->{
                if(ended) return;
                // Drain the producer continuously so a long animation cannot fill the queue.
                Image next=source.acquireLatestImage();
                if(next==null) return;
                if(video!=null) try{video.frame(next);}catch(RuntimeException e){
                    android.util.Log.w("BlockIQ","Video frame",e);
                    finishVideo(false);
                }
                if(manual!=null){next.close();return;}
                if(latest!=null) latest.close();
                latest=next;
            },bg);
            display=projection.createVirtualDisplay("BlockIQ",w,h,getResources().getConfiguration().densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,frames.getSurface(),null,ui);
            if(display==null) throw new IllegalStateException();
            running=this;
            update(null,null);
            if(intent.getBooleanExtra("record",false)) record(true);
            bg.postDelayed(scan,SCAN_MS);
        }catch(RuntimeException e){
            android.widget.Toast.makeText(this,"Không mở được màn hình. Hãy cấp lại quyền.",android.widget.Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    private boolean read(){
        if(ended) return true;
        if(latest==null) return false;
        try(Image frame=latest){
            latest=null;
            idleTicks=0;
            int w=frame.getWidth(),h=frame.getHeight();
            Image.Plane plane=frame.getPlanes()[0];
            if(pixels==null || pixels.length!=w*h) pixels=new int[w*h];
            Vision.copyRgb(plane.getBuffer(),plane.getRowStride(),plane.getPixelStride(),w,h,pixels);
            Vision v=new Vision(pixels,w,h,stable.reference(previous));
            v.pixels=null;
            int delay=stable.observe(v);
            if(delay<0) return false;
            bg.removeCallbacks(confirm);
            if(delay==0) analyze(stable.commit());
            else bg.postDelayed(confirm,delay);
            return true;
        }catch(IllegalStateException e){if(!ended) stopSelf();return true;}
    }
    private void analyze(Vision v){
        if(!v.valid){
            ui.post(()->update(v,null));
            return;
        }
        if(previous==null || previous.board!=v.board || !Arrays.equals(previous.codes,v.codes)){
            if(plan!=null && plan.slot>=0 && plan.after==v.board && previous.board!=v.board){
                combo=plan.nextCombo;
                miss=plan.nextMiss;
            }else if(previous!=null && previous.board!=v.board){
                int cleared=Solver.observedClear(previous,v);
                if(cleared==1){combo++;miss=0;}
                else if(cleared==0){if(++miss>=3) combo=0;}
                else {combo=0;miss=0;}
            }
            plan=new Solver(v.board,v.codes,combo,miss);
        }
        previous=v;
        Solver current=plan;
        ui.post(()->update(v,current));
    }
    @Override public void onDestroy(){
        ended=true;
        if(running==this) running=null;
        if(bg!=null){
            bg.removeCallbacks(scan);
            bg.removeCallbacks(confirm);
            bg.post(()->finishVideo(true));
        }
        Main main=Main.owner.get();
        if(main!=null) main.finished();
        BoardWindow.closeWindow();
        if(display!=null) bg.post(display::release);
        if(projection!=null) projection.stop();
        if(frames!=null){
            frames.setOnImageAvailableListener(null,null);
            new Handler(worker.getLooper()).post(()->{
                if(latest!=null) latest.close();
                frames.close();
            });
        }
        if(worker!=null) worker.quitSafely();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
