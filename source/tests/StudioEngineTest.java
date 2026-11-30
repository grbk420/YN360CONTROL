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
    System.out.println("Studio Engine tests passed");
  }
}
