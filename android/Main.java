package vn.blockiq.assist;

import android.app.*;
import android.content.*;
import android.webkit.*;
import org.json.*;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import java.lang.ref.WeakReference;
import android.view.*;
import android.widget.*;

public class Main extends Activity {
    static WeakReference<Main> owner=new WeakReference<>(null);
    private Hint live;
    private WebView page;
    private boolean sharing,openOnResume,manual,ready;
    private boolean requestVideo;
    void recording(boolean active){
        live.invalidate();
        js("videoState("+active+")");
    }
    private int revision;
    private Solver route;
    private Vision origin;
    private String pending;

    private void js(String script){
        if(ready && !isDestroyed()) page.evaluateJavascript(script,null);
    }
    private static String bits(long board){
        StringBuilder result=new StringBuilder(64);
        for(int i=0;i<64;i++) result.append((board>>>i)&1);
        return result.toString();
    }
    private void sendResult(String source,Vision v,Solver plan,String issue,int rev){
        if(source.equals("manual") && rev!=revision) return;
        if(source.equals("manual")){
            route=plan;
            origin=v;
        }
        if(!sharing && plan!=null && (source.equals("photo") || rev==revision)) live.show(v,plan);
        int slot=plan==null?-1:plan.slot;
        String text=plan==null?issue:slot<0?"Không có nước đi hợp lệ":
            "Khối "+"ABC".charAt(slot)+" · Đặt tại "+"ABCDEFGH".charAt(plan.anchor%8)+(plan.anchor/8+1);
        JSONArray codes=new JSONArray();
        if(v!=null) for(String code:v.codes) codes.put(code==null?"":code);
        String script="receive('"+source+"','"+(v==null?"":bits(v.board))+"',"+codes+",'"+
            (plan==null?"":bits(plan.target))+"',"+slot+","+JSONObject.quote(text)+","+rev+","+
            (plan==null?0:plan.depth)+")";
        if(!ready) pending=script;
        else js(script);
    }
    void update(Vision v,Solver plan,String issue){
        if(plan==null) live.message(issue);
        else live.show(v,plan);
        sendResult(manual?"manual":"auto",v,plan,issue,revision);
    }
    void finished(){
        sharing=manual=openOnResume=false;
        recording(false);
        js("session(false)");
        live.message("Đã dừng");
        if(isInPictureInPictureMode()) finish();
    }
    @Override public void onPictureInPictureModeChanged(boolean small,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(small,config);
        page.setVisibility(small?View.GONE:View.VISIBLE);
        live.setVisibility(small?View.VISIBLE:View.GONE);
        ((View)page.getParent()).requestApplyInsets();
    }
    @Override protected void onDestroy(){
        if(owner.get()==this){
            owner.clear();
            BoardWindow.closeWindow();
            if(sharing) stopService(new Intent(this,Reader.class));
        }
        ready=false;
        ((ViewGroup)page.getParent()).removeView(page);
        page.destroy();
        super.onDestroy();
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xfffaf9f3);
        page=new WebView(this);
        live=new Hint(this);
        root.addView(page,-1,-1);
        root.addView(live,-1,-1);
        live.setVisibility(View.GONE);
        setContentView(root);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            if(!isInPictureInPictureMode() && Build.VERSION.SDK_INT>=35){
                android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            }else view.setPadding(0,0,0,0);
            return insets;
        });
        WebSettings settings=page.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setJavaScriptEnabled(true);
        page.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                Uri url=request.getUrl();
                if(request.isForMainFrame() && "blockiq".equals(url.getScheme())) action(url);
                return true;
            }
            @Override public void onPageFinished(WebView view,String url){
                ready=true;
                js("shapes="+new JSONArray(Solver.PIECES.keySet()));
                if(sharing) js("session(true)");
                recording(Reader.isRecording());
                if(pending!=null){js(pending);pending=null;}
            }
        });
        page.loadUrl("file:///android_asset/home.html");
    }
    private void action(Uri uri){
        String cmd=uri.getHost();
        if("photo".equals(cmd)){
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE),3);
        }else if("preview".equals(cmd) && !sharing){
            if(!enterSmall()) js("say('Hãy bật chế độ hình trong hình cho BlockIQ.',true)");
        }else if("save".equals(cmd) && sharing){
            Reader.record(false);
        }else if("record".equals(cmd) && sharing){
            Reader.record(true);
        }else if("share".equals(cmd) || "record".equals(cmd)){
            if(sharing){openWindow();return;}
            requestVideo="record".equals(cmd);
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !asked){
                asked=true;
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2);
            }else capture();
        }else if("stop".equals(cmd)){
            stopService(new Intent(this,Reader.class));
        }else if("auto".equals(cmd) && sharing){
            manual=false;
            Reader.edit(null);
        }else if("step".equals(cmd) && route!=null){
            int i;
            try{
                if(Integer.parseInt(uri.getQueryParameter("rev"))!=revision) return;
                i=Integer.parseInt(uri.getQueryParameter("index"));
            }catch(NumberFormatException e){return;}
            if(i<0 || i>=route.depth) return;
            Vision position=route.positionAt(origin,i);
            live.show(position,route,i);
            if(sharing && manual) BoardWindow.render(position,route,null,i);
            js("showStep("+revision+","+i+",'"+bits(position.board)+"','"+bits(route.targetAt(i))+
                "',"+route.slotAt(i)+","+route.anchorAt(i)+","+new JSONArray(java.util.Arrays.asList(position.codes))+")");
        }else if("solve".equals(cmd)){
            String cells=uri.getQueryParameter("board"),codes=uri.getQueryParameter("hand");
            if(cells==null || !cells.matches("[01]{64}") || codes==null) return;
            String[] hand=codes.split(",",-1);
            if(hand.length!=3) return;
            long board=0;
            for(int i=0;i<64;i++) if(cells.charAt(i)=='1') board|=1L<<i;
            try{revision=Integer.parseInt(uri.getQueryParameter("rev"));}
            catch(NumberFormatException e){return;}
            Vision input=new Vision(board,hand);
            route=null;
            if(!input.valid){sendResult("manual",input,null,input.issue,revision);return;}
            if(sharing && Reader.edit(input)){manual=true;return;}
            int rev=revision;
            new Thread(()->{
                Solver plan=new Solver(input.board,input.codes,0,0);
                runOnUiThread(()->sendResult("manual",input,plan,null,rev));
            }).start();
        }
    }
    private boolean asked;
    private void capture() {
        if(Build.VERSION.SDK_INT>=33 && getPackageManager().hasSystemFeature("android.software.picture_in_picture")){
            try {
                PictureInPictureParams params=new PictureInPictureParams.Builder()
                    .setAspectRatio(new android.util.Rational(1,1)).build();
                startActivity(new Intent(this,BoardWindow.class),ActivityOptions.makeLaunchIntoPip(params).toBundle());
            }catch(IllegalStateException | SecurityException ignored){}
        }
        startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 1);
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] grants) {
        if (code == 2) capture();
    }
    @Override protected void onResume() {
        super.onResume();
        if(sharing && openOnResume){
            openOnResume=false;
            openWindow();
        }
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        if(code==3 && result==RESULT_OK && data!=null){
            js("say('Đang đọc ảnh…')");
            Uri uri=data.getData();
            new Thread(()->{
                try {
                    android.graphics.Bitmap bitmap=android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                            int width=info.getSize().getWidth(), height=info.getSize().getHeight();
                            if(height>4L*width || height<width) throw new IllegalArgumentException();
                            decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                            decoder.setTargetSize(480,Math.round(480f*height/width));
                        });
                    int h=bitmap.getHeight();
                    int[] pixels=new int[480*h];
                    bitmap.getPixels(pixels,0,480,0,0,480,h);
                    bitmap.recycle();
                    Vision v=new Vision(pixels,480,h);
                    v.pixels=null;
                    Solver plan=v.valid?new Solver(v.board,v.codes,0,0):null;
                    runOnUiThread(()->sendResult("photo",v,plan,v.issue,0));
                }catch(Exception e){
                    runOnUiThread(()->js("say('Không đọc được ảnh. Chọn ảnh dọc có đủ bàn và khay.',true)"));
                }
            }).start();
        }
        if(code==1 && (result!=RESULT_OK || data==null)) BoardWindow.closeWindow();
        if (code == 1 && result == RESULT_OK && data != null) {
            owner=new WeakReference<>(this);
            sharing=true;
            js("session(true)");
            openOnResume=!BoardWindow.active();
            startForegroundService(new Intent(this, Reader.class).putExtra("grant", data).putExtra("record",requestVideo));
        }
    }
    private boolean enterSmall(){
        try{
            return getPackageManager().hasSystemFeature("android.software.picture_in_picture") &&
                enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(new android.util.Rational(1,1)).build());
        }catch(IllegalStateException | SecurityException ignored){return false;}
    }
    private void openWindow(){
            if(!sharing || isInPictureInPictureMode()) return;
            if(BoardWindow.active()){
                moveTaskToBack(true);
                return;
            }
            if(enterSmall()) return;
            if(getSystemService(NotificationManager.class).areNotificationsEnabled()) moveTaskToBack(true);
            else {
                stopService(new Intent(this,Reader.class));
                Toast.makeText(this,"Hãy bật thông báo hoặc chế độ hình trong hình cho BlockIQ.",Toast.LENGTH_LONG).show();
            }
    }
}
