package vn.blockiq.assist;

import java.util.Arrays;

public class RouteTest {
    static void check(long board,int depth,String... hand){
        Vision start=new Vision(board,hand);
        Solver plan=new Solver(board,hand,4,1);
        assert plan.depth==depth;
        String[] remaining=hand.clone();
        for(int i=0;i<depth;i++){
            Vision current=plan.positionAt(start,i);
            assert current.board==board && Arrays.equals(current.codes,remaining);
            int slot=plan.slotAt(i);
            long target=plan.targetAt(i);
            assert remaining[slot]!=null && target!=0 && (target&board)==0;
            assert Solver.PIECES.get(remaining[slot])[plan.anchorAt(i)]==target;
            remaining[slot]=null;
            board|=target;
            board&=~Solver.clearMask(board);
            if(i==0) assert slot==plan.slot && target==plan.target && board==plan.after;
        }
        for(int i=depth-1;i>=0;i--){
            Vision current=plan.positionAt(start,i);
            assert current.codes[plan.slotAt(i)]!=null;
            assert (current.board&plan.targetAt(i))==0;
        }
        assert Arrays.equals(start.codes,hand);
    }
    public static void main(String[] args){
        check(0xf0,3,"1","1111","11");
        check(0x100007f7fL,2,"1/1","1",null);
        check(0,3,"1","1","1");
        check(0,1,null,null,"11/11");
        check(-1L,0,"1",null,null);
        System.out.println("Forward and backward replay OK");
    }
}
