package com.bongobrygada.yn360control;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Adaptive three-band RMS, kick onset/tempo estimation and musical energy phases. */
final class AudioAnalyzer {
    enum Phase { QUIET, GROOVE, BREAK, DROP }
    static final class Result {
        final double bass,mid,high,energy; final boolean kick,hat; final int bpm,confidence; final Phase phase;
        Result(double b,double m,double h,double e,boolean k,boolean a,int bpm,int confidence,Phase p){
            bass=b;mid=m;high=h;energy=e;kick=k;hat=a;this.bpm=bpm;this.confidence=confidence;phase=p;
        }
    }
    private double lpLow,lpHigh,avgBass=.012,avgMid=.012,avgHigh=.008,avgEnergy=.015,slowEnergy=.015,previousBass;
    private final ArrayDeque<Long> intervals=new ArrayDeque<>();
    private long lastKick=-10000,lastHat=-10000,lowSince=-1,dropUntil=-1;
    private boolean wasBreak=false,heardMusic=false;
    Result process(short[] pcm,int size,long now,int sensitivity){
        int n=Math.min(size,pcm.length); if(n<=0)return new Result(0,0,0,0,false,false,0,0,Phase.QUIET);
        double b=0,m=0,h=0,e=0;
        for(int i=0;i<n;i++){
            double x=pcm[i]/32768d;
            lpLow+=.046*(x-lpLow); // ~120 Hz, 16 kHz sample rate
            lpHigh+=.60*(x-lpHigh); // ~2.3 kHz
            double mid=lpHigh-lpLow,high=x-lpHigh;
            b+=lpLow*lpLow;m+=mid*mid;h+=high*high;e+=x*x;
        }
        b=Math.sqrt(b/n);m=Math.sqrt(m/n);h=Math.sqrt(h/n);e=Math.sqrt(e/n);
        double threshold=1.80-.006*sensitivity;
        boolean kick=b>.006&&b>Math.max(.004,avgBass)*threshold&&b>previousBass*1.14&&now-lastKick>240;
        boolean hat=h>.0025&&h>Math.max(.002,avgHigh)*(threshold+.1)&&now-lastHat>150;
        if(kick){
            long interval=now-lastKick;
            if(interval>=280&&interval<=1500){if(interval>850)interval/=2;intervals.add(interval);while(intervals.size()>12)intervals.removeFirst();}
            else if(interval>2500)intervals.clear();
            lastKick=now;
        }
        if(hat)lastHat=now;
        previousBass=b;
        avgBass=.96*avgBass+.04*b;avgMid=.96*avgMid+.04*m;avgHigh=.96*avgHigh+.04*h;
        avgEnergy=.94*avgEnergy+.06*e;slowEnergy=.995*slowEnergy+.005*e;
        if(e>.012)heardMusic=true;
        boolean low=heardMusic&&avgEnergy<Math.max(.005,slowEnergy*.58);
        if(low){if(lowSince<0)lowSince=now;}else lowSince=-1;
        if(lowSince>=0&&now-lowSince>=1100)wasBreak=true;
        if(wasBreak&&kick&&b>avgBass*1.65&&e>slowEnergy*.92){dropUntil=now+1200;wasBreak=false;}
        Phase phase=now<dropUntil?Phase.DROP:wasBreak?Phase.BREAK:avgEnergy<.004?Phase.QUIET:Phase.GROOVE;
        int bpm=0,confidence=0;
        if(intervals.size()>=4&&now-lastKick<2200){
            long[] a=new long[intervals.size()];int j=0;for(long x:intervals)a[j++]=x;Arrays.sort(a);
            double median=a[a.length/2];int close=0;for(long x:a)if(Math.abs(x-median)<median*.18)close++;
            confidence=close*100/a.length;if(confidence>=60)bpm=(int)Math.round(60000/median);
        }
        double boost=1.3+sensitivity*.012;
        return new Result(norm(b,avgBass,boost),norm(m,avgMid,boost),norm(h,avgHigh,boost),norm(e,avgEnergy,boost),kick,hat,bpm,confidence,phase);
    }
    private static double norm(double x,double avg,double boost){return Math.max(0,Math.min(1,x/(Math.max(.006,avg)*2.8)*boost));}
}
