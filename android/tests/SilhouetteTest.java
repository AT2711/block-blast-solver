package vn.blockiq.assist;

import java.util.Arrays;
import static vn.blockiq.assist.OpeningTest.*;

public class SilhouetteTest {
    private static void tile(int[] p,int x,int y,int side,int bg,int style){
        rect(p,x,y,side,0xed4517);
        int mid=side/2;
        for(int j=0;j<side;j++) for(int i=0;i<side;i++){
            boolean stripe=Math.abs(i-mid)<=side/18 || Math.abs(j-mid)<=side/18;
            boolean brick=j%(side/3)<side/12 || (i+(j/(side/3)%2)*mid/2)%mid<side/12;
            if(style==0 && stripe || style==1 && brick ||
               style==2 && (i-mid)*(i-mid)+(j-mid)*(j-mid)<side*side/17)
                p[(y+j)*W+x+i]=style==1?0xffc892:bg;
        }
    }
    public static void main(String[] args){
        long board=0x9812529390801a1eL;
        int count=0;
        for(int style=0;style<3;style++) for(String code:Solver.PIECES.keySet()){
            int[] p=new int[W*H];
            Arrays.fill(p,0x75bee9);
            rect(p,28,259,424,0x172e43);
            for(int i=0;i<64;i++){
                int x=28+53*(i%8),y=259+53*(i/8);
                if((board&(1L<<i))!=0) tile(p,x,y,51,0x234364,style);
                else rect(p,x,y,51,0x234364);
            }
            String[] rows=code.split("/");
            int slot=count++%3;
            for(int y=0;y<rows.length;y++) for(int x=0;x<rows[y].length();x++)
                if(rows[y].charAt(x)=='1') tile(p,100+140*slot+24*x-12*rows[y].length(),
                    808+24*y-12*rows.length,23,0x75bee9,style);
            Vision v=new Vision(p,W,H);
            String[] expected=new String[3];expected[slot]=code;
            assert v.valid && board==v.board && Arrays.equals(expected,v.codes):
                style+" "+code+" "+Long.toHexString(v.board)+" "+Arrays.toString(v.codes);
        }
        System.out.println("Patterned silhouettes OK: "+count);
    }
}
