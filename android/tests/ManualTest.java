package vn.blockiq.assist;

public class ManualTest {
    public static void main(String[] args){
        String[] hand={null,null,null};
        assert !new Vision(0,hand).valid;
        hand[1]="invalid";
        assert !new Vision(0,hand).valid;
        for(String shape:Solver.PIECES.keySet()){
            hand[1]=shape;
            Vision v=new Vision(0,hand);
            hand[1]=null;
            assert v.valid && v.issue==null;
            Solver s=new Solver(v.board,v.codes,0,0);
            assert s.slot==1 && s.target!=0;
        }
        Vision blocked=new Vision(-1L,new String[]{"1",null,null});
        assert new Solver(blocked.board,blocked.codes,0,0).slot==-1;
        System.out.println("Manual validation and 41 shapes OK");
    }
}
