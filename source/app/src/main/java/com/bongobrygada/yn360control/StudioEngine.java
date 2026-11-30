package com.bongobrygada.yn360control;

import java.util.Calendar;
import java.util.List;
import java.util.ArrayList;

/** Software timeline. All outputs are ordinary whole-lamp RGB or CCT frames. */
final class StudioEngine {
    enum Mode { DUO, TIMELINE, ADAPTIVE, BENCHMARK, RGB_PROBE, RGB_PROFILE, FLASH, SHOW }
    private static final int[] PROFILE_LEVELS={16,32,64,128,192,255};
    private static final int[][] PROFILE_MIX={{64,128,32},{32,64,128},{128,32,64},{64,64,64}};
    static final int PROFILE_STEPS=1+3*PROFILE_LEVELS.length+PROFILE_MIX.length;
    static final int PROFILE_STEP_MS=2000;
    static final class Frame {
        final int r,g,b; final boolean white;
        Frame(int r,int g,int b,boolean white){this.r=r;this.g=g;this.b=b;this.white=white;}
        static Frame rgb(int rgb,int level){return new Frame(channel(rgb,16)*level/100,channel(rgb,8)*level/100,channel(rgb,0)*level/100,false);}
        static Frame cct(int cool,int warm){return new Frame(cool,warm,0,true);}
        private static int channel(int v,int shift){return (v>>shift)&255;}
    }
    static final class Step {
        final int left,right,levelLeft,levelRight,durationMs,fadeMs;
        Step(int a,int b,int la,int lb,int duration,int fade){
            left=a&0xffffff;right=b&0xffffff;levelLeft=clamp(la,0,100);levelRight=clamp(lb,0,100);
            durationMs=clamp(duration,500,60000);fadeMs=clamp(fade,0,durationMs);
        }
        Frame frame(int i){return Frame.rgb(i==0?left:right,i==0?levelLeft:levelRight);}
    }
    static final class Program {
        final Mode mode; final List<Step> steps; final boolean loop;
        final int periodMs,offsetMs,left,right,level,style;
        final long durationMs;
        final DarkLabEngine.Flash flash;
        final ShowEngine.Config show;
        Program(Mode mode,List<Step> steps,boolean loop,int period,int offset,int left,int right,int level,int style){
            this(mode,steps,loop,period,offset,left,right,level,style,null,null);
        }
        private Program(Mode mode,List<Step> steps,boolean loop,int period,int offset,int left,int right,int level,int style,DarkLabEngine.Flash flash,ShowEngine.Config show){
            this.flash=flash;this.show=show;
            this.mode=mode;this.steps=steps==null?new ArrayList<>():new ArrayList<>(steps);
            this.loop=loop;this.periodMs=clamp(period,1000,30000);this.offsetMs=clamp(offset,0,30000);
            this.left=left;this.right=right;this.level=clamp(level,0,100);this.style=style;
            long total=0;for(Step s:this.steps)total+=s.durationMs;
            durationMs=mode==Mode.SHOW?show.durationMs:mode==Mode.BENCHMARK?12000:mode==Mode.RGB_PROBE?21000:mode==Mode.RGB_PROFILE?PROFILE_STEPS*PROFILE_STEP_MS:mode==Mode.TIMELINE?total:Long.MAX_VALUE;
        }
        static Program flash(DarkLabEngine.Flash config){return new Program(Mode.FLASH,null,true,1000,0,0,0,100,0,config,null);}
        static Program show(ShowEngine.Config config){return new Program(Mode.SHOW,null,config.loop,1000,0,0,0,100,0,null,config);}
        boolean isRgbProbe(){return mode==Mode.RGB_PROBE||mode==Mode.RGB_PROFILE;}
        int probeSteps(){return mode==Mode.RGB_PROFILE?PROFILE_STEPS:7;}
        String probeName(){return mode==Mode.RGB_PROFILE?"Pełny profil 46 s":"Szybki test 21 s";}
        boolean finished(long elapsed){return !loop&&elapsed>=durationMs;}
        Frame frame(int lamp,long elapsed,int minute){
            elapsed=Math.max(0,elapsed);
            if(mode==Mode.SHOW)return show.frame(lamp,elapsed);
            if(mode==Mode.FLASH)return flash.frame(lamp,elapsed);
            if(mode==Mode.ADAPTIVE)return adaptive(minute,level,style,lamp);
            if(mode==Mode.RGB_PROFILE){
                int step=(int)Math.min(PROFILE_STEPS-1,elapsed/PROFILE_STEP_MS);
                if(step==0)return new Frame(0,0,0,false);
                int pure=step-1,count=PROFILE_LEVELS.length;
                if(pure<3*count){
                    int value=PROFILE_LEVELS[pure%count],channel=pure/count;
                    return new Frame(channel==0?value:0,channel==1?value:0,channel==2?value:0,false);
                }
                int[] mix=PROFILE_MIX[pure-3*count];
                return new Frame(mix[0],mix[1],mix[2],false);
            }
            if(mode==Mode.RGB_PROBE){
                int step=(int)Math.min(6,elapsed/3000);
                if(step==0)return new Frame(0,0,0,false);
                int value=step%2==1?64:128;
                return new Frame(step<=2?value:0,step>=3&&step<=4?value:0,step>=5?value:0,false);
            }
            if(mode==Mode.BENCHMARK){
                // Low brightness, smooth color change; never a strobe or unknown opcode.
                double f=(1-Math.cos(elapsed*2*Math.PI/4000))/2;
                return mix(Frame.rgb(0x102060,35),Frame.rgb(0x703010,35),f);
            }
            if(mode==Mode.DUO){
                long local=Math.max(0,elapsed-(lamp==1?offsetMs:0));
                double phase=(local%periodMs)/(double)periodMs;
                if(style==1){ // complementary color crossfade
                    return mix(Frame.rgb(lamp==0?left:right,level),Frame.rgb(lamp==0?right:left,level),(1-Math.cos(phase*2*Math.PI))/2);
                }
                double intensity=(1-Math.cos(phase*2*Math.PI))/2;
                if(style==2)intensity=0.25+0.75*intensity*intensity;
                return Frame.rgb(lamp==0?left:right,(int)Math.round(level*(.12+.88*intensity)));
            }
            if(steps.isEmpty())return Frame.rgb(0,0);
            long cursor=loop?elapsed%durationMs:Math.min(elapsed,durationMs-1);
            for(int j=0;j<steps.size();j++){
                Step step=steps.get(j);
                if(cursor<step.durationMs){
                    if(step.fadeMs==0||cursor>=step.fadeMs||j==0&&!loop)return step.frame(lamp);
                    Step prev=steps.get((j+steps.size()-1)%steps.size());
                    double f=cursor/(double)step.fadeMs;
                    return mix(prev.frame(lamp),step.frame(lamp),f*f*(3-2*f));
                }
                cursor-=step.durationMs;
            }
            return steps.get(steps.size()-1).frame(lamp);
        }
    }
    static Frame mix(Frame a,Frame b,double f){return new Frame(lerp(a.r,b.r,f),lerp(a.g,b.g,f),lerp(a.b,b.b,f),a.white&&b.white);}
    private static int lerp(int a,int b,double f){return (int)Math.round(a+(b-a)*Math.max(0,Math.min(1,f)));}
    static int minuteNow(){Calendar c=Calendar.getInstance();return c.get(Calendar.HOUR_OF_DAY)*60+c.get(Calendar.MINUTE);}
    static Frame adaptive(int minute,int level,int style,int lamp){
        if(style==1)return Frame.rgb(lamp==0?0xc64c10:0x5e258a,level*45/100);
        if(style==2)return Frame.rgb(lamp==0?0x2d98c2:0x5f389f,level*65/100);
        // Daily warm dawn, neutral daylight, warm evening, dim night. Smooth across keypoints.
        int[] at={0,360,540,720,1020,1200,1440};
        int[] c={0,0,38,64,32,1,0},w={8,12,30,22,44,32,8};
        minute=Math.floorMod(minute,1440);
        for(int j=1;j<at.length;j++)if(minute<at[j]){
            double f=(minute-at[j-1])/(double)(at[j]-at[j-1]);
            return Frame.cct(lerp(c[j-1],c[j],f)*level/100,lerp(w[j-1],w[j],f)*level/100);
        }
        return Frame.cct(0,8*level/100);
    }
    static int clamp(int x,int a,int b){return Math.max(a,Math.min(b,x));}
}
