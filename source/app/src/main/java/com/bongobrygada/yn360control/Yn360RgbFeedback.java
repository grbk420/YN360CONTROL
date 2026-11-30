package com.bongobrygada.yn360control;

import java.util.ArrayList;
import java.util.List;

/** Passive observations only: neither an optical measurement nor an RGB acknowledgement. */
final class Yn360RgbFeedback {
    static final class Channels {
        final int r,g,b;
        Channels(int r,int g,int b){this.r=r;this.g=g;this.b=b;}
        String values(){return "R="+r+" G="+g+" B="+b;}
        String rawOrder(){return String.format(java.util.Locale.US,"%02X %02X %02X",r,b,g);}
        String dominant(){
            if(r==0&&g==0&&b==0)return "zero";
            if(r>=g+4&&r>=b+4)return "R";
            if(g>=r+4&&g>=b+4)return "G";
            if(b>=r+4&&b>=g+4)return "B";
            return "mieszany / neutralny";
        }
    }
    static Channels parse(byte[] value){
        if(value==null||value.length!=8||(value[0]&255)!=0xf0||(value[1]&255)!=0xa1
            ||value[5]!=0||value[6]!=0x5a||value[7]!=0)return null;
        // Controlled pure-channel test on two units: F0 A1 reports R, B, G.
        return new Channels(value[2]&255,value[4]&255,value[3]&255);
    }
    static Channels command(byte[] value){
        if(value==null||value.length!=6||(value[0]&255)!=0xae||(value[1]&255)!=0xa1||value[5]!=0x56)return null;
        return new Channels(value[2]&255,value[3]&255,value[4]&255);
    }
    static final class Capture {
        private static final int LIMIT=160;
        private final List<String> lines=new ArrayList<>();
        private long start=-1,lastTxTime=-1,end=-1;
        private Channels lastTx;
        private int tx,rx,omitted,txWithRx,profileMatch,profileDeviation,profileOutside;
        private long delaySum,delayMin,delayMax;
        private boolean awaitingFirst;
        private String profile="";
        private int planned;
        private boolean running;
        private String finalState="";
        void begin(long now,String profile,int planned){
            lines.clear();start=now;lastTxTime=-1;end=-1;lastTx=null;
            tx=rx=omitted=txWithRx=profileMatch=profileDeviation=profileOutside=0;delaySum=delayMax=0;delayMin=Long.MAX_VALUE;
            awaitingFirst=false;running=true;finalState="";this.profile=profile;this.planned=planned;
        }
        void finish(long now,boolean completed){
            if(running){running=false;end=now;finalState=completed?"ukończony":"przerwany";}
        }
        void transmit(Channels c,long now){
            if(!running||c==null)return;
            lastTx=c;lastTxTime=now;tx++;awaitingFirst=true;
            add(now,"TX "+c.values());
        }
        void receive(Channels c,long now){
            if(!running||c==null)return;
            rx++;
            String profileLine="";
            if(awaitingFirst&&lastTx!=null){
                awaitingFirst=false;txWithRx++;
                long delay=Math.max(0,now-lastTxTime);
                delaySum+=delay;delayMin=Math.min(delayMin,delay);delayMax=Math.max(delayMax,delay);
                if(delay>=250&&delay<=1000){
                    Yn360RgbProfile.Comparison compared=Yn360RgbProfile.compare(lastTx,c);
                    switch(compared.verdict){
                        case MATCH:profileMatch++;break;
                        case DEVIATION:profileDeviation++;break;
                        case OUTSIDE_RANGE:profileOutside++;break;
                    }
                    profileLine=" • "+compared.title();
                }
            }
            add(now,"RX "+c.values()+" • "+c.dominant()+" • raw RBG "+c.rawOrder()+(lastTx==null?" • brak wcześniejszego TX":
                " • ostatni TX "+lastTx.values()+" ("+Math.max(0,now-lastTxTime)+" ms wcześniej)")+profileLine);
        }
        private void add(long now,String line){
            if(lines.size()<LIMIT)lines.add("+"+Math.max(0,now-start)+" ms • "+line);
            else omitted++;
        }
        String report(long now){
            if(start<0)return "Nie uruchomiono testu";
            StringBuilder out=new StringBuilder(running?"Test trwa":("Test "+finalState));
            out.append(" • ").append(Math.max(0,(running?now:end)-start)).append(" ms");
            out.append(" • ").append(profile);
            out.append(" • TX: ").append(tx).append("/").append(planned).append(" planowanych • RX F0 A1: ").append(rx);
            out.append("\nTX z min. jednym RX przed kolejnym TX lub końcem: ").append(txWithRx).append("/").append(tx);
            if(txWithRx>0)out.append("\nOdstęp do pierwszego RX (nie ACK): min ").append(delayMin)
                .append(" / śr. ").append(Math.round(delaySum/(double)txWithRx)).append(" / max ").append(delayMax).append(" ms");
            out.append("\nProfil (pierwszy RX 250–1000 ms): zgodne ").append(profileMatch)
                .append(" • odchylenia ").append(profileDeviation).append(" • poza zakresem ").append(profileOutside)
                .append(" • pominięte czasowo ").append(txWithRx-profileMatch-profileDeviation-profileOutside);
            if(rx==0)out.append("\nBrak rozpoznanych powiadomień F0 A1.");
            if(omitted>0)out.append("\nLimit logu: pominięto ").append(omitted).append(" wpisów.");
            for(String line:lines)out.append("\n").append(line);
            return out.toString();
        }
    }
}
