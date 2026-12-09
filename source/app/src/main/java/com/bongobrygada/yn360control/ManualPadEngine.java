package com.bongobrygada.yn360control;

/** Finger-controlled output only. No microphone, timer-driven base colour or release tail. */
final class ManualPadEngine {
    private final int[] masks=new int[9];
    private final long[] starts=new long[9], order=new long[9];
    private long serial;
    void press(int pad,int mask,long now){
        if(pad<0||pad>=9||(mask&3)==0)return;
        masks[pad]=LivePadEngine.route(pad,mask);starts[pad]=now;order[pad]=++serial;
    }
    void release(int pad){if(pad>=0&&pad<9)masks[pad]=0;}
    void clear(){java.util.Arrays.fill(masks,0);}
    private static double wave(double x){return .5-.5*Math.cos(x*2*Math.PI);}
    int frame(int lamp,int brightness,int[] colors,long now){
        int winner=-1;long latest=-1;
        if((masks[LivePadEngine.BLACKOUT]&(1<<lamp))!=0)return 0;
        for(int p=0;p<8;p++)if((masks[p]&(1<<lamp))!=0&&order[p]>latest){latest=order[p];winner=p;}
        if(winner<0)return 0;
        double t=Math.max(0,now-starts[winner]),f;
        switch(winner){
            case LivePadEngine.KICK:f=1;break;
            case LivePadEngine.HAT:f=.82;break;
            case LivePadEngine.CLAP:f=1;break;
            case LivePadEngine.BASS:f=.72;break;
            case LivePadEngine.ROLL:f=.42+.58*wave(t/1000d);break;
            case LivePadEngine.SWAP:f=.22+.78*wave(t/1400d+(lamp==0?.5:0));break;
            case LivePadEngine.BUILD:f=.18+.82*Math.min(1,t/4000d);break;
            case LivePadEngine.DROP:f=.40+.60*wave(t/1100d+(lamp==0?.5:0));break;
            default:f=0;
        }
        return LivePadEngine.scale(colors[winner],f*Math.max(0,Math.min(166,brightness))/255d);
    }
}
