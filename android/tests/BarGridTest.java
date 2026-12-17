package vn.blockiq.assist;
import java.util.Arrays;
import static vn.blockiq.assist.OpeningTest.*;

public class BarGridTest {
    public static void main(String[] args){
        int[] p=new int[W*H];
        int total=0,errors=0;
        for(boolean wide:new boolean[]{false,true})
        for(int unit=21;unit<=(wide?26:25);unit++)
        for(int shadow=0;shadow<=(wide?0:5);shadow++)
        for(int style=0;style<4;style++)
        for(String bar:new String[]{"1111","11111","1/1/1/1","1/1/1/1/1"}){
            int bg=wide?0xe6c9fa:0x5679ba;
            Arrays.fill(p,bg);
            for(int i=0;i<64;i++)
                rect(p,28+53*(i%8),(wide?317:259)+53*(i/8),51,
                     (TrayTest.BOARD&(1L<<i))==0?0x251d39:0x4582ee);
            if(wide) rect(p,35,960,60,0xf54341);
            for(int i=0;i<3;i++)
                TrayTest.draw(p,bar,240+(i-1)*(wide?164:140),wide?848:808,unit,
                              wide?0x5588ee:TrayTest.tint(bg,style==0?16:4),style,shadow);
            Vision v=new Vision(p,W,H);
            total++;
            if(!v.valid || !Arrays.equals(v.codes,new String[]{bar,bar,bar})){
                if(errors++<10) System.out.println(wide+" "+unit+" "+shadow+" "+style+" "+bar+" "+Arrays.toString(v.codes));
            }
        }
        System.out.println("Bar trays: "+total+", errors: "+errors);
        if(errors!=0) throw new AssertionError();
    }
}
