package com.bongobrygada.yn360control;

import java.util.ArrayList;
import java.util.List;

/** Passive observations only: neither an optical measurement nor an RGB acknowledgement. */
final class Yn360RgbFeedback {
    static final class Channels {
        final int r,g,b;
        Channels(int r,int g,int b){this.r=r;this.g=g;this.b=b;}
        String values(){return "R="+r+" G="+g+" B="+b;}
        String dominant(){
            if(r>=g+4&&r>=b+4)return "R";
            if(g>=r+4&&g>=b+4)return "G";
            if(b>=r+4&&b>=g+4)return "B";
            return "mieszany / neutralny";
        }
    }
    static Channels parse(byte[] value){
        if(value==null||value.length!=8||(value[0]&255)!=0xf0||(value[1]&255)!=0xa1
            ||value[5]!=0||value[6]!=0x5a||value[7]!=0)return null;
        return new Channels(value[2]&255,value[3]&255,value[4]&255);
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
        private int tx,rx,omitted;
        private boolean running;
        private String finalState="";
        void begin(long now){
            lines.clear();start=now;lastTxTime=-1;end=-1;lastTx=null;tx=rx=omitted=0;running=true;finalState="";
        }
        void finish(long now,boolean completed){
            if(running){running=false;end=now;finalState=completed?"ukończony":"przerwany";}
        }
        void transmit(Channels c,long now){
            if(!running||c==null)return;
            lastTx=c;lastTxTime=now;tx++;
            add(now,"TX "+c.values());
        }
        void receive(Channels c,long now){
            if(!running||c==null)return;
            rx++;
            add(now,"RX "+c.values()+" • "+c.dominant()+(lastTx==null?" • brak wcześniejszego TX":
                " • ostatni TX "+lastTx.values()+" ("+Math.max(0,now-lastTxTime)+" ms wcześniej)"));
        }
        private void add(long now,String line){
            if(lines.size()<LIMIT)lines.add("+"+Math.max(0,now-start)+" ms • "+line);
            else omitted++;
        }
        String report(long now){
            if(start<0)return "Nie uruchomiono testu";
            StringBuilder out=new StringBuilder(running?"Test trwa":("Test "+finalState));
            out.append(" • ").append(Math.max(0,(running?now:end)-start)).append(" ms");
            out.append(" • TX: ").append(tx).append(" • RX F0 A1: ").append(rx);
            if(rx==0)out.append("\nBrak rozpoznanych powiadomień F0 A1.");
            if(omitted>0)out.append("\nLimit logu: pominięto ").append(omitted).append(" wpisów.");
            for(String line:lines)out.append("\n").append(line);
            return out.toString();
        }
    }
}
