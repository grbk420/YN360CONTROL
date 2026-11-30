package com.bongobrygada.yn360control;

/** Empirical envelope from the two tested physical units, not an optical calibration. */
final class Yn360RgbProfile {
    private static final int[] LEVELS={16,32,64,128,192,255};
    // -1 is an unobserved sample, deliberately excluded from fitting.
    private static final int[][][] OBSERVED={
        {{51,55,63,80,97,113},{48,51,58,71,83,96},{46,49,56,70,-1,96}},
        {{48,52,60,77,94,110},{47,50,57,70,83,96},{47,50,57,71,84,97}}
    };
    private static final Fit[][] FITS=new Fit[2][3];
    private static final int TOLERANCE=2;
    static {
        for(int lamp=0;lamp<2;lamp++)for(int c=0;c<3;c++)FITS[lamp][c]=new Fit(OBSERVED[lamp][c]);
    }
    private static final class Fit {
        final double slope,intercept;
        Fit(int[] values){
            int n=0;double sumX=0,sumY=0,sumXX=0,sumXY=0;
            for(int i=0;i<LEVELS.length;i++)if(values[i]>=0){
                double x=LEVELS[i],y=values[i];
                n++;sumX+=x;sumY+=y;sumXX+=x*x;sumXY+=x*y;
            }
            slope=(n*sumXY-sumX*sumY)/(n*sumXX-sumX*sumX);
            intercept=(sumY-slope*sumX)/n;
        }
        int estimate(int level){return (int)Math.round(intercept+slope*level);}
    }
    static final class Band {
        final int min,max;
        Band(int min,int max){this.min=min;this.max=max;}
        boolean contains(int x){return x>=min&&x<=max;}
        String display(){return min==max?Integer.toString(min):min+"–"+max;}
    }
    static Band expected(int channel,int value){
        if(value==0)return new Band(0,0);
        if(value<16||value>255)return null; // No nonzero samples below 16.
        int a=FITS[0][channel].estimate(value),b=FITS[1][channel].estimate(value);
        return new Band(Math.max(0,Math.min(a,b)-TOLERANCE),Math.min(255,Math.max(a,b)+TOLERANCE));
    }
    enum Verdict { MATCH, DEVIATION, OUTSIDE_RANGE }
    static final class Comparison {
        final Verdict verdict;
        final Band r,g,b;
        Comparison(Verdict verdict,Band r,Band g,Band b){this.verdict=verdict;this.r=r;this.g=g;this.b=b;}
        String title(){
            if(verdict==Verdict.MATCH)return "ZGODNY z profilem";
            if(verdict==Verdict.DEVIATION)return "ODCHYLENIE od profilu";
            return "POZA ZAKRESEM profilu";
        }
        String range(Band band){return band==null?"niebadany":band.display();}
        String report(){return title()+" • oczekiwany RX: R="+range(r)+" G="+range(g)+" B="+range(b);}
    }
    static Comparison compare(Yn360RgbFeedback.Channels tx,Yn360RgbFeedback.Channels rx){
        Band r=expected(0,tx.r),g=expected(1,tx.g),b=expected(2,tx.b);
        if(r==null||g==null||b==null)return new Comparison(Verdict.OUTSIDE_RANGE,r,g,b);
        return new Comparison(r.contains(rx.r)&&g.contains(rx.g)&&b.contains(rx.b)?Verdict.MATCH:Verdict.DEVIATION,r,g,b);
    }

    /** Only the first plausible-time RX after an isolated write is compared; never a control loop. */
    static final class Monitor {
        private long previousControl=-1,txAt=-1,rxAt=-1;
        private Yn360RgbFeedback.Channels tx,rx;
        private boolean isolated;
        private Comparison comparison;
        void clear(){previousControl=txAt=rxAt=-1;tx=rx=null;isolated=false;comparison=null;}
        void controlWrite(Yn360RgbFeedback.Channels command,long now){
            isolated=previousControl<0||now-previousControl>=1000;
            previousControl=now;tx=command;txAt=now;rxAt=-1;rx=null;comparison=null;
        }
        void receive(Yn360RgbFeedback.Channels observed,long now){
            if(tx==null||!isolated||comparison!=null)return;
            long delta=now-txAt;
            if(delta<250||delta>1000)return;
            comparison=compare(tx,observed);rx=observed;rxAt=now;
        }
        String report(long now){
            if(tx==null)return "Porównanie: brak ostatniej komendy RGB";
            if(!isolated)return "Porównanie: pominięte — szybkie zmiany TX";
            if(comparison==null)return now-txAt<=1000?"Porównanie: oczekiwanie w oknie RX":
                "Porównanie: brak RX w oknie 250–1000 ms (nie błąd lampy)";
            return comparison.report()+"\nPorównany TX: "+tx.values()+" • RX: "+rx.values()+
                " • odstęp "+(rxAt-txAt)+" ms • "+Math.max(0,(now-rxAt)/1000)+" s temu";
        }
    }
}
