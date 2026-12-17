package vn.blockiq.assist;

public class ComboTest {
    public static void main(String[] args){
        // Only the four-cell bar can complete the row immediately.
        for(int i=0;i<3;i++){
            String[] hand={"1","11","1"};
            hand[i]="1111";
            Solver now=new Solver(0x10000f0L,hand,3,0);
            assert now.slot==i && now.target==15 && now.depth==3 && now.nextCombo==4;
        }
        long target=0;
        for(String[] hand:new String[][]{{"1","11","111"},{"11","111","1"},{"111","1","11"}}){
            Solver now=new Solver(0,hand,0,0);
            assert "111".equals(hand[now.slot]);
            if(target!=0) assert target==now.target;
            target=now.target;
        }
        // A vertical domino can score two lines at once. Separate clears
        // instead grow the chain twice, despite awarding fewer points.
        long board=0x100007f7fL;
        Solver plan=new Solver(board,new String[]{"1/1","1",null},4,2);
        assert plan.depth==2 && plan.continuity==1 && plan.endCombo==6;
        assert plan.nextCombo==5 && plan.nextMiss==0 && plan.endMiss==0;
        Vision before=ClearTest.frame(0x7f,20,"1","11");
        Vision placed=ClearTest.frame(0x17f,20,"11");
        placed.codes[1]="11"; placed.codes[0]=null;
        assert Solver.observedClear(before,placed)==0;
        Vision cleared=ClearTest.frame(0,20,"11");
        cleared.codes[1]="11"; cleared.codes[0]=null;
        assert Solver.observedClear(before,cleared)==1;
        assert Solver.observedClear(before,before)==-1;
        System.out.println("Combo priority OK");
    }
}
