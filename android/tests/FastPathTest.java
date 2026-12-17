package vn.blockiq.assist;

import java.nio.ByteBuffer;
import java.util.Random;

public class FastPathTest {
    public static void main(String[] args){
        Random random=new Random(18);
        for(int i=0;i<10000;i++){
            long b=random.nextLong() | random.nextLong();
            if(i==0) b=-1L;
            long expected=0;
            for(int j=0;j<8;j++){
                long row=255L<<(8*j),column=0x0101010101010101L<<j;
                if((b&row)==row) expected|=row;
                if((b&column)==column) expected|=column;
            }
            assert Solver.clearMask(b)==expected;
        }
        for(int step:new int[]{3,4,8}) for(int pad:new int[]{0,1,16}){
            int w=17,h=9,stride=w*step+pad;
            byte[] data=new byte[stride*h-pad];
            random.nextBytes(data);
            ByteBuffer buf=ByteBuffer.allocateDirect(data.length);
            buf.put(data).rewind();
            int[] out=new int[w*h];
            Vision.copyRgb(buf,stride,step,w,h,out);
            for(int i=0;i<out.length;i++){
                int p=i/w*stride+i%w*step;
                assert out[i]==((data[p]&255)<<16|(data[p+1]&255)<<8|(data[p+2]&255));
            }
        }
        System.out.println("Line masks and pixel strides OK");
    }
}
