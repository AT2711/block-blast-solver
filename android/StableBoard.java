package vn.blockiq.assist;

import java.util.Arrays;
import java.util.Objects;

// Used only by the live reader. Image data has already been discarded.
final class StableBoard {
    private Vision displayed, pending;

    Vision reference(Vision fallback){
        return displayed!=null && displayed.valid ? displayed : fallback;
    }

    private static boolean same(Vision a, Vision b) {
        if (a==null || a.valid!=b.valid) return false;
        return a.valid ? a.board==b.board && Arrays.equals(a.codes,b.codes)
                       : Objects.equals(a.issue,b.issue);
    }

    // -1 keeps the existing timer. A return to the displayed board cancels it.
    int observe(Vision next) {
        // Changing failure reasons must not restart the grace period indefinitely.
        if(!next.valid && displayed!=null && displayed.valid){
            if(pending!=null && !pending.valid) return -1;
            pending=next;
            return 3000;
        }
        if (displayed!=null && displayed.valid && next.valid && displayed.board==next.board) {
            // Lifting a piece removes it from the tray without placing it.
            int missing=0;
            for(int i=0;i<3;i++){
                if(next.codes[i]==null && displayed.codes[i]!=null) missing++;
                else if(!Objects.equals(next.codes[i],displayed.codes[i])) {missing=-1;break;}
            }
            if(missing==1){
                if(same(pending,next)) return -1;
                pending=next;
                return 3000;
            }
        }
        if (same(displayed,next)) {
            displayed=next;
            pending=null;
            return -1;
        }
        if (same(pending,next)) return -1;
        pending=next;
        // During a crossfade, tiles can disappear while the tray is unchanged.
        if(next.valid && displayed!=null && displayed.valid &&
           Arrays.equals(next.codes,displayed.codes) &&
           Vision.diff(next.emptyColor,displayed.emptyColor)>45) return 1000;
        if (next.valid) return displayed!=null && displayed.valid ? 200 : 0;
        return 800;
    }

    Vision commit() {
        if (pending!=null) displayed=pending;
        Vision result=pending;
        pending=null;
        return result;
    }

    void reset(){
        displayed=pending=null;
    }
}
