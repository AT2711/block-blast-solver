package vn.blockiq.assist;

import java.util.Arrays;
import static vn.blockiq.assist.OpeningTest.*;

public class ClearTest {
    static Vision frame(long board,int seam,String... hand){
        int[] p=new int[W*H];
        Arrays.fill(p,0xb77b47);
        rect(p,28,259,424,TrayTest.tint(0x593b21,-seam));
        for(int i=0;i<64;i++)
            rect(p,28+53*(i%8),259+53*(i/8),51,(board&(1L<<i))==0?0x593b21:0x42d3df);
        for(int i=0;i<hand.length;i++)
            TrayTest.draw(p,hand[i],100+140*i,808,24,0x42d3df,1,4);
        return new Vision(p,W,H);
    }
    public static void main(String[] args){
        StableBoard filter=new StableBoard();
        Vision before=frame(0xf0,20,"1111");
        assert before.valid && before.board==0xf0 && filter.observe(before)==0;
        filter.commit();
        Solver clear=new Solver(before.board,before.codes,0,0);
        assert clear.target==15 && clear.after==0;
        Vision gap=frame(0,1);
        assert !gap.valid;
        filter.observe(gap);
        String[] hand={"1","1","1"};
        for(int seam:new int[]{1,0,2,3,20}){
            Vision empty=frame(0,seam,hand);
            assert empty.valid && empty.board==0 && Arrays.equals(empty.codes,hand):seam+" "+empty.issue;
            if(seam!=1) continue;
            assert filter.observe(empty)==200;
            assert filter.commit()==empty;
            Solver first=new Solver(0,empty.codes,clear.nextCombo,0);
            assert first.depth==3 && first.target!=0;
            Vision placed=frame(first.target,1,"1","1");
            assert placed.valid && placed.board==first.target;
            assert filter.observe(placed)==200 && filter.commit()==placed;
        }
        System.out.println("Clear and resume OK");
    }
}
