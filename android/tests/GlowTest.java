package vn.blockiq.assist;

import java.util.Arrays;
import static vn.blockiq.assist.OpeningTest.*;

public class GlowTest {
    public static void main(String[] args){
        long board=0x6f601f0000000060L;
        int[] base=new int[W*H];
        for(int y=0;y<H;y++) for(int x=0;x<W;x++){
            int glow=Math.max(0,60-Math.min(x,W-1-x));
            base[y*W+x]=0xe4cafa-(glow<<16)-(glow<<8);
        }
        for(int i=0;i<64;i++)
            rect(base,28+53*(i%8),317+53*(i/8),51,(board&(1L<<i))==0?0x435394:0xff99cc);
        for(int x:new int[]{16,460}) for(int y=795;y<940;y+=43)
            rect(base,x,y,4,0xffffff);
        rect(base,30,963,60,0x2288ff);
        for(String[] hand:new String[][]{{"1/1/1/1",null,null},
            {null,"010/111","11/11"},{"11/11","1111","111"},{null,null,null}}){
            int[] p=base.clone();
            for(int i=0;i<3;i++) if(hand[i]!=null)
                TrayTest.draw(p,hand[i],76+164*i,848,25,0xda66ed,1,0);
            Vision v=new Vision(p,W,H);
            if(Arrays.equals(hand,new String[3])){assert !v.valid;continue;}
            for(int scan=0;scan<2;scan++){
                assert v.valid && v.board==board && Arrays.equals(v.codes,hand):Arrays.toString(v.codes);
                v=new Vision(p,W,H,v);
            }
        }
        System.out.println("Glow tray OK");
    }
}
