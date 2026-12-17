package vn.blockiq.assist;

import java.util.*;

final class Solver {
    private static final long FIRST_COLUMN=0x0101010101010101L;
    static final Map<String,long[]> PIECES = new LinkedHashMap<>();
    static {
        for(String code : new String[]{"1","11","111","1111","11111","11/11","111/111","111/111/111",
                "10/11","10/10/11","01/01/11","100/100/111","111/010","011/110","110/011","10/01","100/010/001"}) {
            for(int r=0;r<4;r++){
                String[] a=code.split("/");
                int h=a.length,w=a[0].length();
                long mask=0;
                StringBuilder rotated=new StringBuilder();
                for(int x=0;x<w;x++){
                    if(x>0) rotated.append('/');
                    for(int y=h-1;y>=0;y--){
                        rotated.append(a[y].charAt(x));
                        if(a[y].charAt(x)=='1') mask |= 1L << (8*y+x);
                    }
                }
                long[] spots=new long[64];
                for(int y=0;y<=8-h;y++) for(int x=0;x<=8-w;x++) spots[8*y+x]=mask << (8*y+x);
                PIECES.put(code,spots);
                code=rotated.toString();
            }
        }
    }
    final long[][] hand=new long[3][];
    private final int[] sizes=new int[3];
    private final int[] path=new int[3],bestPath=new int[3];
    int slotAt(int step){return bestPath[step]/64;}
    int anchorAt(int step){return bestPath[step]%64;}
    long targetAt(int step){return hand[slotAt(step)][anchorAt(step)];}
    Vision positionAt(Vision start,int step){
        if(step==0) return start;
        long board=start.board;
        String[] remaining=start.codes.clone();
        for(int i=0;i<step;i++){
            board|=targetAt(i);
            board&=~clearMask(board);
            remaining[slotAt(i)]=null;
        }
        return new Vision(board,remaining);
    }
    int slot=-1, anchor, depth, gain, continuity, endCombo, endMiss, space=-1;
    long target, after;
    int nextCombo, nextMiss;
    final int initial;
    Solver(long board,String[] codes,int combo,int miss){
        initial=combo;
        for(int i=0;i<3;i++){
            hand[i]=PIECES.get(codes[i]);
            if(hand[i]!=null) sizes[i]=Long.bitCount(hand[i][0]);
        }
        search(board,0,combo,miss,0,false,0);
    }
    // Fold eight cells onto the first bit of each row or column.
    private static long fullRows(long b){
        b&=b>>>4;
        b&=b>>>2;
        return b&(b>>>1)&FIRST_COLUMN;
    }
    private static long fullColumns(long b){
        b&=b>>>32;
        b&=b>>>16;
        return b&(b>>>8)&255;
    }
    static long clearMask(long board){
        return fullRows(board)*255 | fullColumns(board)*FIRST_COLUMN;
    }
    // Recover the actual move when the player placed a different piece or
    // used a different anchor. A colour change alone is not a move.
    static int observedClear(Vision before,Vision now){
        if(before.board==now.board) return -1;
        boolean refill=now.codes[0]!=null && now.codes[1]!=null && now.codes[2]!=null;
        for(int i=0;i<3;i++){
            if(before.codes[i]==null || (!refill && now.codes[i]!=null)) continue;
            for(long mask:PIECES.get(before.codes[i])){
                if(mask==0 || (before.board&mask)!=0) continue;
                long placed=before.board|mask,clear=clearMask(placed);
                if((placed&~clear)==now.board) return clear==0?0:1;
            }
        }
        return -1;
    }
    int first, pos, firstCombo, firstMiss, firstPoints, nextPoints;
    long firstAfter;
    private void search(long board,int used,int combo,int miss,int score,boolean broken,int level){
        boolean moved=false;
        for(int i=0;i<3;i++) {
            long[] masks=hand[i];
            if(masks==null || (used & (1<<i))!=0) continue;
            // Equivalent pieces yield identical positions. Keep the first free slot.
            if(i>0 && masks==hand[0] && (used&1)==0 ||
               i==2 && masks==hand[1] && (used&2)==0) continue;
            for(int j=0;j<64;j++){
                long mask=masks[j];
                if(mask==0 || (mask&board)!=0) continue;
                moved=true;
                long b=board|mask;
                long rows=fullRows(b),cols=fullColumns(b);
                int lines=Long.bitCount(rows)+Long.bitCount(cols);
                b &= ~(rows*255 | cols*FIRST_COLUMN);
                int m=lines>0?0:miss+1, c=lines>0?combo+1:m>=3?0:combo;
                int points=score+sizes[i]+10*lines*lines*c+(b==0?100:0);
                path[level]=i*64+j;
                if(level==0){first=i;pos=j;firstAfter=b;firstCombo=c;firstMiss=m;firstPoints=points;}
                if(level==2) consider(b,c,m,points,broken||c==0,3);
                else search(b,used|(1<<i),c,m,points,broken||c==0,level+1);
            }
        }
        if(!moved && level>0 && level>=depth) consider(board,combo,miss,score,broken,level);
    }
    private void consider(long board,int combo,int miss,int score,boolean broken,int level){
        int keep=(initial>0?!broken:combo>0)?1:0;
        long empty=~board;
        int room=Long.bitCount(empty&(empty>>>8))+Long.bitCount(empty&(empty>>>1)&0x7f7f7f7f7f7f7f7fL);
        if(level==depth){
            // Protect the chain across the tray, then take a clear now
            // instead of delaying it just to finish with fewer misses.
            int rank=Integer.compare(keep,continuity);
            if(rank==0) rank=Integer.compare(combo,endCombo);
            if(rank==0) rank=Integer.compare(firstCombo,nextCombo);
            if(rank==0) rank=Integer.compare(score,gain);
            if(rank==0) rank=Integer.compare(firstPoints,nextPoints);
            if(rank==0 && combo>0) rank=Integer.compare(endMiss,miss);
            if(rank==0) rank=Integer.compare(room,space);
            if(rank==0) rank=Long.compareUnsigned(target,hand[first][pos]);
            if(rank<=0) return;
        }
        System.arraycopy(path,0,bestPath,0,level);
        slot=first; anchor=pos; target=hand[first][pos]; after=firstAfter;
        nextCombo=firstCombo; nextMiss=firstMiss; nextPoints=firstPoints;
        depth=level; gain=score; continuity=keep; endCombo=combo; endMiss=miss; space=room;
    }
}
