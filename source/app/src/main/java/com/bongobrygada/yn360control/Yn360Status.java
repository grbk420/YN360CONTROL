package com.bongobrygada.yn360control;

/** Wire format verified in the official pre-2018 YN360 app; not a battery or RGB status. */
final class Yn360Status {
    final boolean whiteOn; final int channel,cool,warm;
    private Yn360Status(boolean on,int channel,int cool,int warm){whiteOn=on;this.channel=channel;this.cool=cool;this.warm=warm;}
    static byte[] query(){return new byte[]{(byte)0xae,0x33,0,0,0,0x56};}
    static Yn360Status parse(byte[] packet){
        if(packet==null||packet.length!=6||(packet[0]&255)!=0xae||(packet[5]&255)!=0x56)return null;
        int op=packet[1]&255,channel=packet[2]&255,cool=packet[3]&255,warm=packet[4]&255;
        if((op!=0xaa&&op!=0xee)||channel<1||channel>8||cool>99||warm>99)return null;
        return new Yn360Status(op==0xaa,channel,cool,warm);
    }
}
