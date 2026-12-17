package vn.blockiq.assist;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Hint extends LinearLayout {
    private final View grid;
    private final TextView warning;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private long board, target;
    private final String[][] tray=new String[3][];
    private final int[] colors={0xff497afa,0xff9751eb,0xff15a989};
    private int selected;
    int dp(int value){ return Math.round(value*getResources().getDisplayMetrics().density); }
    Hint(Context context){
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(4),dp(4),dp(4),dp(4));
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(0xfffaf9f3);
        shape.setCornerRadius(dp(16));
        setBackground(shape);
        setElevation(dp(5));
        grid=new View(context){
            @Override protected void onDraw(Canvas canvas){
                float side=getWidth(),size=side*.78f,p=size/8f;
                float offset=(side-size)/2;
                paint.setColor(0xffc5d2e6);
                canvas.drawRoundRect(offset,0,offset+size,size,p*.24f,p*.24f,paint);
                for(int i=0;i<64;i++){
                    long bit=1L<<i;
                    paint.setColor((target&bit)!=0?0xffffa31b:(board&bit)!=0?0xff496ee9:0xffdfe6f4);
                    float x=offset+p*(i%8),y=p*(i/8);
                    canvas.drawRoundRect(x+1,y+1,x+p-1,y+p-1,p*.2f,p*.2f,paint);
                }
                float width=side/3,top=side*.802f;
                for(int slot=0;slot<3;slot++){
                    float l=slot*width+2,r=(slot+1)*width-2;
                    paint.setColor(slot==selected?0xffe48b03:0xffced9ea);
                    canvas.drawRoundRect(l,top,r,side,side*.04f,side*.04f,paint);
                    float border=slot==selected?side*.012f:side*.005f;
                    paint.setColor(slot==selected?0xfffff1c6:0xfff2f5fb);
                    canvas.drawRoundRect(l+border,top+border,r-border,side-border,
                        side*.032f,side*.032f,paint);
                    String[] rows=tray[slot];
                    if(rows==null) continue;
                    int cols=rows[0].length();
                    float unit=Math.min(side*.054f,side*.16f/rows.length);
                    float x=(l+r-cols*unit)/2,y=(top+side-rows.length*unit)/2;
                    paint.setColor(slot==selected?0xffdb7600:colors[slot]);
                    for(int j=0;j<rows.length;j++) for(int k=0;k<cols;k++){
                        if(rows[j].charAt(k)!='1') continue;
                        float a=x+k*unit,b=y+j*unit,gap=unit*.04f;
                        canvas.drawRoundRect(a+gap,b+gap,a+unit-gap,b+unit-gap,unit*.15f,unit*.15f,paint);
                    }
                }
            }
        };
        int size=dp(232);
        addView(grid,size,size);
        warning=new TextView(context);
        warning.setGravity(Gravity.CENTER);
        warning.setTextColor(0xff963b0e);
        warning.setTextSize(15);
        warning.setAutoSizeTextTypeUniformWithConfiguration(10,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        addView(warning,-1,dp(86));
        message("Đang đọc…");
    }
    @Override protected void onMeasure(int width,int height){
        if(getLayoutParams()!=null && getLayoutParams().height==LayoutParams.MATCH_PARENT){
            int side=Math.min(MeasureSpec.getSize(width),MeasureSpec.getSize(height));
            int gridSide=side-2*dp(4);
            grid.getLayoutParams().width=grid.getLayoutParams().height=Math.max(1,gridSide);
        }
        super.onMeasure(width,height);
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(Reader.isRecording()){
            paint.setColor(0xffd12136);
            canvas.drawCircle(getWidth()*.073f,getHeight()*.09f,getWidth()*.029f,paint);
        }
    }
    void message(String text){
        board=target=0;
        grid.setVisibility(GONE);
        warning.setText(text);
        warning.setVisibility(VISIBLE);
        setContentDescription(text);
        grid.invalidate();
    }
    void show(Vision v,Solver s){
        show(v,s,0);
    }
    void show(Vision v,Solver s,int step){
        if(s.slot<0){message("Không có nước đi hợp lệ");return;}
        warning.setVisibility(GONE);
        grid.setVisibility(VISIBLE);
        board=v.board;
        target=s.targetAt(step);
        selected=s.slotAt(step);
        for(int i=0;i<3;i++) tray[i]=v.codes[i]==null?null:v.codes[i].split("/");
        int anchor=s.anchorAt(step);
        setContentDescription(new String[]{"Trái","Giữa","Phải"}[selected]+"  ·  "+"ABCDEFGH".charAt(anchor%8)+(anchor/8+1));
        grid.invalidate();
    }
}
