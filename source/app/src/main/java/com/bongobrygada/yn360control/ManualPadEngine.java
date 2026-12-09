package com.bongobrygada.yn360control;

/** Finger-controlled output only. No microphone, timer-driven base colour or release tail. */
final class ManualPadEngine {
    private final int[] masks=new int[9];
    private final long[] starts=new long[9], order=new long[9];
    private long serial;
    private int bpm=120;
    void setBpm(int value){bpm=Math.max(60,Math.min(120,value));}
    void press(int pad,int mask,long now){
        if(pad<0||pad>=9||(mask&3)==0)return;
        pressRouted(pad,LivePadEngine.route(pad,mask),now);
    }
    void pressRouted(int pad,int mask,long now){
        if(pad<0||pad>=9||(mask&3)==0)return;
        masks[pad]=mask&3;starts[pad]=now;order[pad]=++serial;
    }
    void release(int pad){if(pad>=0&&pad<9)masks[pad]=0;}
    void clear(){java.util.Arrays.fill(masks,0);}
    private static double wave(double x){return .5-.5*Math.cos(x*2*Math.PI);}
    long dropHeldMs(long now){return masks[LivePadEngine.DROP]==0?-1:Math.max(0,now-starts[LivePadEngine.DROP]);}
    /** Integrated tempo ramp: no phase jump when the build reaches its peak.
     * Dual mode crossfades at complementary phases; it never hard-flashes both lamps.
     * One lamp uses a rounded pulse, with a lower limit on pulse rate.
     */
    private double dropLevel(int lamp,long elapsed,boolean duo){
        double seconds=elapsed/1000d, build=Math.min(1,seconds/5d);
        double initial=.32, finalRate=duo?bpm/120d:bpm/80d;
        double phase=initial*seconds+(finalRate-initial)*(seconds<=5?seconds*seconds/10d:seconds-2.5);
        double crest=.5+.5*Math.cos(2*Math.PI*phase+(duo?lamp*Math.PI:0));
        double envelope=.30+.70*build;
        return envelope*(duo?.075+.925*crest:.09+.91*Math.pow(crest,1.5));
    }
    private static double beat(double x,double floor){return floor+(1-floor)*Math.pow(.5+.5*Math.cos(2*Math.PI*x),2);}
    int frame(int lamp,int brightness,int[] colors,long now){
        int winner=-1;long latest=-1;
        if((masks[LivePadEngine.BLACKOUT]&(1<<lamp))!=0)return 0;
        for(int p=0;p<8;p++)if((masks[p]&(1<<lamp))!=0&&order[p]>latest){latest=order[p];winner=p;}
        if(winner<0)return 0;
        double t=Math.max(0,now-starts[winner]),f;
        double phase=t*bpm/60000d;
        switch(winner){
            case LivePadEngine.KICK:f=beat(phase,.035);break;
            case LivePadEngine.HAT:f=.78*beat(phase,.02);break;
            case LivePadEngine.CLAP:f=beat(phase/2,.045);break;
            case LivePadEngine.BASS:f=.12+.88*wave(phase/2+.5);break;
            case LivePadEngine.ROLL:f=.08+.92*wave(phase/3+.5);break;
            case LivePadEngine.SWAP:f=.035+.965*wave(phase/2+(lamp==0?.5:0));break;
            case LivePadEngine.BUILD:f=(.18+.82*Math.min(1,t/4000d))*(.45+.55*beat(phase,0));break;
            case LivePadEngine.DROP:f=dropLevel(lamp,(long)t,masks[winner]==3);break;
            default:f=0;
        }
        return LivePadEngine.scale(colors[winner],f*Math.max(0,Math.min(166,brightness))/255d);
    }
}
