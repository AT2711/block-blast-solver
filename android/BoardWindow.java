package vn.blockiq.assist;

import android.app.Activity;
import android.os.Bundle;
import java.lang.ref.WeakReference;

// A separate PiP survives the system taking the selected game to the foreground.
public class BoardWindow extends Activity {
    private static WeakReference<BoardWindow> window=new WeakReference<>(null);
    private Hint grid;
    private static Vision last;
    private static Solver hint;
    private static int step;
    private static String warning;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        grid=new Hint(this);
        setContentView(grid);
        window=new WeakReference<>(this);
        if(hint!=null) grid.show(last,hint,step);
        else if(warning!=null) grid.message(warning);
    }
    static boolean active(){
        BoardWindow current=window.get();
        return current!=null && !current.isFinishing() && !current.isDestroyed() && current.isInPictureInPictureMode();
    }
    static void recording(boolean active){
        BoardWindow current=window.get();
        if(current!=null) current.grid.invalidate();
    }
    @Override public void onPictureInPictureModeChanged(boolean small,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(small,config);
        if(!small) finish();
    }
    @Override protected void onDestroy(){
        if(window.get()==this) window.clear();
        super.onDestroy();
    }
    static void render(Vision v,Solver plan,String issue){
        render(v,plan,issue,0);
    }
    static void render(Vision v,Solver plan,String issue,int index){
        step=index;
        last=v;
        hint=plan;
        warning=issue;
        BoardWindow current=window.get();
        if(current==null) return;
        if(plan==null) current.grid.message(issue);
        else current.grid.show(v,plan,step);
    }
    static void closeWindow(){
        last=null;
        hint=null;
        warning=null;
        BoardWindow current=window.get();
        window.clear();
        if(current!=null) current.finish();
    }
}
