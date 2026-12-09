package com.bongobrygada.yn360control;

/** Momentary coloured overlays on the existing music renderer. No additional BLE writer. */
final class LivePadEngine {
    static final int KICK=0,HAT=1,CLAP=2,BASS=3,ROLL=4,SWAP=5,BUILD=6,DROP=7,BLACKOUT=8;
    static final String[] NAMES={"KICK","HI-HAT","CLAP","BASS","ROLL","SWAP","BUILD UP","DROP","BLACKOUT"};
    static final int[] DEFAULTS={0xff3030,0xffd020,0xff842a,0xa855f7,0x22d3ee,0x22c55e,0xec4899,0x367aff,0};
    private final int[] colors=DEFAULTS.clone(), masks=new int[9];
    private final long[] starts=new long[9], ends=new long[9], order=new long[9];
    private final double[] weights=new double[2];
    private final int[] overlays=new int[2];
    private final long[] lastFrame={-1,-1};
    private long serial,lastKick=-1,lastHat=-1;
    private double bass,mid,high,energy;
    static int route(int pad,int mask){
        mask&=3;
        return mask==3&&pad==KICK?1:mask==3&&pad==HAT?2:mask;
    }
    void press(int pad,int mask,long now){
        if(pad<0||pad>=9||mask==0)return;
        masks[pad]=route(pad,mask);starts[pad]=now;ends[pad]=Long.MAX_VALUE;order[pad]=++serial;
    }
    void release(int pad,long now){
        if(pad>=0&&pad<9&&masks[pad]!=0&&ends[pad]==Long.MAX_VALUE)
            ends[pad]=Math.max(now,starts[pad]+320);
    }
    void clear(int mask){
        for(int p=0;p<9;p++)masks[p]&=~mask;
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){weights[i]=0;overlays[i]=0;lastFrame[i]=-1;}
        if(mask==3){lastKick=lastHat=-1;bass=mid=high=energy=0;}
    }
    void setColor(int pad,int color){if(pad>=0&&pad<BLACKOUT)colors[pad]=color&0xffffff;}
    int color(int pad){return colors[pad];}
    void audio(AudioAnalyzer.Result a,long now){
        bass=a.bass;mid=a.mid;high=a.high;energy=a.energy;
        if(a.kick)lastKick=now;if(a.hat)lastHat=now;
    }
    private int selected(int lamp,long now){
        int winner=-1;long best=-1;
        for(int p=0;p<9;p++){
            if(now>=ends[p]){masks[p]=0;continue;}
            if((masks[p]&(1<<lamp))!=0&&(p==BLACKOUT||order[p]>best)){
                winner=p;best=order[p];if(p==BLACKOUT)break;
            }
        }
        return winner;
    }
    private static double unit(double x){return Math.max(0,Math.min(1,x));}
    private static double pulse(long now,long event){return event<0?0:unit(1-(now-event)/420d);}
    private static double wave(double x){return .5-.5*Math.cos(x*2*Math.PI);}
    static int scale(int c,double f){
        f=unit(f);return (int)Math.round(((c>>16)&255)*f)<<16|(int)Math.round(((c>>8)&255)*f)<<8|(int)Math.round((c&255)*f);
    }
    static int mix(int a,int b,double f){
        f=unit(f);int c=0;
        for(int shift=0;shift<=16;shift+=8)c|=(int)Math.round(((a>>shift)&255)*(1-f)+((b>>shift)&255)*f)<<shift;
        return c;
    }
    int render(int lamp,int base,int brightness,long now){
        int p=selected(lamp,now);
        double dt=lastFrame[lamp]<0?145:Math.max(0,Math.min(250,now-lastFrame[lamp]));
        lastFrame[lamp]=now;
        if(p>=0){
            double t=Math.max(0,now-starts[p]), k=pulse(now,lastKick),h=pulse(now,lastHat);
            double f;
            switch(p){
                case KICK:f=.40+.34*k+.16*bass;break;
                case HAT:f=.43+.28*h+.19*high;break;
                case CLAP:f=.72+.18*mid;break;
                case BASS:f=.38+.38*bass+.14*k;break;
                case ROLL:f=.43+.20*wave(t/1000d)+.23*energy;break;
                case SWAP:f=.40+.32*wave(t/1200d+lamp*.5)+.18*energy;break;
                case BUILD:f=.16+.55*unit(t/4000d)+.18*energy;break;
                case DROP:f=.46+.22*wave(t/1100d+lamp*.5)+.22*energy;break;
                default:f=0;
            }
            int target=scale(colors[p],f*Math.min(166,Math.max(0,brightness))/255d);
            overlays[lamp]=weights[lamp]==0?target:mix(overlays[lamp],target,unit(dt/220d));
            weights[lamp]=Math.min(1,weights[lamp]+dt/180d);
        }else weights[lamp]=Math.max(0,weights[lamp]-dt/420d);
        return mix(base,overlays[lamp],weights[lamp]);
    }
}
