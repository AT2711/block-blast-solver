package vn.blockiq.assist;

import java.util.*;
import static vn.blockiq.assist.OpeningTest.*;

// Seeded synthetic captures. No Android runtime, saved screens or third-party assets.
public class TrayTest {
    static final long BOARD=0x20e1c18081002440L;
    static int clip(int c){return Math.max(0,Math.min(255,c));}
    static int tint(int c,int d){
        return clip((c>>16)+d)<<16 | clip(((c>>8)&255)+d)<<8 | clip((c&255)+d);
    }
    static void draw(int[] p,String code,int cx,int cy,int unit,int color,int style,int shadow){
        String[] rows=code.split("/");
        int x0=cx-unit*rows[0].length()/2, y0=cy-unit*rows.length/2;
        for(int pass=1;pass>=0;pass--) for(int j=0;j<rows.length;j++)
            for(int i=0;i<rows[j].length();i++) if(rows[j].charAt(i)=='1'){
                int x=x0+i*unit,y=y0+j*unit;
                if(pass==1){
                    if(shadow>0) rect(p,x+shadow,y+shadow,unit-1,tint(p[y*W+x],-45));
                    continue;
                }
                for(int v=0;v<unit-1;v++) for(int u=0;u<unit-1;u++){
                    int edge=Math.min(Math.min(u,v),unit-2-Math.max(u,v));
                    int shade=0;
                    if(style==1) shade=edge<3?(u<3 || v<3?46:-36):0;
                    if(style==2) shade=((u/5+v/5)%2==0?24:-18);
                    if(style==3) shade=edge==0?-26:edge==1?24:0;
                    p[(y+v)*W+x+u]=tint(color,shade);
                }
            }
    }
    public static void main(String[] args){
        long seed=args.length>0?Long.parseLong(args[0]):1701;
        Random r=new Random(seed);
        List<String> shapes=new ArrayList<>(Solver.PIECES.keySet());
        int[] p=new int[W*H];
        int total=0,wrong=0,missed=0,phantoms=0;
        Map<String,Integer> errors=new HashMap<>();
        for(int round=0;round<24;round++){
            Collections.shuffle(shapes,r);
            for(int n=0;n<shapes.size();n++){
                int bg=(40+r.nextInt(176))<<16 | (40+r.nextInt(176))<<8 | (40+r.nextInt(176));
                Arrays.fill(p,bg);
                for(int i=0;i<64;i++)
                    rect(p,28+53*(i%8),259+53*(i/8),51,(BOARD&(1L<<i))==0?0x251d39:0x4582ee);
                int slope=r.nextInt(33)-16;
                for(int y=690;y<H;y++) for(int x=0;x<W;x++){
                    int noise=r.nextInt(5)-2;
                    p[y*W+x]=tint(bg,(y-807)*slope/200+noise+(x/55)%3);
                }
                int unit=21+r.nextInt(5),cy=792+r.nextInt(36);
                String[] hand=new String[3];
                for(int k=0;k<3;k++){
                    if(round%3==0 && k!=n%3) continue;
                    hand[k]=shapes.get((n+11*k)%shapes.size());
                    int style=round%4;
                    int delta=style==0?6+r.nextInt(30):r.nextInt(14);
                    int color=round>=20?r.nextInt(1<<24):tint(bg,r.nextBoolean()?delta:-delta);
                    draw(p,hand[k],100+140*k+r.nextInt(9)-4,cy,unit,color,style,r.nextInt(6));
                }
                Vision v=new Vision(p,W,H);
                total++;
                if(!v.valid || v.board!=BOARD){missed++;continue;}
                if(!Arrays.equals(v.codes,hand)){
                    wrong++;
                    for(int k=0;k<3;k++) if(!Objects.equals(v.codes[k],hand[k])){
                        if(hand[k]==null) phantoms++;
                        errors.merge(hand[k]+" -> "+v.codes[k],1,Integer::sum);
                    }
                }
            }
        }
        System.out.printf("seed=%d shapes=%d trays=%d correct=%d wrong=%d unreadable=%d phantomSlots=%d%n",
            seed,shapes.size(),total,total-wrong-missed,wrong,missed,phantoms);
        errors.entrySet().stream().sorted((a,b)->b.getValue()-a.getValue()).limit(8).forEach(System.out::println);
        if(wrong>0 || missed>0) throw new AssertionError("Tray mismatch");
    }
}
