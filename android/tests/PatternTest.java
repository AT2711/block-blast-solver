package vn.blockiq.assist;

import java.util.Arrays;
import static vn.blockiq.assist.OpeningTest.*;

public class PatternTest {
    public static void main(String[] args) {
        int[] pixels=new int[W*H];
        Arrays.fill(pixels,0xfb8fb1);
        long board=0x803400b7550000e4L;
        for(int i=0;i<64;i++)
            rect(pixels,28+53*(i%8),259+53*(i/8),51,(board&(1L<<i))==0?0x602d39:0xff6688);
        if(new Vision(pixels,W,H).valid) throw new AssertionError("Empty pink tray");
        for(int y=0;y<72;y++) for(int x=0;x<72;x++) {
            if(x>=24 && y<48) continue;
            pixels[(773+y)*W+344+x]=((x/5+y/5)%2==0)?0xff72a0:0xffa7c6;
        }
        Vision v=new Vision(pixels,W,H);
        if(!v.valid || v.board!=board || !Arrays.equals(v.codes,new String[]{null,null,"100/100/111"}))
            throw new AssertionError(v.issue+" "+Arrays.toString(v.codes));
        Solver plan=new Solver(board,v.codes,0,0);
        if(plan.slot!=2 || plan.anchor!=27 || (plan.target&board)!=0) throw new AssertionError("Expected right D4");
        Arrays.fill(pixels,0x345298);
        board=0x80040014141410f6L;
        for(int i=0;i<64;i++)
            rect(pixels,28+53*(i%8),259+53*(i/8),51,(board&(1L<<i))==0?0x1c2445:0x2266ff);
        // Only the highlights stand out at the first threshold. The entire square
        // must still be recognized, including the four darker tiles.
        for(int y=0;y<72;y++) for(int x=0;x<72;x++) {
            boolean highlight=x/24==2 || y/24==2 || x%24<8;
            pixels[(773+y)*W+344+x]=highlight?0x65a0ff:0x3452e0;
        }
        v=new Vision(pixels,W,H);
        if(!v.valid || v.board!=board || !Arrays.equals(v.codes,new String[]{null,null,"111/111/111"}))
            throw new AssertionError(v.issue+" "+Arrays.toString(v.codes));
        plan=new Solver(board,v.codes,0,0);
        if(plan.anchor!=44 || Long.bitCount(plan.target)!=9 || (plan.target&board)!=0) throw new AssertionError("Expected square E6");

        // A shadow adds four pixels to a 48px square at the 480px capture width.
        Arrays.fill(pixels,0xfa92ad);
        board=0x20e1c18081002440L;
        for(int i=0;i<64;i++)
            rect(pixels,28+53*(i%8),259+53*(i/8),51,(board&(1L<<i))==0?0xa34860:0xf1ddff);
        String[] hand={"11/11","01/11/01","11/01/01"};
        for(int k=0;k<3;k++){
            String[] rows=hand[k].split("/");
            for(int pass=1;pass>=0;pass--)
                for(int y=0;y<rows.length;y++) for(int x=0;x<2;x++)
                    if(rows[y].charAt(x)=='1')
                        rect(pixels,76+140*k+24*x+4*pass,808+(2*y-rows.length)*12+4*pass,24,
                             pass==1?0xb85472:0xf1ddff);
        }
        v=new Vision(pixels,W,H);
        if(!v.valid || v.board!=board || !Arrays.equals(v.codes,hand))
            throw new AssertionError(v.issue+" "+Arrays.toString(v.codes));
        plan=new Solver(board,v.codes,0,0);
        if(plan.slot!=0 || plan.anchor!=0 || Long.bitCount(plan.target)!=4 || plan.depth!=3)
            throw new AssertionError("Expected 2x2 at A1");
        System.out.println("Patterned piece test OK");
    }
}
