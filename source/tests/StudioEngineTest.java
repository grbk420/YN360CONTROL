package com.bongobrygada.yn360control;
import java.util.Arrays;
public class StudioEngineTest {
  static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
  public static void main(String[] args){
    StudioEngine.Step red=new StudioEngine.Step(0xff0000,0x0000ff,100,50,1000,0);
    StudioEngine.Step green=new StudioEngine.Step(0x00ff00,0xff0000,100,100,1000,1000);
    StudioEngine.Program scene=new StudioEngine.Program(StudioEngine.Mode.TIMELINE,Arrays.asList(red,green),false,1000,0,0,0,100,0);
    check(scene.frame(0,0,0).r==255,"first step L1");
    check(scene.frame(1,0,0).b==127,"independent brightness L2");
    StudioEngine.Frame blend=scene.frame(0,1500,0);
    check(blend.r==128&&blend.g==128,"mid fade");
    check(scene.finished(2000)&&!scene.finished(1999),"duration");
    check(scene.frame(0,2000,0).g>=250,"hold final frame");
    StudioEngine.Program loop=new StudioEngine.Program(StudioEngine.Mode.TIMELINE,Arrays.asList(red,green),true,1000,0,0,0,100,0);
    check(loop.frame(0,2000,0).r==255&&!loop.finished(999999),"loop");
    StudioEngine.Program duo=new StudioEngine.Program(StudioEngine.Mode.DUO,null,true,4000,2000,0xff0000,0x0000ff,100,0);
    check(duo.frame(0,2000,0).r==255&&duo.frame(1,2000,0).b<40,"offset separation");
    check(StudioEngine.adaptive(720,100,0,0).r>StudioEngine.adaptive(0,100,0,0).r,"day brightness");
    check(StudioEngine.adaptive(0,100,0,0).white,"daily CCT");
    check(StudioEngine.adaptive(0,0,0,0).g==0,"zero brightness");
    StudioEngine.Program bench=new StudioEngine.Program(StudioEngine.Mode.BENCHMARK,null,false,1000,0,0,0,35,0);
    check(bench.finished(12000)&&!bench.finished(11999),"benchmark duration");
    AudioAnalyzer analyzer=new AudioAnalyzer(); short[] tone=new short[1024];
    for(int i=0;i<tone.length;i++)tone[i]=(short)(16000*Math.sin(i*2*Math.PI*80/16000));
    AudioAnalyzer.Result result=analyzer.process(tone,tone.length,1000,65);
    check(result.bass>result.high,"bass separation");
    AudioAnalyzer high=new AudioAnalyzer();for(int i=0;i<tone.length;i++)tone[i]=(short)(16000*Math.sin(i*2*Math.PI*5000/16000));
    result=high.process(tone,tone.length,1000,65);check(result.high>result.bass,"high separation");
    Yn360Status decoded=Yn360Status.parse(new byte[]{(byte)0xae,(byte)0xaa,3,33,66,0x56});
    check(decoded!=null&&decoded.whiteOn&&decoded.channel==3&&decoded.cool==33&&decoded.warm==66,"status decode");
    check(Yn360Status.parse(new byte[]{(byte)0xae,(byte)0xa1,1,2,3,0x56})==null,"reject RGB as white status");
    check(Yn360Status.parse(new byte[]{(byte)0xae,(byte)0xaa,0,33,66,0x56})==null,"reject invalid channel");
    check(Yn360Status.query()[1]==0x33,"query opcode");
    StudioEngine.Program probe=new StudioEngine.Program(StudioEngine.Mode.RGB_PROBE,null,false,1000,0,0,0,100,0);
    int[][] expected={{0,0,0},{64,0,0},{128,0,0},{0,64,0},{0,128,0},{0,0,64},{0,0,128}};
    for(int i=0;i<7;i++)for(int lamp=0;lamp<2;lamp++){
      StudioEngine.Frame f=probe.frame(lamp,i*3000,0);
      check(!f.white&&f.r==expected[i][0]&&f.g==expected[i][1]&&f.b==expected[i][2],"probe step "+i);
    }
    check(!probe.finished(20999)&&probe.finished(21000)&&probe.frame(0,21000,0).b==128,"probe duration");
    Yn360RgbFeedback.Channels rx=Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,0x49,0x2e,0x2e,0,0x5a,0});
    check(rx!=null&&rx.r==73&&rx.g==46&&rx.b==46&&rx.dominant().equals("R"),"red observation");
    check(Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,0x2d,0x31,0x3e,0,0x5a,0}).dominant().equals("B"),"blue observation");
    check(Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,0x2e,0x41,0x32,0,0x5a,0}).dominant().equals("G"),"green observation");
    check(Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,0,0,0,0,0x5a,1})==null,"unknown suffix is raw");
    check(Yn360RgbFeedback.parse(Yn360Status.query())==null,"not RGB feedback");
    Yn360RgbFeedback.Capture capture=new Yn360RgbFeedback.Capture();
    capture.begin(100);capture.receive(rx,110);
    capture.transmit(Yn360RgbFeedback.command(new byte[]{(byte)0xae,(byte)0xa1,64,0,0,0x56}),200);
    capture.receive(rx,240);capture.finish(310,false);capture.receive(rx,320);
    String log=capture.report(400);
    check(log.contains("przerwany")&&log.contains("TX: 1")&&log.contains("RX F0 A1: 2")&&log.contains("40 ms wcześniej")&&log.contains("brak wcześniejszego TX"),"ordered capture");
    capture.begin(500);check(capture.report(501).contains("Brak rozpoznanych"),"empty feedback");
    System.out.println("Studio Engine tests passed");
  }
}
