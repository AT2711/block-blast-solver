package vn.blockiq.assist;

import java.util.Arrays;

// Standalone JVM test. The player's screenshot is not required or packaged.
public class OpeningTest {
    static final int W=480, H=1067;
    static void rect(int[] p,int x,int y,int size,int color) {
        for(int j=0;j<size;j++) Arrays.fill(p,(y+j)*W+x,(y+j)*W+x+size,color);
    }
    public static void main(String[] args) {
        int[] image=new int[W*H];
        if(!"Ảnh chia sẻ bị đen".equals(new Vision(image,W,H).issue)) throw new AssertionError();
        Arrays.fill(image,0x503890);
        long board=0xff1ff3bb5dbb8becL;
        for(int i=0;i<64;i++)
            rect(image,28+53*(i%8),259+53*(i/8),51,(board&(1L<<i))==0?0x251d39:0x0099ff);
        if(new Vision(image,W,H).valid) throw new AssertionError("Missing tray");
        // Dark centre dots must not become the reference for empty squares.
        int[] dotted=image.clone();
        long current=0x04040424e1250400L;
        for(int i=0;i<64;i++){
            int x=28+53*(i%8),y=259+53*(i/8);
            boolean full=(current&(1L<<i))!=0;
            rect(dotted,x,y,51,full?0x42d3df:0x593b21);
            if(full) rect(dotted,x+20,y+20,11,0x062932);
        }
        TrayTest.draw(dotted,"010/111",380,808,24,0x42d3df,1,4);
        Vision frame=new Vision(dotted,W,H);
        if(!frame.valid || frame.board!=current ||
           !Arrays.equals(frame.codes,new String[]{null,null,"010/111"})) throw new AssertionError("Dotted T");
        String[] hand={"10/11/10","111/001","111/100"};
        for(int k=0;k<3;k++){
            String[] rows=hand[k].split("/");
            for(int y=0;y<rows.length;y++) for(int x=0;x<rows[y].length();x++)
                if(rows[y].charAt(x)=='1')
                    rect(image,100+140*k+(2*x-rows[y].length())*12,808+(2*y-rows.length)*12,23,0x0099ff);
        }
        Vision v=new Vision(image,W,H);
        if(!v.valid || v.board!=board || !Arrays.equals(v.codes,hand)) throw new AssertionError(v.issue);
        Solver s=new Solver(v.board,v.codes,0,0);
        if(s.depth!=3 || s.slot!=1 || s.anchor!=12 || (s.target&board)!=0) throw new AssertionError("Expected middle E2");
        System.out.println("Opening test OK");
    }
}
