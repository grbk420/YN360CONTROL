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
    StudioEngine.Program profile=new StudioEngine.Program(StudioEngine.Mode.RGB_PROFILE,null,false,1000,0,0,0,100,0);
    int[] levels={16,32,64,128,192,255};
    check(profile.isRgbProbe()&&profile.probeSteps()==23&&profile.durationMs==46000,"full profile");
    for(int c=0;c<3;c++)for(int i=0;i<levels.length;i++){
      StudioEngine.Frame f=profile.frame(0,(1+c*6+i)*2000,0);
      check(!f.white&&f.r==(c==0?levels[i]:0)&&f.g==(c==1?levels[i]:0)&&f.b==(c==2?levels[i]:0),"profile channel "+c+" "+i);
    }
    int[][] mixes={{64,128,32},{32,64,128},{128,32,64},{64,64,64}};
    for(int i=0;i<4;i++){StudioEngine.Frame f=profile.frame(1,(19+i)*2000,0);
      check(f.r==mixes[i][0]&&f.g==mixes[i][1]&&f.b==mixes[i][2],"profile mixture "+i);}
    check(profile.finished(46000)&&!profile.finished(45999)&&profile.frame(0,46000,0).r==64,"full duration");
    int[][] raw={{0,0,0},{63,0,0},{80,0,0},{0,0,58},{0,0,71},{0,56,0},{0,70,0},
                 {0,0,0},{60,0,0},{77,0,0},{0,0,57},{0,0,70},{0,57,0},{0,71,0}};
    String[] dominant={"zero","R","R","G","G","B","B"};
    for(int i=0;i<raw.length;i++){
      Yn360RgbFeedback.Channels v=Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,(byte)raw[i][0],(byte)raw[i][1],(byte)raw[i][2],0,0x5a,0});
      check(v.r==raw[i][0]&&v.g==raw[i][2]&&v.b==raw[i][1]&&v.dominant().equals(dominant[i%7]),"controlled sample "+i);
    }
    Yn360RgbFeedback.Channels rx=Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,10,(byte)255,(byte)128,0,0x5a,0});
    check(rx.r==10&&rx.g==128&&rx.b==255&&rx.rawOrder().equals("0A FF 80"),"unsigned mixed RX order");
    Yn360RgbFeedback.Channels tx=Yn360RgbFeedback.command(new byte[]{(byte)0xae,(byte)0xa1,10,(byte)255,(byte)128,0x56});
    check(tx.r==10&&tx.g==255&&tx.b==128,"TX order unchanged");
    check(Yn360RgbFeedback.parse(new byte[]{(byte)0xf0,(byte)0xa1,0,0,0,0,0x5a,1})==null,"unknown suffix is raw");
    check(Yn360RgbFeedback.parse(Yn360Status.query())==null,"not RGB feedback");
    Yn360RgbFeedback.Capture capture=new Yn360RgbFeedback.Capture();
    capture.begin(100,"test",3);capture.receive(rx,110);
    capture.transmit(tx,200);capture.receive(rx,240);capture.receive(rx,250);
    capture.transmit(tx,260);capture.transmit(tx,270);capture.receive(rx,330);
    capture.finish(340,false);capture.receive(rx,350);
    String log=capture.report(400);
    check(log.contains("przerwany")&&log.contains("TX: 3/3")&&log.contains("RX F0 A1: 4")&&log.contains("40 ms wcześniej")&&log.contains("brak wcześniejszego TX")&&log.contains("końcem: 2/3")&&log.contains("min 40 / śr. 50 / max 60 ms"),"ordered capture");
    capture.begin(500,"test",3);check(capture.report(501).contains("Brak rozpoznanych"),"empty feedback");
    int[][][] observations={
      {{51,55,63,80,97,113},{48,51,58,71,83,96},{46,49,56,70,-1,96}},
      {{48,52,60,77,94,110},{47,50,57,70,83,96},{47,50,57,71,84,97}}
    };
    for(int lamp=0;lamp<2;lamp++)for(int c=0;c<3;c++)for(int i=0;i<6;i++)if(observations[lamp][c][i]>=0){
      int level=levels[i],value=observations[lamp][c][i];
      Yn360RgbFeedback.Channels sent=new Yn360RgbFeedback.Channels(c==0?level:0,c==1?level:0,c==2?level:0);
      Yn360RgbFeedback.Channels received=new Yn360RgbFeedback.Channels(c==0?value:0,c==1?value:0,c==2?value:0);
      check(Yn360RgbProfile.compare(sent,received).verdict==Yn360RgbProfile.Verdict.MATCH,"observed pure level");
    }
    int[][][] mixedRx={{{63,71,49},{55,58,70},{80,51,56},{63,58,56}},
                     {{60,70,50},{52,57,71},{77,50,57},{60,57,57}}};
    for(int lamp=0;lamp<2;lamp++)for(int i=0;i<4;i++){
      Yn360RgbFeedback.Channels sent=new Yn360RgbFeedback.Channels(mixes[i][0],mixes[i][1],mixes[i][2]);
      Yn360RgbFeedback.Channels received=new Yn360RgbFeedback.Channels(mixedRx[lamp][i][0],mixedRx[lamp][i][1],mixedRx[lamp][i][2]);
      check(Yn360RgbProfile.compare(sent,received).verdict==Yn360RgbProfile.Verdict.MATCH,"mixed reference");
    }
    Yn360RgbFeedback.Channels zero=new Yn360RgbFeedback.Channels(0,0,0),red64=new Yn360RgbFeedback.Channels(64,0,0),redRx=new Yn360RgbFeedback.Channels(63,0,0);
    check(Yn360RgbProfile.compare(zero,zero).verdict==Yn360RgbProfile.Verdict.MATCH,"zero");
    check(Yn360RgbProfile.compare(red64,zero).verdict==Yn360RgbProfile.Verdict.DEVIATION,"known mismatch");
    check(Yn360RgbProfile.compare(new Yn360RgbFeedback.Channels(15,0,0),zero).verdict==Yn360RgbProfile.Verdict.OUTSIDE_RANGE,"untested lower levels");
    Yn360RgbProfile.Monitor monitor=new Yn360RgbProfile.Monitor();
    monitor.controlWrite(red64,1000);monitor.receive(redRx,1100);
    check(monitor.report(1200).contains("oczekiwanie"),"too early");
    monitor.receive(redRx,1430);check(monitor.report(2100).contains("ZGODNY"),"matched monitor");
    monitor.controlWrite(red64,1500);monitor.receive(redRx,1900);
    check(monitor.report(2000).contains("szybkie"),"fast writes suppressed");
    monitor.controlWrite(red64,3000);monitor.receive(redRx,4050);
    check(monitor.report(4100).contains("brak RX"),"late RX");
    monitor.controlWrite(null,4300);check(monitor.report(4400).contains("brak ostatniej"),"non-RGB invalidation");
    monitor.clear();check(monitor.report(10000).contains("brak ostatniej"),"disconnect clears");
    DarkLabEngine.Room room=new DarkLabEngine.Room(0xff8000,0x0040ff,50,25);
    check(room.frame(0).r==127&&room.frame(0).g==64&&room.frame(0).b==0,"room L1 independent");
    check(room.frame(1).r==0&&room.frame(1).g==16&&room.frame(1).b==63,"room L2 independent");
    check(new DarkLabEngine.Room(0xffffff,0xffffff,0,500).frame(0).r==0,"room zero");
    DarkLabEngine.Flash flash=new DarkLabEngine.Flash(0xff0000,0x0000ff,50,120,0x55,0xaa,0);
    StudioEngine.Program fp=StudioEngine.Program.flash(flash);
    check(fp.frame(0,250,0).r==127&&fp.frame(1,250,0).b<20,"flash first beat L1");
    check(fp.frame(1,750,0).b==127&&fp.frame(0,750,0).r<20,"flash second beat L2");
    check(fp.frame(0,4250,0).r==127&&!fp.finished(100000),"8-step wrap");
    DarkLabEngine.Flash limited=new DarkLabEngine.Flash(0xffffff,0xffffff,100,500,0xff,0xff,1);
    check(limited.bpm==120&&limited.brightness==65,"flash limits");
    check(limited.frame(0,250).r<=165&&limited.frame(0,0).r<30,"peak and background");
    ShowEngine.Config show=new ShowEngine.Config("test",Arrays.asList(new ShowEngine.Section(ShowEngine.Stage.INTRO,1),new ShowEngine.Section(ShowEngine.Stage.DROP,2)),120,50,0,false);
    check(show.durationMs==6000&&show.position(1999).index==0&&show.position(2000).index==1,"show bar boundaries");
    check(show.position(2500).beat==1&&show.seek(1000,ShowEngine.Action.NEXT)==2000,"show beat and next");
    check(show.seek(3500,ShowEngine.Action.PREVIOUS)==0&&show.seek(3500,ShowEngine.Action.RESTART)==0,"show previous and restart");
    ShowEngine.Clock clock=new ShowEngine.Clock(100);
    clock.action(show,ShowEngine.Action.HOLD,1100);check(clock.held()&&clock.elapsed(2500)==1000,"hold freezes");
    clock.action(show,ShowEngine.Action.HOLD,2500);check(!clock.held()&&clock.elapsed(3000)==1500,"resume keeps position");
    clock.action(show,ShowEngine.Action.NEXT,3000);check(clock.elapsed(3000)==2000,"seek clock");
    ShowEngine.Config looping=new ShowEngine.Config("loop",show.sections,120,65,0,true);
    check(looping.position(6000).index==0&&looping.position(6000).cycle==1,"show loop");
    StudioEngine.Program sp=StudioEngine.Program.show(show);check(!sp.finished(5999)&&sp.finished(6000),"show duration");
    check(sp.frame(0,3000,0).r!=sp.frame(1,3000,0).r||sp.frame(0,3000,0).b!=sp.frame(1,3000,0).b,"show duo");
    for(int t=0;t<6000;t+=25){StudioEngine.Frame f=sp.frame(0,t,0);check(f.r<=128&&f.g<=128&&f.b<=128&&!f.white,"show capped output");}
    check(ShowEngine.template(0).size()==8&&ShowEngine.template(4).size()==8,"five curated shows");
    DjProfileEngine dj=new DjProfileEngine();
    AudioAnalyzer.Result groove=new AudioAnalyzer.Result(.55,.48,.38,.60,false,false,125,90,AudioAnalyzer.Phase.GROOVE);
    AudioAnalyzer.Result kick=new AudioAnalyzer.Result(.85,.48,.25,.75,true,false,125,90,AudioAnalyzer.Phase.GROOVE);
    AudioAnalyzer.Result hat=new AudioAnalyzer.Result(.30,.48,.90,.60,false,true,125,90,AudioAnalyzer.Phase.GROOVE);
    for(int t=0;t<1000;t+=64)dj.update(groove,t);
    dj.update(kick,1000);
    check(dj.render(0,0,true,75,null,1070).value>dj.render(0,1,true,75,null,1070).value+.25,"minimal kick / hat separation");
    check(dj.render(1,1,true,75,null,1100).value>dj.render(0,1,true,75,null,1100).value+.3,"hard bass on both");
    check(dj.render(4,0,true,75,null,1070).value>dj.render(4,1,true,75,null,1070).value+.25,"house downbeat");
    check(dj.render(4,1,true,75,null,1280).value>dj.render(4,0,true,75,null,1280).value+.12,"house offbeat");
    check(dj.render(0,0,true,100,null,1070).value>dj.render(0,0,true,0,null,1070).value+.3,"dynamics");
    check(Math.abs(dj.render(2,0,true,75,null,1070).value-dj.render(2,0,true,75,null,1400).value)<.12,"melodic long envelope");
    dj.update(hat,1450);
    check(dj.render(0,1,true,75,null,1500).value>dj.render(0,0,true,75,null,1500).value+.25,"minimal hat counterpoint");
    float[] custom={180,285,20,50};
    // All five profiles must remain distinct on exactly the same synthetic club rhythm and palette.
    double[][] signals=new double[5][96];
    dj.reset();
    for(int tick=0;tick<48;tick++){
      long time=2000+tick*120;
      AudioAnalyzer.Result input=tick%4==0?kick:tick%4==2?hat:groove;dj.update(input,time);
      for(int m=0;m<5;m++)for(int lamp=0;lamp<2;lamp++){
        DjProfileEngine.Output o=dj.render(m,lamp,true,75,custom,time);
        signals[m][tick*2+lamp]=o.value;
        check(o.value>=0&&o.value<=.94&&o.hue>=0&&o.hue<360,"bounded profile output");
      }
    }
    for(int a=0;a<5;a++)for(int m=a+1;m<5;m++){double distance=0;for(int k=0;k<signals[a].length;k++)distance+=Math.abs(signals[a][k]-signals[m][k]);
      check(distance/signals[a].length>.065,"distinct brightness pattern "+a+"/"+m);}
    dj.update(new AudioAnalyzer.Result(0,0,0,0,false,false,0,0,AudioAnalyzer.Phase.QUIET),9000);
    for(int m=0;m<5;m++)check(dj.render(m,0,false,100,null,9000).value<.16,"quiet dim profile");
    dj.reset();check(dj.render(0,0,true,100,null,0).value<.04,"no startup false kick");
    LivePadEngine pads=new LivePadEngine();
    check(LivePadEngine.route(0,3)==1&&LivePadEngine.route(1,3)==2&&LivePadEngine.route(0,2)==2,"pad routing");
    pads.press(0,3,1000);pads.press(1,3,1000);pads.audio(kick,1000);
    int left=pads.render(0,0,255,1000),right=pads.render(1,0,255,1000);
    check((left>>16)>0&&(left&255)<((left>>16)&255),"red kick");
    check(((right>>8)&255)>0&&(right&255)<((right>>8)&255),"yellow hat");
    pads.release(0,1001);pads.render(0,0,255,1300);
    check(pads.render(0,0,255,1500)!=0,"release fade");
    pads.render(0,0,255,1750);check(pads.render(0,0x123456,255,2000)==0x123456,"automatic return");
    pads.press(8,3,2100);pads.render(1,0xffffff,255,2100);check(pads.render(1,0xffffff,255,2300)==0,"blackout wins");
    pads.clear(3);check(pads.render(1,0x123456,255,2400)==0x123456,"clear cancels pads");
    pads.setColor(0,0x00ff00);check(pads.color(0)==0x00ff00,"custom pad colour");
    ManualPadEngine manual=new ManualPadEngine();int[] manualColors=LivePadEngine.DEFAULTS.clone();
    check(manual.frame(0,166,manualColors,1000)==0&&manual.frame(1,166,manualColors,1000)==0,"manual black idle");
    manual.press(0,3,1000);check(manual.frame(0,166,manualColors,1000)!=0&&manual.frame(1,166,manualColors,1000)==0,"manual kick L1");
    manual.press(1,3,1001);check(manual.frame(1,166,manualColors,1001)!=0,"manual hat L2");
    manual.release(0);check(manual.frame(0,166,manualColors,1002)==0&&manual.frame(1,166,manualColors,1002)!=0,"release one finger");
    manual.release(1);check(manual.frame(1,166,manualColors,1003)==0,"release all immediate darkness");
    manual.press(6,3,2000);check(manual.frame(0,166,manualColors,6000)>manual.frame(0,166,manualColors,2000),"build held grows");
    manual.press(8,3,6100);check(manual.frame(0,166,manualColors,6100)==0,"manual blackout");manual.release(8);
    check(manual.frame(0,166,manualColors,6200)!=0,"other held pad resumes");
    manual.clear();check(manual.frame(0,166,manualColors,7000)==0&&manual.frame(1,166,manualColors,7000)==0,"cancel dark");
    check(LampPairing.same("AA:BB","aa:bb")&&!LampPairing.same(null,null),"case insensitive address");
    check(LampPairing.conflicts("AA","BB","aa")&&!LampPairing.conflicts("CC","AA","BB"),"actual and saved peer address conflict");
    check(LampPairing.likely("YN-360",false)&&LampPairing.likely(null,true)&&!LampPairing.likely("Headphones",false),"scan candidate classification");
    manual.setBpm(120);manual.pressRouted(0,2,10000);
    check(manual.frame(0,166,manualColors,10000)==0&&manual.frame(1,166,manualColors,10000)>manual.frame(1,166,manualColors,10250),"kick held contrast and custom routing");
    manual.release(0);manualColors[7]=0xffffff;manual.pressRouted(7,3,11000);
    int white=manual.frame(0,166,manualColors,11000);
    check((white&255)==((white>>8)&255)&&(white&255)==(white>>16),"white drop colour");
    check((white&255)<60&&manual.dropHeldMs(13000)==2000,"drop starts low and hold progress");
    int early=0,late=0;boolean leftLeads=false,rightLeads=false;
    for(int t=0;t<7500;t+=25){
      int aDrop=manual.frame(0,166,manualColors,11000+t)&255,bDrop=manual.frame(1,166,manualColors,11000+t)&255;
      check(aDrop<=166&&bDrop<=166&&aDrop+bDrop>0,"dual drop bounded and no simultaneous blackout");
      if(t<1000)early=Math.max(early,Math.max(aDrop,bDrop));
      if(t>=5000){late=Math.max(late,Math.max(aDrop,bDrop));leftLeads|=aDrop>bDrop*3;rightLeads|=bDrop>aDrop*3;}
    }
    check(late>early*2&&leftLeads&&rightLeads,"drop ramp and alternation");
    manual.release(7);check(manual.frame(0,166,manualColors,19000)==0&&manual.dropHeldMs(19000)==-1,"drop release");
    manual.pressRouted(7,2,20000);check(manual.frame(0,166,manualColors,25000)==0&&manual.frame(1,166,manualColors,25000)>0,"solo drop fallback");
    manual.clear();check(manual.frame(0,166,manualColors,12000)==0,"manual black idle after pulses");
    System.out.println("Studio Engine tests passed");
  }
}
