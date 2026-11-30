package com.bongobrygada.yn360control;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Musical timeline driven by a user-selected software tempo; no claim of audio phase lock. */
final class ShowEngine {
    enum Stage { INTRO,GROOVE,BUILD,DROP,BREAK,OUTRO }
    enum Action { PREVIOUS,NEXT,RESTART,HOLD }
    static final class Section {
        final Stage stage; final int bars;
        Section(Stage stage,int bars){this.stage=stage==null?Stage.INTRO:stage;this.bars=StudioEngine.clamp(bars,1,32);}
    }
    static final String[] PRESETS={"High-Tech • Neon","Hard Groove","Melodic Journey","Trance • Rise","House • Sunset"};
    static final String[] PALETTES={"Cyber • cyjan / róż","Ultraviolet • fiolet / błękit","Fire • bursztyn / czerwień","Ocean • błękit / turkus","Toxic • zieleń / żółty","White ice • błękit / biel"};
    static final int[][] COLORS={{0x24CFFF,0xF040AD},{0x9649FA,0x3569FF},{0xFF9A2C,0xDF2639},{0x127BFF,0x1CDAB1},{0x61E83C,0xEEDB26},{0x7BCBFF,0xCFE6FF}};
    static List<Section> template(int preset){
        int[][] bars={{4,8,4,8,4,4,8,4},{2,4,4,8,2,4,8,2},{8,8,8,8,8,4,8,8},{4,8,8,8,4,8,8,4},{4,8,4,8,4,4,8,4}};
        int p=StudioEngine.clamp(preset,0,bars.length-1);
        Stage[] stages={Stage.INTRO,Stage.GROOVE,Stage.BUILD,Stage.DROP,Stage.BREAK,Stage.BUILD,Stage.DROP,Stage.OUTRO};
        List<Section> list=new ArrayList<>();for(int i=0;i<stages.length;i++)list.add(new Section(stages[i],bars[p][i]));return list;
    }
    static final class Config {
        final String name;
        final List<Section> sections;final int bpm,level,palette;
        final boolean loop;final long durationMs;
        private final long[] boundaries;
        Config(String name,List<Section> sections,int bpm,int level,int palette,boolean loop){
            this.name=name;this.bpm=StudioEngine.clamp(bpm,60,160);this.level=StudioEngine.clamp(level,1,65);
            this.palette=StudioEngine.clamp(palette,0,COLORS.length-1);this.loop=loop;
            List<Section> copy=new ArrayList<>();
            for(Section s:sections){if(s!=null&&copy.size()<16)copy.add(s);}
            if(copy.isEmpty())copy.add(new Section(Stage.INTRO,4));
            this.sections=Collections.unmodifiableList(copy);boundaries=new long[copy.size()+1];
            int beats=0;for(int i=0;i<copy.size();i++){beats+=copy.get(i).bars*4;boundaries[i+1]=Math.round(beats*60000d/this.bpm);}
            durationMs=boundaries[copy.size()];
        }
        Position position(long elapsed){
            long safe=Math.max(0,elapsed),cycle=loop?safe/durationMs:0;
            long local=loop?safe%durationMs:Math.min(safe,durationMs-1);
            int i=0;while(i+1<sections.size()&&local>=boundaries[i+1])i++;
            long inside=local-boundaries[i],length=boundaries[i+1]-boundaries[i];
            int beat=Math.min(sections.get(i).bars*4-1,(int)Math.floor(inside*bpm/60000d+0.001));
            return new Position(i,inside,length,local,cycle,beat);
        }
        long seek(long elapsed,Action action){
            Position pos=position(elapsed);long base=pos.cycle*durationMs;
            if(action==Action.RESTART)return 0;
            if(action==Action.PREVIOUS)return base+boundaries[Math.max(0,pos.index-1)];
            if(action==Action.NEXT)return base+boundaries[pos.index+1];
            return Math.max(0,elapsed);
        }
        String status(long elapsed){
            Position p=position(elapsed);Section section=sections.get(p.index);
            return name+" • "+bpm+" BPM\n"+(p.index+1)+"/"+sections.size()+" "+section.stage+" • takt "+(p.beat/4+1)+"/"+section.bars+
                " • beat "+(p.beat%4+1)+"\nPozostało "+Math.max(0,(p.length-p.inside+999)/1000)+" s w sekcji • "+Math.round(p.local*100d/durationMs)+"% pokazu";
        }
        StudioEngine.Frame frame(int lamp,long elapsed){
            Position p=position(elapsed);Section s=sections.get(p.index);
            double beat=p.inside*bpm/60000d,progress=p.inside/(double)p.length;
            StudioEngine.Frame current=stage(lamp,s.stage,beat,progress);
            // One-beat blend between automatically scheduled sections.
            if(beat<1&&(p.index>0||p.cycle>0)){
                int prev=(p.index+sections.size()-1)%sections.size();Section old=sections.get(prev);
                double f=beat*beat*(3-2*beat);
                return StudioEngine.mix(stage(lamp,old.stage,old.bars*4-0.001,1),current,f);
            }
            return current;
        }
        private StudioEngine.Frame stage(int lamp,Stage s,double beat,double progress){
            int a=COLORS[palette][lamp==0?0:1],b=COLORS[palette][lamp==0?1:0];
            // Rounded, two-beat cycles; never hard repetitive strobe.
            double wave=(1-Math.cos(beat*Math.PI+(lamp==0?0:Math.PI)))/2;
            double drift=(1-Math.cos(beat*Math.PI/4))/2;
            StudioEngine.Frame color=StudioEngine.mix(StudioEngine.Frame.rgb(a,100),StudioEngine.Frame.rgb(b,100),s==Stage.DROP?wave:drift*.55);
            double intensity;
            switch(s){
                case INTRO:intensity=.12+.22*drift;break;
                case GROOVE:intensity=.25+.45*wave;break;
                case BUILD:intensity=(.18+.65*progress)*(.55+.45*wave);break;
                case DROP:intensity=.32+.68*wave;break;
                case BREAK:intensity=.08+.21*drift;break;
                default:intensity=.06+.35*(1-progress)*(.7+.3*wave);break;
            }
            int output=(int)Math.round(level*intensity);
            return new StudioEngine.Frame(color.r*output/100,color.g*output/100,color.b*output/100,false);
        }
    }
    static final class Position {
        final int index,beat;final long inside,length,local,cycle;
        Position(int index,long inside,long length,long local,long cycle,int beat){this.index=index;this.inside=inside;this.length=length;this.local=local;this.cycle=cycle;this.beat=beat;}
    }
    /** Show time is independent from wall clock and may freeze or jump by section. */
    static final class Clock {
        private long origin,offset;private boolean held;
        Clock(long now){origin=now;}
        long elapsed(long now){return Math.max(0,offset+(held?0:now-origin));}
        boolean held(){return held;}
        void action(Config cfg,Action action,long now){
            if(action==Action.HOLD){offset=elapsed(now);origin=now;held=!held;return;}
            offset=cfg.seek(elapsed(now),action);origin=now;
        }
    }
}
