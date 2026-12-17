package vn.blockiq.assist;

import java.util.*;
import java.nio.*;

final class Vision {
    private static final Map<String,String[]> SHAPES=new LinkedHashMap<>();
    static {
        for(String code:Solver.PIECES.keySet()) SHAPES.put(code,code.split("/"));
    }
    int[] pixels;
    final int w,h;
    double pitch,top,left;
    long board;
    int emptyColor;
    final String[] codes=new String[3];
    boolean valid;
    String issue="Giữ màn hình dọc";
    static void copyRgb(ByteBuffer buf,int stride,int step,int w,int h,int[] out){
        if(step==4 && stride%4==0 && buf.remaining()>=(h-1)*stride+4*w){
            IntBuffer rgba=buf.order(ByteOrder.BIG_ENDIAN).asIntBuffer();
            if(stride==w*4) rgba.get(out,0,w*h);
            else for(int y=0;y<h;y++){
                rgba.position(y*(stride/4));
                rgba.get(out,y*w,w);
            }
            for(int i=0;i<w*h;i++) out[i]>>>=8;
            return;
        }
        for(int y=0;y<h;y++) for(int x=0;x<w;x++){
            int p=buf.position()+y*stride+x*step;
            out[y*w+x]=((buf.get(p)&255)<<16)|((buf.get(p+1)&255)<<8)|(buf.get(p+2)&255);
        }
    }
    Vision(long board,String[] hand){
        w=h=0;
        this.board=board;
        for(int i=0;i<3;i++) if(SHAPES.containsKey(hand[i])){
            codes[i]=hand[i];
            valid=true;
        }
        issue=valid?null:"Hãy chọn ít nhất một khối";
    }
    Vision(int[] pixels,int w,int h) {
        this(pixels,w,h,null);
    }
    Vision(int[] pixels,int w,int h,Vision previous) {
        this.pixels=pixels; this.w=w; this.h=h;
        if(w<240 || h<w || h>4*w) return;
        issue="Chưa thấy lưới 8 × 8";
        // Repeated borders on both axes locate a centred 8 by 8 grid.
        int[] rows=new int[h];
        for(int y=1;y<h;y++) for(int x=w/12;x<w-w/12;x+=3)
            rows[y]+=Math.min(65,diff(pixels[y*w+x],pixels[(y-1)*w+x]));
        double best=0;
        int[] peaks=new int[h];
        int radius=0;
        for(double p=w*.078;p<=w*.125;p+=.5) {
            int r=Math.max(2,(int)(p*.095));
            // Adjacent pitch candidates share the same peak window.
            if(r!=radius){
                radius=r;
                for(int y=r;y<h-r;y++){
                    int peak=0;
                    for(int k=-r;k<=r;k++) peak=Math.max(peak,rows[y+k]);
                    peaks[y]=peak;
                }
            }
            for(int y=(int)(h*.055);y+9.4*p<h;y+=2) {
                int score=0,hits=0;
                for(int i=0;i<=8;i++) {
                    int edge=peaks[(int)(y+i*p)];
                    int middle=rows[(int)(y+(i+.43)*p)];
                    if(edge>w*1.5) hits++;
                    else if(i-hits>=2) break;
                    // The outer borders span the board even on sparsely filled rows.
                    score+=(i==0 || i==8?2:1)*Math.min(edge,w*10)-Math.min(middle,w*6);
                }
                if(hits<7 || score<=best) continue;
                best=score; pitch=p; top=y;
            }
        }
        boolean outline=best<17*w;
        if(outline && !locateOutline(rows)) {
            boolean black=true;
            for(int i=0;i<pixels.length;i+=97) if(diff(0,pixels[i])>36){black=false;break;}
            if(black) issue="Ảnh chia sẻ bị đen";
            return;
        }
        left=(w-8*pitch)/2;
        int hits=0;
        for(int j=1;!outline && j<8;j++) {
            int bestEdge=0;
            for(int x=(int)(left+(j-.14)*pitch);x<=left+(j+.14)*pitch;x++){
                int edge=0;
                for(int y=(int)(top+.2*pitch);y<top+7.8*pitch;y+=3)
                    edge+=Math.min(65,diff(pixels[y*w+x],pixels[y*w+x-1]));
                bestEdge=Math.max(bestEdge,edge);
            }
            if(bestEdge>w) hits++;
        }
        if(!outline && hits<6 && !locateOutline(rows)) return;
        issue="Chưa rõ màu ô";
        int[] centers=new int[64];
        int[] samples=new int[36];
        int dark=0, low=Integer.MAX_VALUE;
        for(int i=0;i<64;i++){
            int x=(int)(left+(i%8+.5)*pitch), y=(int)(top+(i/8+.5)*pitch);
            int c=centers[i]=cellColor(x,y,samples);
            int brightness=diff(0,c)+Math.max(c&255,Math.max((c>>8)&255,(c>>16)&255));
            if(brightness<low) { low=brightness; dark=c; }
        }
        boolean tracked=previous!=null && previous.valid && previous.w==w && previous.h==h
            && Math.abs(previous.top-top)<pitch*.45 && Math.abs(previous.pitch-pitch)<pitch*.08;
        int reference=tracked?sampleEmpty(centers,previous):-1;
        if(reference<0 && diff(0,dark)>385) return;
        emptyColor=reference<0?dark:reference;
        int threshold=reference<0?94:55;
        for(int i=0;i<64;i++){
            int d=diff(emptyColor,centers[i]);
            if(d>threshold-20 && d<threshold) return;
            if(d>=threshold) board|=1L<<i;
        }
        // Opening layouts may contain a full line. Keep it occupied until
        // the first legal placement, then let the solver resolve all lines.
        if(board == -1L) return;
        issue="Chưa thấy khay khối";
        if(!readTray(false) && top>h*.28) readTray(true);
    }

    // Sample off the centre lines. The median rejects narrow seams, dots
    // and highlights without averaging the motif into the underlying colour.
    private int cellColor(int x,int y,int[] samples){
        int n=0;
        for(int j=-5;j<=5;j+=2) for(int i=-5;i<=5;i+=2){
            int row=y+(int)Math.round(j*pitch*.06);
            int c=pixels[row*w+x+(int)Math.round(i*pitch*.06)];
            samples[n++]=((brightness(c)/6)<<24)|(c&0xffffff);
        }
        Arrays.sort(samples);
        return samples[n/2]&0xffffff;
    }

    private boolean readTray(boolean glow){
        int count=0;
        for(int i=0;i<3;i++) {
            codes[i]=glow?glowPiece(i):piece(i);
            if("invalid".equals(codes[i])) {
                issue="Chưa rõ khối "+new String[]{"trái","giữa","phải"}[i];
                return false;
            }
            if(codes[i]!=null) count++;
        }
        valid=count>0;
        if(valid) issue=null;
        return valid;
    }

    // Sample the current colours at previously empty positions. A placement
    // can occupy some of them, so require a majority before changing polarity.
    private static int sampleEmpty(int[] centers,Vision previous){
        int total=64-Long.bitCount(previous.board);
        int votes=0,candidate=0;
        for(int i=0;i<64;i++) if((previous.board&(1L<<i))==0){
            if(votes==0) candidate=centers[i];
            votes+=diff(candidate,centers[i])<=24?1:-1;
        }
        int count=0,old=0,overlap=0;
        for(int i=0;i<64;i++){
            if(diff(previous.emptyColor,centers[i])<=24) old++;
            if(diff(candidate,centers[i])<=24){
                if((previous.board&(1L<<i))==0) count++;
                else overlap++;
            }
        }
        // On a crowded board a single piece can cover most remaining gaps.
        // Prefer the existing shade if only the newly covered cells disagree.
        if(total<=18 && old>0 && diff(candidate,previous.emptyColor)>24 &&
           (overlap>count || count<total)) return previous.emptyColor&0xffffff;
        if(count*2>total) return candidate&0xffffff;
        return old>0?previous.emptyColor&0xffffff:-1;
    }

    // After a full clear, downsampling can erase all seven internal seams.
    // Check the four sides of a centred square before reading the tray.
    private boolean locateOutline(int[] rows){
        int best=0;
        for(int y=h/8;y<h-w*.78;y++){
            if(rows[y]<w*4 || rows[y]<rows[y-1] || rows[y]<=rows[y+1]) continue;
            for(int end=y+(int)(w*.66);end<Math.min(h-w*.12,y+w);end++){
                int score=Math.min(rows[y],rows[end]);
                if(score<w*4 || score<=best || rows[end]<rows[end-1] || rows[end]<=rows[end+1]) continue;
                int side=end-y,x=(w-side)/2,cy=(y+end)/2;
                if(edge(x,cy,side/40,side/3,true)<.8 ||
                   edge(w-x,cy,side/40,side/3,true)<.8) continue;
                best=score;
                top=y;
                left=(w-side)/2.;
                pitch=side/8.;
            }
        }
        return best>0;
    }

    private static int average(int a,int b){
        return (a&b)+(((a^b)&0xfefefe)>>>1);
    }

    static int diff(int a,int b) {
        return Math.abs((a&255)-(b&255))+Math.abs(((a>>8)&255)-((b>>8)&255))+Math.abs(((a>>16)&255)-((b>>16)&255));
    }

    private String piece(int slot){
        int x0=(int)(left+8*pitch*slot/3), x1=(int)(left+8*pitch*(slot+1)/3);
        // Tall screens can have almost two cell heights of space below the board.
        boolean wideTray=top>h*.28;
        // In the lower-board layout the outer pieces sit nearer the screen
        // edges, and the row of bonus buttons begins just below the tray.
        double margin=wideTray?.50:.12;
        int innerLeft=x0,innerRight=x1;
        if(slot==0) x0=Math.max(0,(int)(left-margin*pitch));
        if(slot==2) x1=Math.min(w,(int)(left+(8+margin)*pitch));
        int y0=(int)(top+8.35*pitch), y1=Math.min(h,(int)(top+(wideTray?11.55:12.1)*pitch));
        if(y1-y0<pitch) return "invalid";
        // Single-app sharing may pad the capture with black columns.
        int line=(y0+3)*w;
        if(brightness(pixels[line+(x0+x1)/2])>=12){
            while(x0<x1 && brightness(pixels[line+x0])<12) x0++;
            while(x1>x0 && brightness(pixels[line+x1-1])<12) x1--;
        }
        if(x1-x0<pitch) return "invalid";
        String result=sampleSlot(x0,x1,y0,y1,slot==1?2:4);
        // A weak piece against a gradient may need a closer background sample.
        if("invalid".equals(result) && !wideTray && slot!=1){
            String retry=sampleSlot(innerLeft,innerRight,y0,y1,4);
            if(retry!=null) return retry;
        }
        return result;
    }

    private String sampleSlot(int x0,int x1,int y0,int y1,int samples){
        // Estimate each scanline separately so gradients don't become fake blocks.
        int[] bg=new int[h];
        int n=10*samples;
        for(int y=y0;y<y1;y++){
            int red=0,green=0,blue=0;
            for(int dy=-2;dy<=2;dy++) for(int i=0;i<2*samples;i++){
                int c=pixels[Math.min(y1-1,Math.max(y0,y+dy))*w+(i<samples?x0+i:x1-1-(i-samples))];
                red+=(c>>16)&255; green+=(c>>8)&255; blue+=c&255;
            }
            bg[y]=((red+n/2)/n<<16)|((green+n/2)/n<<8)|(blue+n/2)/n;
        }
        // Estimate small vertical colour bands from the top and bottom margins.
        int[] bias=new int[w];
        for(int x=x0;x<x1;x++){
            int sum=0;
            for(int i=0;i<16;i++){
                int row=i<8?y0+i:y1-1-(i-8);
                sum+=brightness(pixels[row*w+x])-brightness(bg[row]);
            }
            if(Math.abs(sum)<16*12) bias[x]=Math.round(sum/48f);
        }
        String shape=silhouette(x0,x1,y0,y1,bg,bias);
        if(shape!=null) return shape;
        String normal=match(x0,x1,y0,y1,bg,bias,false);
        if(normal!=null && !"invalid".equals(normal)) return normal;
        // Retry on patterned backgrounds and drop shadows.
        int vivid=0;
        for(int y=y0;y<y1;y++) for(int x=x0;x<x1;x++)
            if(diff(pixels[y*w+x],bg[y])>190) vivid++;
        if(vivid>pitch*pitch*.10){
            String result=match(x0,x1,y0,y1,bg,bias,true);
            if(result!=null && !"invalid".equals(result)) return result;
        }
        return normal;
    }

    // Count covered cells from the outer span, ignoring internal edges.
    // Defer to the original readers if scale or coverage is ambiguous.
    private String silhouette(int x0,int x1,int y0,int y1,int[] bg,int[] bias){
        int[] rows=new int[y1-y0],cols=new int[x1-x0];
        for(int y=y0;y<y1;y++) for(int x=x0;x<x1;x++){
            if(diff(pixels[y*w+x],adjust(bg[y],bias[x]))>150){
                rows[y-y0]++;
                cols[x-x0]++;
            }
        }
        double unit=pitch*(top>h*.28?.47:.45);
        int l=x1,r=x0,t=y1,b=y0;
        for(int i=0;i<cols.length;i++) if(cols[i]>unit*.4){
            l=Math.min(l,x0+i);r=x0+i+1;
        }
        for(int i=0;i<rows.length;i++) if(rows[i]>unit*.4){
            t=Math.min(t,y0+i);b=y0+i+1;
        }
        int nx=(int)Math.round((r-l)/unit),ny=(int)Math.round((b-t)/unit);
        if(nx<1 || ny<1 || nx>5 || ny>5 ||
           Math.abs((r-l)/unit-nx)>.32 || Math.abs((b-t)/unit-ny)>.32) return null;
        if(Math.abs((r-l)/(double)nx-(b-t)/(double)ny)>unit*.14) return null;
        // A highlight may cover only one end of a larger piece. Check for
        // additional foreground outside the outline, allowing a short shadow.
        int outside=0,pad=(int)Math.ceil(unit*.24);
        for(int y=y0;y<y1;y++) for(int x=x0;x<x1;x++){
            if(x>=l-pad && x<r+pad && y>=t-pad && y<b+pad) continue;
            if(diff(pixels[y*w+x],adjust(bg[y],bias[x]))>42 && ++outside>unit*unit*.25)
                return null;
        }
        StringBuilder code=new StringBuilder();
        for(int j=0;j<ny;j++){
            if(j>0) code.append('/');
            for(int i=0;i<nx;i++){
                int filled=0,blank=0;
                for(int v=1;v<=7;v++) for(int u=1;u<=7;u++){
                    int x=l+(8*i+u)*(r-l)/(8*nx),y=t+(8*j+v)*(b-t)/(8*ny);
                    int d=diff(pixels[y*w+x],adjust(bg[y],bias[x]));
                    if(d>115) filled++;
                    if(d<25) blank++;
                }
                if(filled>=28) code.append('1');
                else if(blank>=40) code.append('0');
                else return null;
            }
        }
        String result=code.toString();
        return SHAPES.containsKey(result)?result:null;
    }

    // Wide tray with glowing side borders. Compare each column with the
    // same column above and below the pieces, away from the booster buttons.
    private String glowPiece(int slot){
        int cx=(int)Math.round(w*.5+(slot-1)*3.07*pitch);
        int half=(int)(1.31*pitch);
        int x0=Math.max(0,cx-half),x1=Math.min(w,cx+half);
        int y0=(int)(top+8.45*pitch),y1=Math.min(h,(int)(top+11.53*pitch));
        if(y1-y0<pitch*2.6) return "invalid";
        int[] columns=new int[w];
        for(int x=x0;x<x1;x++){
            int a=y0*w+x,b=(y1-1)*w+x;
            columns[x]=average(average(pixels[a],pixels[a+2*w]),average(pixels[b],pixels[b-2*w]));
        }
        return match(x0,x1,y0,y1,null,columns,false);
    }

    private String match(int x0,int x1,int y0,int y1,int[] bg,int[] bias,boolean vivid){
        boolean glow=bg==null;
        int gap=Math.max(1,(int)Math.round(pitch*.11));
        int[] cols=new int[w],rows=new int[h];
        int strong=0;
        for(int y=y0;y<y1;y++){
            for(int x=x0;x<x1;x++){
                int at=y*w+x,c=pixels[at];
                int ref=glow?bias[x]:adjust(bg[y],bias[x]);
                int contrast=diff(c,ref);
                if(glow){
                    // A sparkle can recur in the same column, but lacks the
                    // continuous width and height of a tile.
                    if(contrast>68 &&
                       (x-gap>=x0 && diff(pixels[at-gap],bias[x-gap])>50 ||
                        x+gap<x1 && diff(pixels[at+gap],bias[x+gap])>50) &&
                       (y-gap>=y0 && diff(pixels[at-gap*w],ref)>50 ||
                        y+gap<y1 && diff(pixels[at+gap*w],ref)>50)){
                        strong++;cols[x]++;rows[y]++;
                    }
                    continue;
                }
                if(vivid){
                    if(contrast>145){strong++;cols[x]++;rows[y]++;}
                    continue;
                }
                if(contrast>16) strong++;
                if(contrast>16 || (contrast>9 && x>x0 && x+1<x1 && y>y0 && y+1<y1 &&
                        diff(pixels[at-1],ref)>9 && diff(pixels[at+1],ref)>9 &&
                        diff(pixels[at-w],ref)>9 && diff(pixels[at+w],ref)>9)
                        || (x>x0 && diff(c,pixels[at-1])>18)
                        || (y>y0 && diff(c,pixels[at-w])>18)){
                    cols[x]++; rows[y]++;
                }
            }
        }
        if(strong<(glow?pitch*pitch*.05:pitch*.5)) return null;
        int l=x1,r=x0,t=y1,b=y0;
        double support=pitch*(glow?.19:.08);
        // Ignore isolated horizontal decorations outside the main piece.
        for(int y=y0+1;y<y1-1;y++) if(rows[y]>support && rows[y]<(x1-x0)*.96
                && Math.max(rows[y-1],rows[y+1])>pitch*.06) {
            t=Math.min(t,y);b=y+1;
        }
        if(b-t<pitch*.16) return null;
        for(int x=x0+1;x<x1-1;x++) if(cols[x]>support && Math.max(cols[x-1],cols[x+1])>pitch*.06)
            {l=Math.min(l,x);r=x+1;}
        if(r-l<pitch*.16) return "invalid";
        int bar=barGrid(l,t,r,b);
        double best=.63;
        String code="invalid";
        candidates: for(Map.Entry<String,String[]> entry:SHAPES.entrySet()){
            String[] a=entry.getValue();
            int ny=a.length,nx=a[0].length();
            double dx=(r-l)/(double)nx,dy=(b-t)/(double)ny,unit=(dx+dy)/2;
            // Compare total spans, not just the inferred size of one cell.
            // Dividing a shadow-expanded square by more cells used to favour 3x3.
            double spanError=Math.abs(unit/pitch-.45)*Math.max(nx,ny);
            double cost=Math.abs(dx-dy)/unit+spanError*.65;
            if(bar!=0 && nx*ny==bar && (nx==1 || ny==1)) cost*=.22;
            if(unit<pitch*.31 || unit>pitch*.62 || cost>=best) continue;
            int cells=0;
            double evidence=0;
            for(int y=0;y<ny;y++) for(int x=0;x<nx;x++){
                int on=0,texture=0;
                for(int j=3;j<=7;j++) for(int k=3;k<=7;k++){
                    int row=(int)(t+(y+j*.1)*dy), at=row*w+(int)(l+(x+k*.1)*dx);
                    int c=pixels[at];
                    if(glow?diff(c,bias[at%w])>50:diff(c,adjust(bg[row],bias[at%w]))>(vivid?65:9)) on++;
                    if(diff(c,pixels[at-2])>24 || diff(c,pixels[at-2*w])>24) texture++;
                }
                int cx=(int)(l+(x+.5)*dx),cy=(int)(t+(y+.5)*dy);
                int ex=(int)Math.round(dx/2),ey=(int)Math.round(dy/2);
                int rx=(int)Math.ceil(dx*.24),ry=(int)Math.ceil(dy*.24);
                double edges=edge(cx-ex,cy,rx,ry,true)+edge(cx+ex,cy,rx,ry,true)
                        +edge(cx,cy-ey,ry,rx,false)+edge(cx,cy+ey,ry,rx,false);
                boolean filled=on>=17 || texture>=10 || edges>=3.5;
                if(filled!=(a[y].charAt(x)=='1')) continue candidates;
                if(filled){evidence+=edges;cells++;}
            }
            cost+=.14*(4-evidence/cells);
            if(cost<best){best=cost;code=entry.getKey();}
        }
        return code;
    }


    // Fit a regular pixel grid along the long axis. A shadow may extend past
    // the last cell, but it cannot supply the repeated internal separators.
    private int barGrid(int l,int t,int r,int b){
        boolean horizontal=r-l>b-t;
        int length=Math.max(r-l,b-t),width=Math.min(r-l,b-t);
        if(width>pitch*.65 || length<1.1*pitch || length<2.4*width) return 0;
        double best=.65;
        int count=0;
        for(int n=3;n<=5;n++){
            for(int trim=-1;trim<=pitch*.13;trim++){
                double step=(length-trim)/(double)n;
                if(step<pitch*.36 || step>pitch*.53 || step>width+1.5 || width-step>pitch*.16) continue;
                int half=(int)(width*.24);
                double score=0;
                for(int i=1;i<=n;i++){
                    int d=(int)Math.round(i*step);
                    score+=horizontal?edge(l+d,(t+b)/2,1,half,true)
                                     :edge((l+r)/2,t+d,1,half,false);
                }
                score=score/n-Math.abs(trim)/pitch*.45-Math.abs(step-width)/pitch*.5;
                if(step>width-trim+1.5) score-=.4;
                if(score>best){best=score;count=n;}
            }
        }
        return count;
    }

    private static int brightness(int c){return (c&255)+((c>>8)&255)+((c>>16)&255);}
    private static int clip(int c){return Math.max(0,Math.min(255,c));}
    private static int adjust(int c,int bias){
        if(bias==0) return c;
        return (clip((c>>16)+bias)<<16)|(clip(((c>>8)&255)+bias)<<8)|clip((c&255)+bias);
    }

    // Fraction of a candidate side supported by a continuous local colour edge.
    private double edge(int x,int y,int radius,int half,boolean vertical){
        int across=vertical?1:w,along=vertical?w:1;
        int best=0;
        for(int offset=-radius;offset<=radius;offset++){
            if(vertical ? x+offset<1 || x+offset>=w : x-half<0 || x+half>=w) continue;
            int start=y*w+x+offset*across-half*along;
            if(start<across || start+2*half*along>=pixels.length) continue;
            int hits=0;
            for(int i=start;i<=start+2*half*along;i+=along)
                if(diff(pixels[i],pixels[i-across])>13) hits++;
            best=Math.max(best,hits);
        }
        return best/(2.*half+1);
    }
}
