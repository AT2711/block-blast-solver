package vn.blockiq.assist;

public class StableBoardTest {
    static Vision position(long board, String middle) {
        Vision v=new Vision(new int[0],0,0);
        v.valid=true;
        v.issue=null;
        v.board=board;
        v.codes[0]="11";
        v.codes[1]=middle;
        v.codes[2]="111";
        return v;
    }
    public static void main(String[] args) {
        StableBoard filter=new StableBoard();
        Vision initial=position(1,"1"), lifted=position(1,null), placed=position(3,null);
        Vision unreadable=new Vision(new int[0],0,0);
        assert filter.observe(initial)==0;
        assert filter.commit()==initial;
        assert filter.observe(lifted)==3000;
        assert filter.observe(initial)==-1;
        assert filter.commit()==null;
        assert filter.observe(placed)==200;
        assert filter.observe(lifted)==3000;
        assert filter.observe(initial)==-1;
        assert filter.commit()==null;
        assert filter.observe(unreadable)==3000;
        assert filter.observe(initial)==-1;
        assert filter.commit()==null;
        assert filter.observe(position(5,null))==200;
        assert filter.observe(placed)==200;
        assert filter.observe(position(3,null))==-1;
        assert filter.commit()==placed;
        assert filter.observe(unreadable)==3000;
        Vision other=new Vision(new int[0],0,0);
        other.issue="Khay";
        assert filter.observe(other)==-1;
        assert filter.observe(unreadable)==-1;
        assert filter.commit()==unreadable;
        assert filter.observe(placed)==0;
        assert filter.commit()==placed;
        assert filter.observe(initial)==200;
        assert filter.observe(unreadable)==3000;
        assert filter.observe(placed)==-1;
        assert filter.commit()==null;
        assert filter.observe(initial)==200;
        assert filter.commit()==initial;
        assert filter.observe(lifted)==3000;
        assert filter.observe(lifted)==-1;
        assert filter.commit()==lifted;
        filter.reset();
        assert filter.observe(lifted)==0;
        assert filter.commit()==lifted;
        System.out.println("Stable board tests OK");
    }
}
