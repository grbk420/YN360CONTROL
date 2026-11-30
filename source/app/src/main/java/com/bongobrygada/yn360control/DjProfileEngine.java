package com.bongobrygada.yn360control;

/** Five deliberately different audio-reactive arrangements at the existing BLE frame cadence.
 * This engine consumes measured audio events; it is not a genre classifier or optical sync meter.
 */
final class DjProfileEngine {
    static final int MINIMAL=0,HARD=1,MELODIC=2,TRANCE=3,HOUSE=4;
    static final String[] NAMES={"High-Tech Minimal","Hard Techno","Melodic Techno","Trance","House"};
    static final String[] DESCRIPTIONS={
        "L1: krótki kick • L2: hi-hat i kontrapunkt. Oszczędne zmiany barw co frazę.",
        "Gęstsza podstawa i mocny kick na obu lampach, L2 z małym opóźnieniem.",
        "Płynne przejścia reagujące głównie na średnie tony; długie, spokojniejsze fale.",
        "Narastanie i opadanie po kilku uderzeniach; szerokie przejścia barw, więcej góry.",
        "L1: kick • L2: odpowiedź pomiędzy kickami; sprężysty groove."
    };
    private static final float[][] CLASSIC={
        {180,285,48,210},{355,268,22,330},{255,18,310,195},{180,290,215,320},{32,190,52,330}
    };
    static final class Output {
        final float hue,saturation;final double value;
        Output(double hue,double saturation,double value){
            this.hue=(float)((hue%360+360)%360);this.saturation=(float)unit(saturation);this.value=unit(value);
        }
    }
    private long start=-1,lastUpdate=-1,lastKick=-1,lastHat=-1;
    private double bass,mid,high,energy,period=480;
    private long kicks;
    private AudioAnalyzer.Phase phase=AudioAnalyzer.Phase.QUIET;
    void reset(){start=lastUpdate=lastKick=lastHat=-1;bass=mid=high=energy=0;period=480;kicks=0;phase=AudioAnalyzer.Phase.QUIET;}
    void update(AudioAnalyzer.Result a,long now){
        if(start<0)start=now;
        double dt=lastUpdate<0?64:Math.max(1,Math.min(500,now-lastUpdate));lastUpdate=now;
        bass=follow(bass,a.bass,dt,190);mid=follow(mid,a.mid,dt,850);high=follow(high,a.high,dt,240);energy=follow(energy,a.energy,dt,360);
        if(a.kick){
            if(lastKick>=0){long interval=now-lastKick;if(interval>=300&&interval<=1000)period=.7*period+.3*interval;}
            lastKick=now;kicks++;
        }
        if(a.hat)lastHat=now;
        if(a.bpm>=60&&a.bpm<=200&&a.confidence>=60)period=.8*period+.2*(60000d/a.bpm);
        phase=a.phase;
    }
    private static double unit(double x){return Math.max(0,Math.min(1,x));}
    private static double follow(double old,double target,double ms,double tau){return old+(unit(target)-old)*(1-Math.exp(-ms/tau));}
    private static double smooth(double x){x=unit(x);return x*x*(3-2*x);}
    private static double pulse(long now,long event,double delay,double hold,double end){
        if(event<0)return 0;
        double t=now-event-delay;
        if(t<0||t>=end)return 0;
        if(t<=hold)return 1;
        return 1-smooth((t-hold)/(end-hold));
    }
    private static double hueMix(double a,double b,double f){
        double delta=((b-a+540)%360)-180;return a+delta*unit(f);
    }
    private static double wave(double cycles){return .5-.5*Math.cos(cycles*2*Math.PI);}
    Output render(int profile,int lamp,boolean duet,int dynamics,float[] customPalette,long now){
        int p=Math.max(0,Math.min(HOUSE,profile)),i=lamp==1?1:0;
        float[] colors=customPalette!=null&&customPalette.length>=4?customPalette:CLASSIC[p];
        double d=unit(dynamics/100d),drive=.32+.68*d;
        double seconds=start<0?0:Math.max(0,now-start)/1000d;
        double kick=pulse(now,lastKick,0,140,Math.min(380,period*.88));
        double hat=pulse(now,lastHat,0,135,270);
        double off=pulse(now,lastKick,period*.5,105,Math.max(150,period*.48));
        double delayed=pulse(now,lastKick,75,140,Math.min(400,period*.86));
        double age=lastKick<0?Double.POSITIVE_INFINITY:now-lastKick;
        boolean beatRecent=age>=0&&age<period*1.65;
        double beatPos=Math.max(0,kicks-1)+(beatRecent?Math.min(1.0,age/period):1.0);
        double hue,sat=.96,value,dropBoost=0,breakScale=1;
        switch(p){
            case MINIMAL: {
                int phrase=(int)((kicks/8)%4);
                hue=colors[(phrase+i*2)%4];
                // Sparse kick / top-end counterpoint, no constant tempo oscillator.
                double accent=duet?(i==0?kick:hat*.9):Math.max(kick,hat*.55);
                double texture=duet?(i==0?bass:high):bass*.65+high*.35;
                value=.075+.18*texture+drive*.72*accent;
                if(i==1&&duet)hue=hueMix(hue,colors[(phrase+3)%4],hat*.35);
                dropBoost=.09*kick;breakScale=.64;break;
            }
            case HARD: {
                int phrase=(int)((kicks/4)%2)*2;
                hue=colors[(phrase+i)%4];
                double hit=duet&&i==1?Math.max(delayed,kick*.56):kick;
                value=.25+.29*energy+drive*.49*hit;
                hue=hueMix(hue,colors[(phrase+2+i)%4],hit*.28);
                dropBoost=.11;breakScale=.46;break;
            }
            case MELODIC: {
                double drift=wave(seconds/13+i*.5)*.8+mid*.2;
                hue=hueMix(colors[i],colors[2+i],drift);
                // Mid-band follower with long memory; kick accents deliberately small.
                value=.18+.49*mid+.17*energy+drive*.10*pulse(now,lastKick,0,145,650);
                sat=.80+.13*mid;dropBoost=.10*mid;breakScale=.81;break;
            }
            case TRANCE: {
                // Eight detected beats form a slow rise/release. If tempo is stale,
                // hold a slow music-energy-driven drift instead of inventing new hits.
                double rise=beatRecent?wave(beatPos/8+(duet?i*.25:0)):wave(seconds/9+(duet?i*.25:0));
                hue=hueMix(colors[i],colors[2+i],rise);
                value=.11+.24*high+drive*.57*rise*(.42+.58*energy)+.06*kick;
                sat=.88+.09*high;dropBoost=.10*rise;breakScale=.68;break;
            }
            default: {
                int phrase=(int)((kicks/4)%2)*2;
                double bounce=duet?(i==0?kick:off):Math.max(kick,off*.84);
                hue=hueMix(colors[(phrase+i)%4],colors[(phrase+2+i)%4],bounce*.42);
                value=.14+.25*mid+.08*energy+drive*.55*bounce;
                sat=.92;dropBoost=.08*bounce;breakScale=.62;break;
            }
        }
        if(phase==AudioAnalyzer.Phase.QUIET)value*=.16;
        else if(phase==AudioAnalyzer.Phase.BREAK)value*=breakScale;
        else if(phase==AudioAnalyzer.Phase.DROP)value+=dropBoost*drive;
        // No hard blackout/white flashes; the user brightness remains a ceiling.
        return new Output(hue,sat,Math.max(.008,Math.min(.94,value)));
    }
}
