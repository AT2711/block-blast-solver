package vn.blockiq.assist;

import java.util.Arrays;
import static vn.blockiq.assist.OpeningTest.*;

public class ThemeTest {
    static Vision frame(Vision previous,long board,int bg,int empty,int tile,String[] hand){
        int[] p=new int[W*H];
        Arrays.fill(p,bg);
        rect(p,28,259,424,TrayTest.tint(empty,-18));
        for(int i=0;i<64;i++)
            rect(p,28+53*(i%8),259+53*(i/8),51,(board&(1L<<i))==0?empty:tile);
        for(int i=0;i<hand.length;i++) if(hand[i]!=null)
            TrayTest.draw(p,hand[i],100+140*i,808,24,tile,1,3);
        Vision v=new Vision(p,W,H,previous);
        v.pixels=null;
        return v;
    }
    public static void main(String[] args){
        String[] hand={"11/11","1111","010/111"};
        long board=TrayTest.BOARD;
        StableBoard filter=new StableBoard();
        Vision v=frame(null,board,0x503890,0x251d39,0x0099ff,hand);
        assert v.valid && v.board==board && filter.observe(v)==0;
        filter.commit();
        int[][] themes={{0xed96b3,0xe9cfde,0x683449},{0,0x383440,0x2288dd},
            {0x535087,0x393050,0x514868},{0xb87d48,0x593b21,0x42d3df}};
        for(int[] t:themes){
            Vision changed=frame(v,board,t[0],t[1],t[2],hand);
            assert changed.valid && changed.board==board && Arrays.equals(changed.codes,hand):
                changed.issue+" "+Long.toHexString(changed.board)+" "+Arrays.toString(changed.codes);
            assert filter.observe(changed)==-1 && filter.commit()==null;
            v=changed;
        }
        Vision fade=frame(v,0,0xedd2da,0xe9cfde,0x683449,hand);
        assert fade.valid && filter.observe(fade)==1000;
        assert filter.observe(v)==-1 && filter.commit()==null;
        Solver s=new Solver(board,hand,3,0);
        hand[s.slot]=null;
        Vision moved=frame(v,s.after,0xedd2da,0xe9cfde,0x683449,hand);
        assert moved.valid && moved.board==s.after && Arrays.equals(moved.codes,hand);
        assert filter.observe(moved)==200 && filter.commit()==moved;
        long crowded=~0x0102040810204080L;
        Vision dense=frame(null,crowded,0xb87d48,0x593b21,0x42d3df,hand);
        assert dense.valid && dense.board==crowded;
        Vision light=frame(dense,crowded,0xedd2da,0xe9cfde,0x683449,hand);
        assert light.valid && light.board==crowded;
        Vision clear=frame(light,0,0xb87d48,0x593b21,0x42d3df,hand);
        assert clear.valid && clear.board==0;
        System.out.println("Theme changes OK");
    }
}
