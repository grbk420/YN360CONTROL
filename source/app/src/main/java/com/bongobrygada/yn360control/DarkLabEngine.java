package com.bongobrygada.yn360control;

/** Pure software tools: an independent pair of RGB room settings and an eight-beat light sequencer. */
final class DarkLabEngine {
    static final class Room {
        final int left,right,levelLeft,levelRight;
        Room(int left,int right,int levelLeft,int levelRight){
            this.left=left&0xffffff;this.right=right&0xffffff;
            this.levelLeft=StudioEngine.clamp(levelLeft,0,100);this.levelRight=StudioEngine.clamp(levelRight,0,100);
        }
        StudioEngine.Frame frame(int lamp){return StudioEngine.Frame.rgb(lamp==0?left:right,lamp==0?levelLeft:levelRight);}
    }
    static final class Flash {
        final int left,right,brightness,bpm,maskLeft,maskRight,style;
        // A selected beat is a rounded pulse, not a rapid on/off strobe.
        Flash(int left,int right,int brightness,int bpm,int maskLeft,int maskRight,int style){
            this.left=left&0xffffff;this.right=right&0xffffff;this.brightness=StudioEngine.clamp(brightness,1,65);
            this.bpm=StudioEngine.clamp(bpm,40,120);this.maskLeft=maskLeft&255;this.maskRight=maskRight&255;
            this.style=StudioEngine.clamp(style,0,1);
        }
        StudioEngine.Frame frame(int lamp,long elapsed){
            double beat=Math.max(0,elapsed)*bpm/60000d;
            int index=(int)((long)beat%8);double phase=beat-Math.floor(beat);
            int mask=lamp==0?maskLeft:maskRight;
            double pulse=(mask&(1<<index))==0?0:Math.sin(Math.PI*phase);
            if(style==1)pulse*=pulse; // shorter, still smooth accent
            // Low background, no repeated hard full-power flashes.
            int strength=(int)Math.round(brightness*(0.12+0.88*pulse));
            return StudioEngine.Frame.rgb(lamp==0?left:right,strength);
        }
    }
}
