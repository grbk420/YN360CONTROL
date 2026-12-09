package com.bongobrygada.yn360control;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import android.view.View;
import java.util.*;

public class MainActivity extends Activity {
    private BluetoothAdapter adapter;
    private BleLightController light1, light2;
    private TextView status;
    private SeekBar brightness, brightnessCct, whiteTemp, red, green, blue, fxSpeed;
    private ColorPaletteView colorPalette;
    private android.view.View colorPreview;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable palettePending;
    private long lastLiveSend=0L;
    private boolean slidersFromPalette=false;
    private int paletteR=255, paletteG=0, paletteB=0;
    private LampEffects lampEffects;
    private ManualPerformancePanel manualPerformance;
    private AlertDialog lampPicker;
    private Runnable stopLampScan;
    private final int[] pairingEpoch={0,0};
    private SeekBar micSensitivity;
    private SeekBar bpmSlider;
    private EditText bpmInput;
    private TextView bpmValue,tapBpmResult,djStatus,djBpmValue,mixStatus;
    private Spinner djLamp1Mode,djLamp2Mode,musicPaletteSpinner;
    private CheckBox djAutoApply;
    private TextView djMixStatusL1,djMixStatusL2;
    private boolean mixerCallbacksReady=false,mixerBatchChange=false;
    private long mixerIgnoreChangesUntil=0L;
    private View musicMoreBody;
    private Button musicMoreBtn,favoriteSaveBtn;
    private LinearLayout favoritesList;
    private final LinkedHashSet<String> favorites=new LinkedHashSet<>();
    private String lastFavoriteKey=null,lastFavoriteName=null;
    private final Handler djUi=new Handler(Looper.getMainLooper());
    private final Runnable djTick=new Runnable(){
        @Override public void run(){
            if(djStatus!=null && lampEffects!=null)
                djStatus.setText(lampEffects.getDjStatus(selectedMask()));
            if(mixStatus!=null)refreshDjMixStatus();
            if(musicStatus!=null&&lightingSession!=null&&lightingSession.music.hasProMode())musicStatus.setText(lightingSession.music.getAnalysisStatus());
            djUi.postDelayed(this,350);
        }
    };
    private final ArrayDeque<Long> recentTaps=new ArrayDeque<>();
    private int selectedBpm=125;
    private static final int TAP_START=4;
    private static final int TAP_HISTORY=12;
    private static final LampEffects.Kind[] MIX_KINDS={
        null,LampEffects.Kind.RAINBOW_FLOW,LampEffects.Kind.NEON_RAVE,
        LampEffects.Kind.DJ_GROOVE,LampEffects.Kind.TECHNO_KICK,
        LampEffects.Kind.DJ_DROP,LampEffects.Kind.DJ_DROP_FLASH,
        LampEffects.Kind.DJ_LASER_CLASH,LampEffects.Kind.DJ_OFFBEAT,
        LampEffects.Kind.STROBE,LampEffects.Kind.STROBE_TURBO,
        LampEffects.Kind.STROBE_SNAP,LampEffects.Kind.STROBE_RAPID,
        LampEffects.Kind.AURORA,
        LampEffects.Kind.HIPHOP_BOOM_BAP,LampEffects.Kind.HIPHOP_TRAP_HATS,
        LampEffects.Kind.HIPHOP_BOUNCE,LampEffects.Kind.HIPHOP_CHILL,
        LampEffects.Kind.HIPHOP_BREAK
    };
    private static final String[] MIX_LABELS={
        "■ Bez efektu","🌈 RGB River","💜 Neon Rave","🎛 Groove BPM",
        "🥁 Techno Kick BPM","⚡ DJ Drop","🔥 Drop × Strobe",
        "💠 Laser Clash","◉ Offbeat Club","⚡ Strobe",
        "⚡ Turbo","⚡ Snap","⚡ Rapid","🌌 Aurora Flow",
        "🥁 Boom Bap","🎩 Trap 808 + Hats","🎧 Hip-Hop Bounce",
        "🌙 Chill Hop","✂ Hip-Hop Break"
    };
    private TextView musicStatus;
    private static final String[] LIVE_NAMES={
        "Bass Reactor","Club Duo","Sound Spectrum","Ambient Audio","Drop Hunter",
        "Kick Swap","Hi-Hat Spark","Bass Ripple","Neon Steps","VU Meter",
        "Color Jump","Sync Flash","Energy Wave",
        "High-Tech Minimal","Hard Techno","Melodic Techno","Trance","House"
    };
    private static final int MIC_REQUEST=306;
    private int pendingMicMode=-1,pendingMicMask=0;
    private LightingSession lightingSession;
    private TextView lamp1State,lamp2State,colorValue,timerStatus1,timerStatus2,selectedTarget;
    private View timerBody, diagnosticsBody;
    private Spinner timerDuration;
    private final Handler timerUi=new Handler(Looper.getMainLooper());
    private final int[] timerMinutes={5,15,30,60,120,240};
    private final Runnable timerTick=new Runnable(){@Override public void run(){refreshTimers();timerUi.postDelayed(this,1000);}};
    private boolean timerReceiverRegistered=false;
    private final BroadcastReceiver timerReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            int expired=intent.getIntExtra("expired",0);
            if(expired!=0){
                lampEffects.stop(expired);
                if(lightingSession!=null)lightingSession.music.stop(expired);
                forMask(expired,BleLightController::off);
            }
            refreshTimers();
        }
    };
    private Button target1, target2, targetBoth;
    private int selectedTargetMask=1;
    private int quickRoomId=-1,quickRoomMask=0,quickRoomLevel=80;
    private int manualMode = 0; // 0 = white, 1 = RGB
    private static final int DRAFT_NONE=-1,DRAFT_CCT=0,DRAFT_RGB=1;
    private final int[] draftMode={DRAFT_NONE,DRAFT_NONE};
    private final int[][] draftRgb={{255,0,0},{255,0,0}};
    private final int[][] draftCct={{0,0,128,210},{0,0,128,210}};
    private int activeTab=0;
    private CheckBox cctRgbFallback2;
    private TextView diagResults2;
    private CheckBox diagUseAck2;
    private Spinner cctChannel2;
    private String diagLast2="Nie uruchomiono testu";
    private SharedPreferences prefs;
    private static final String PREF_L1 = "lamp1_mac";
    private static final String PREF_L2 = "lamp2_mac";
    private static final String PREF_L1_NAME = "lamp1_name";
    private static final String PREF_L2_NAME = "lamp2_name";
    private final LightingSession.Observer lightingObserver=(index,state)->runOnUiThread(()->{
        if(status!=null)status.setText("L"+index+": "+state);
        if(light1!=null && light2!=null)updateButtons();
        if(index==2 && diagResults2!=null)showDiag2();
    });


    private static class Candidate {
        BluetoothDevice device;
        int rssi;
        String name;
        boolean advertisesYnService;
        Candidate(BluetoothDevice d, int r, String n, boolean adv){ device=d; rssi=r; name=n; advertisesYnService=adv; }
    }

    @Override public void onCreate(Bundle b){
        super.onCreate(b); setContentView(R.layout.activity_main);
        prefs=getSharedPreferences("yn360", MODE_PRIVATE);
        status=findViewById(R.id.status);
        lamp1State=findViewById(R.id.lamp1State); lamp2State=findViewById(R.id.lamp2State); colorValue=findViewById(R.id.colorValue);
        timerStatus1=findViewById(R.id.timerStatus1); timerStatus2=findViewById(R.id.timerStatus2); timerDuration=findViewById(R.id.timerDuration);
        timerBody=findViewById(R.id.timerBody); diagnosticsBody=findViewById(R.id.diagnosticsBody); selectedTarget=findViewById(R.id.selectedTarget);
        brightness=findViewById(R.id.brightness); brightnessCct=findViewById(R.id.brightnessCct); whiteTemp=findViewById(R.id.whiteTemp);
        red=findViewById(R.id.red); green=findViewById(R.id.green); blue=findViewById(R.id.blue);
        fxSpeed=findViewById(R.id.fxSpeed);
        colorPalette=findViewById(R.id.colorPalette); colorPreview=findViewById(R.id.colorPreview);
        target1=findViewById(R.id.target1); target2=findViewById(R.id.target2); targetBoth=findViewById(R.id.targetBoth);
        cctRgbFallback2=findViewById(R.id.cctRgbFallback2);
        diagResults2=findViewById(R.id.diagResults2);
        diagUseAck2=findViewById(R.id.diagUseAck2);
        cctChannel2=findViewById(R.id.cctChannel2);

        BluetoothManager bm=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE); adapter=bm.getAdapter();
        lightingSession=LightingSession.get(getApplicationContext());
        light1=lightingSession.first;
        light2=lightingSession.second;
        lampEffects=lightingSession.effects;
        light2.setWhiteChannel(prefs.getInt("cct_channel_2",1));
        lightingSession.attach(lightingObserver);

        findViewById(R.id.updatesBtn).setOnClickListener(v->openUpdates());
        findViewById(R.id.connect1).setOnClickListener(v->chooseVerifiedLamp(1));
        findViewById(R.id.connect2).setOnClickListener(v->chooseVerifiedLamp(2));
        findViewById(R.id.lampPairBtn).setOnClickListener(v->showPairTools());
        findViewById(R.id.identify1).setOnClickListener(v->identify(light1, "Lampa 1"));
        findViewById(R.id.identify2).setOnClickListener(v->identify(light2, "Lampa 2"));
        findViewById(R.id.onBtn).setOnClickListener(v->{
            int mask=selectedMask();
            stopFx(false);
            int connected=readyMask(mask);
            for(int i=0;i<2;i++){
                int bit=1<<i;
                if((connected&bit)!=0)applyPowerOn(i);
            }
            showPowerMessage("WŁĄCZ",mask,connected);
            refreshTargetLabel();
        });
        findViewById(R.id.offBtn).setOnClickListener(v->{
            int mask=selectedMask();
            stopFx(false);
            cancelTimer(mask);
            int connected=readyMask(mask);
            forMask(mask,BleLightController::off);
            showPowerMessage("WYŁĄCZ",mask,connected);
            refreshTargetLabel();
        });
        findViewById(R.id.whiteBtn).setOnClickListener(v->applySelectedMode(1));
        findViewById(R.id.rgbBtn).setOnClickListener(v->applySelectedMode(0));
        findViewById(R.id.policeBtn).setOnClickListener(v->startPolice());
        findViewById(R.id.discoBtn).setOnClickListener(v->startDisco());
        findViewById(R.id.strobeBtn).setOnClickListener(v->startStrobe());
        findViewById(R.id.turboStrobeBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE_TURBO,"STROBE TURBO ⚠"));
        findViewById(R.id.strobeSnapBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE_SNAP,"STROBE SNAP ⚠"));
        findViewById(R.id.cyberpunkBtn).setOnClickListener(v->startScene(LampEffects.Kind.CYBERPUNK,"CYBERPUNK"));
        findViewById(R.id.synthwaveBtn).setOnClickListener(v->startScene(LampEffects.Kind.SYNTHWAVE,"SYNTHWAVE"));
        findViewById(R.id.rgbRiverBtn).setOnClickListener(v->startScene(LampEffects.Kind.RAINBOW_FLOW,"RGB RIVER"));
        findViewById(R.id.plasmaBtn).setOnClickListener(v->startScene(LampEffects.Kind.PLASMA,"PLASMA"));
        findViewById(R.id.matrixBtn).setOnClickListener(v->startScene(LampEffects.Kind.MATRIX_CODE,"MATRIX CODE"));
        findViewById(R.id.neonTunnelBtn).setOnClickListener(v->startScene(LampEffects.Kind.NEON_TUNNEL,"NEON TUNNEL"));
        findViewById(R.id.arcadeBtn).setOnClickListener(v->startScene(LampEffects.Kind.ARCADE,"ARCADE FLOW"));
        findViewById(R.id.bossAuraBtn).setOnClickListener(v->startScene(LampEffects.Kind.BOSS_AURA,"BOSS AURA"));
        findViewById(R.id.galaxyBtn).setOnClickListener(v->startScene(LampEffects.Kind.GALAXY,"GALAXY"));
        findViewById(R.id.aquaRippleBtn).setOnClickListener(v->startScene(LampEffects.Kind.AQUA_RIPPLE,"AQUA RIPPLE"));
        findViewById(R.id.iceCaveBtn).setOnClickListener(v->startScene(LampEffects.Kind.ICE_CAVE,"ICE CAVE"));
        findViewById(R.id.spaceDriftBtn).setOnClickListener(v->startScene(LampEffects.Kind.SPACE_DRIFT,"SPACE DRIFT"));
        findViewById(R.id.lofiNightBtn).setOnClickListener(v->startScene(LampEffects.Kind.LOFI_NIGHT,"LO-FI NIGHT"));
        findViewById(R.id.cozyGlowBtn).setOnClickListener(v->startScene(LampEffects.Kind.COZY_GLOW,"COZY GLOW"));
        findViewById(R.id.deepFocusBtn).setOnClickListener(v->startScene(LampEffects.Kind.DEEP_FOCUS,"DEEP FOCUS"));
        findViewById(R.id.starfieldBtn).setOnClickListener(v->startScene(LampEffects.Kind.STARFIELD,"STARFIELD"));
        findViewById(R.id.duoChaseBtn).setOnClickListener(v->startScene(LampEffects.Kind.DUO_CHASE,"DUO CHASE"));
        findViewById(R.id.chromaSplitBtn).setOnClickListener(v->startScene(LampEffects.Kind.CHROMA_SPLIT,"CHROMA SPLIT"));
        findViewById(R.id.neonRaveBtn).setOnClickListener(v->startScene(LampEffects.Kind.NEON_RAVE,"NEON RAVE"));
        findViewById(R.id.laserSwapBtn).setOnClickListener(v->startScene(LampEffects.Kind.LASER_SWAP,"LASER SWAP"));
        findViewById(R.id.toxicGlowBtn).setOnClickListener(v->startScene(LampEffects.Kind.TOXIC_GLOW,"TOXIC GLOW"));
        findViewById(R.id.fireIceBtn).setOnClickListener(v->startScene(LampEffects.Kind.FIRE_ICE,"FIRE & ICE"));
        findViewById(R.id.pixelPartyBtn).setOnClickListener(v->startScene(LampEffects.Kind.PIXEL_PARTY,"PIXEL PARTY"));
        findViewById(R.id.electricStormBtn).setOnClickListener(v->startScene(LampEffects.Kind.ELECTRIC_STORM,"ELECTRIC STORM"));
        findViewById(R.id.beatCustomBtn).setOnClickListener(v->
            startScene(LampEffects.Kind.BEAT_125,"BEAT "+selectedBpm+" BPM"));
        findViewById(R.id.djIntroBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_INTRO,"DJ • INTRO"));
        findViewById(R.id.djGrooveBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_GROOVE,"DJ • GROOVE"));
        findViewById(R.id.djTransitionBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_TRANSITION,"DJ • TRANSITION"));
        findViewById(R.id.djBuild8Btn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_BUILD_8,"DJ • BUILD 8 TAKTÓW"));
        findViewById(R.id.djBuild16Btn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_BUILD_16,"DJ • BUILD 16 TAKTÓW"));
        findViewById(R.id.djPreDropBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_PRE_DROP,"DJ • PRE-DROP"));
        findViewById(R.id.djDropBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_DROP,"DJ • DROP NOW"));
        findViewById(R.id.djLaserClashBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_LASER_CLASH,"DJ • LASER CLASH"));
        findViewById(R.id.djOffbeatBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_OFFBEAT,"DJ • OFFBEAT CLUB"));
        findViewById(R.id.djDropFlashBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_DROP_FLASH,"DJ • DROP × STROBE"));
        findViewById(R.id.djFillBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_STROBE_FILL,"DJ • 1 BAR FILL → DROP"));
        findViewById(R.id.djQuickStrobeBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE,"DJ • STROBE"));
        findViewById(R.id.djQuickTurboBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE_TURBO,"DJ • TURBO"));
        findViewById(R.id.djQuickSnapBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE_SNAP,"DJ • SNAP"));
        findViewById(R.id.djQuickRapidBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE_RAPID,"DJ • RAPID"));
        findViewById(R.id.djBreakdownBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_BREAKDOWN,"DJ • BREAKDOWN"));
        findViewById(R.id.djOutroBtn).setOnClickListener(v->startScene(LampEffects.Kind.DJ_OUTRO,"DJ • OUTRO"));
        findViewById(R.id.houseChaseBtn).setOnClickListener(v->startScene(LampEffects.Kind.HOUSE_CHASE,"HOUSE CHASE "+selectedBpm+" BPM"));
        findViewById(R.id.technoKickBtn).setOnClickListener(v->startScene(LampEffects.Kind.TECHNO_KICK,"TECHNO KICK "+selectedBpm+" BPM"));
        findViewById(R.id.discoRainbowBtn).setOnClickListener(v->startScene(LampEffects.Kind.DISCO_RAINBOW,"DISCO RAINBOW "+selectedBpm+" BPM"));
        findViewById(R.id.edmDropBtn).setOnClickListener(v->startScene(LampEffects.Kind.EDM_DROP,"EDM DROP "+selectedBpm+" BPM"));
        findViewById(R.id.bassBounceBtn).setOnClickListener(v->startScene(LampEffects.Kind.BASS_BOUNCE,"BASS BOUNCE "+selectedBpm+" BPM"));
        findViewById(R.id.kickSnareBtn).setOnClickListener(v->startScene(LampEffects.Kind.KICK_SNARE,"KICK & SNARE "+selectedBpm+" BPM"));
        findViewById(R.id.duoPingpongBtn).setOnClickListener(v->startScene(LampEffects.Kind.DUO_PINGPONG,"DUO PING PONG "+selectedBpm+" BPM"));
        findViewById(R.id.hiphopBoomBapBtn).setOnClickListener(v->startScene(LampEffects.Kind.HIPHOP_BOOM_BAP,"BOOM BAP "+selectedBpm+" BPM"));
        findViewById(R.id.hiphopTrapBtn).setOnClickListener(v->startScene(LampEffects.Kind.HIPHOP_TRAP_HATS,"TRAP 808 + HI-HATS "+selectedBpm+" BPM"));
        findViewById(R.id.hiphopBounceBtn).setOnClickListener(v->startScene(LampEffects.Kind.HIPHOP_BOUNCE,"HIP-HOP BOUNCE "+selectedBpm+" BPM"));
        findViewById(R.id.hiphopChillBtn).setOnClickListener(v->startScene(LampEffects.Kind.HIPHOP_CHILL,"CHILL HOP "+selectedBpm+" BPM"));
        findViewById(R.id.hiphopBreakBtn).setOnClickListener(v->startScene(LampEffects.Kind.HIPHOP_BREAK,"BREAKBEAT HIP-HOP "+selectedBpm+" BPM"));
        findViewById(R.id.strobeRapidBtn).setOnClickListener(v->startScene(LampEffects.Kind.STROBE_RAPID,"STROBE RAPID"));
        findViewById(R.id.syncBeatBtn).setOnClickListener(v->{
            int selected=selectedMask();
            if(lampEffects.syncMusic(selected))
                status.setText("SYNC • pierwsze uderzenie teraz • "+targetLabel(selected));
            else
                status.setText("Najpierw włącz efekt muzyczny dla wybranej lampy");
        });
        findViewById(R.id.flashBtn).setOnClickListener(v->startFlash());
        findViewById(R.id.fadeBtn).setOnClickListener(v->startFade());
        findViewById(R.id.lightningBtn).setOnClickListener(v->startLightning());
        findViewById(R.id.candleBtn).setOnClickListener(v->startCandle());
        findViewById(R.id.oceanBtn).setOnClickListener(v->startScene(LampEffects.Kind.OCEAN,"OCEAN"));
        findViewById(R.id.sunsetBtn).setOnClickListener(v->startScene(LampEffects.Kind.SUNSET,"SUNSET"));
        findViewById(R.id.pulseBtn).setOnClickListener(v->startScene(LampEffects.Kind.PULSE,"PULSE"));
        findViewById(R.id.tvBtn).setOnClickListener(v->startScene(LampEffects.Kind.TV,"TV"));
        findViewById(R.id.neonBtn).setOnClickListener(v->startScene(LampEffects.Kind.NEON,"NEON"));
        findViewById(R.id.dreamBtn).setOnClickListener(v->startScene(LampEffects.Kind.DREAM,"DREAM"));
        findViewById(R.id.moonlightBtn).setOnClickListener(v->startScene(LampEffects.Kind.MOONLIGHT,"MOONLIGHT"));
        findViewById(R.id.lavaBtn).setOnClickListener(v->startScene(LampEffects.Kind.LAVA,"LAVA FLOW"));
        findViewById(R.id.forestBtn).setOnClickListener(v->startScene(LampEffects.Kind.FOREST,"FOREST"));
        findViewById(R.id.duoWaveBtn).setOnClickListener(v->startScene(LampEffects.Kind.DUO_WAVE,"DUO WAVE"));
        findViewById(R.id.auroraBtn).setOnClickListener(v->startScene(LampEffects.Kind.AURORA,"AURORA FLOW"));
        findViewById(R.id.breatheBtn).setOnClickListener(v->startScene(LampEffects.Kind.BREATHING,"SOFT BREATH"));
        findViewById(R.id.sleepBtn).setOnClickListener(v->startScene(LampEffects.Kind.SLEEP,"SLEEP • 15 MIN"));
        findViewById(R.id.trafficNeonBtn).setOnClickListener(v->startScene(LampEffects.Kind.TRAFFIC_NEON,"TRAFFIC NEON"));
        findViewById(R.id.cometTrailBtn).setOnClickListener(v->startScene(LampEffects.Kind.COMET_TRAIL,"COMET TRAIL"));
        findViewById(R.id.heartbeatDuoBtn).setOnClickListener(v->startScene(LampEffects.Kind.HEARTBEAT_DUO,"HEARTBEAT DUO"));
        findViewById(R.id.sunrise20Btn).setOnClickListener(v->startScene(LampEffects.Kind.SUNRISE_20,"SUNRISE 20 MIN"));
        fxSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
          public void onProgressChanged(SeekBar s,int p,boolean fromUser){if(fromUser) lampEffects.changeSpeed(p);}
          public void onStartTrackingTouch(SeekBar s){}
          public void onStopTrackingTouch(SeekBar s){}
        });
        findViewById(R.id.stopFxBtn).setOnClickListener(v->stopFx(true));
        micSensitivity=findViewById(R.id.micSensitivity);
        musicStatus=findViewById(R.id.musicStatus);
        micSensitivity.setProgress(prefs.getInt("mic_sensitivity",65));
        lightingSession.music.setSensitivity(micSensitivity.getProgress());
        lightingSession.music.setProDynamics(prefs.getInt("dj_pro_dynamics",75));
        for(int p=0;p<8;p++)lightingSession.music.setLivePadColor(p,prefs.getInt("live_pad_color_"+p,LivePadEngine.DEFAULTS[p]));
        micSensitivity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(user){
                    lightingSession.music.setSensitivity(value);
                    prefs.edit().putInt("mic_sensitivity",value).apply();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
        });
        findViewById(R.id.liveBassBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.BASS_REACTOR));
        findViewById(R.id.liveClubBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.CLUB_DUO));
        findViewById(R.id.liveSpectrumBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.SPECTRUM));
        findViewById(R.id.liveAmbientBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.AMBIENT_AUDIO));
        findViewById(R.id.liveDropBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.DROP_HUNTER));
        findViewById(R.id.liveKickSwapBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.KICK_SWAP));
        findViewById(R.id.liveHiHatBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.HIHAT_SPARK));
        findViewById(R.id.liveRippleBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.BASS_RIPPLE));
        findViewById(R.id.liveStepsBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.NEON_STEPS));
        findViewById(R.id.liveVuBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.VU_METER));
        findViewById(R.id.liveJumpBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.COLOR_JUMP));
        findViewById(R.id.liveStrobeBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.STROBE_SYNC));
        findViewById(R.id.liveWaveBtn).setOnClickListener(v->requestMusicLive(MusicReactiveController.ENERGY_WAVE));
        musicPaletteSpinner=findViewById(R.id.musicPaletteSpinner);
        ArrayAdapter<String> paletteAdapter=new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item,MusicReactiveController.PALETTE_NAMES);
        paletteAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        musicPaletteSpinner.setAdapter(paletteAdapter);
        musicPaletteSpinner.setSelection(Math.max(0,Math.min(
            MusicReactiveController.PALETTE_NAMES.length-1,
            prefs.getInt("music_palette",0))));
        lightingSession.music.setPalette(musicPaletteSpinner.getSelectedItemPosition());
        musicPaletteSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                lightingSession.music.setPalette(position);
                prefs.edit().putInt("music_palette",position).apply();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        musicMoreBtn=findViewById(R.id.musicMoreBtn);
        musicMoreBody=findViewById(R.id.musicMoreBody);
        boolean more=prefs.getBoolean("music_more",false);
        musicMoreBody.setVisibility(more?View.VISIBLE:View.GONE);
        musicMoreBtn.setText(more?"− Ukryj dodatkowe efekty":"＋ Więcej efektów muzycznych (8)");
        musicMoreBtn.setOnClickListener(v->{
            boolean show=musicMoreBody.getVisibility()!=View.VISIBLE;
            musicMoreBody.setVisibility(show?View.VISIBLE:View.GONE);
            musicMoreBtn.setText(show?"− Ukryj dodatkowe efekty":"＋ Więcej efektów muzycznych (8)");
            prefs.edit().putBoolean("music_more",show).apply();
        });
        findViewById(R.id.liveStopBtn).setOnClickListener(v->{
            stopMusicForMask(selectedMask());
            musicStatus.setText("MUSIC LIVE zatrzymany dla "+targetLabel(selectedMask()));
        });
        requestBtPermissions();
        updateButtons();
        setupManualSliders();
        setupColorPalette();
        setupTabs();
        setupCctFallback();
        setupDiagnostics2();
        setupQuickColors();
        setupTimerControls();
        target1.setOnClickListener(v->selectTarget(1));
        target2.setOnClickListener(v->selectTarget(2));
        targetBoth.setOnClickListener(v->selectTarget(3));
        selectTarget(prefs.getInt("target_mask",1));
        setupCollapsibleSections();
        setupFxCategories();
        setupBpmControls();
        setupDjMixer();
        setupFavorites();
        setupStudioPresets();
        setupStudioPro();
        new Handler(Looper.getMainLooper()).postDelayed(this::autoReconnectSaved, 900);
    }

    private int readyMask(int mask){
        return ((mask&1)!=0&&light1.isReady()?1:0)|((mask&2)!=0&&light2.isReady()?2:0);
    }
    private void showPowerMessage(String action,int requested,int ready){
        if(ready==0){
            status.setText(action+": brak połączonej lampy. Połącz Bluetooth.");
            Toast.makeText(this,"Brak połączonych lamp",Toast.LENGTH_SHORT).show();
        }else{
            status.setText(action+": komenda wysłana do "+targetLabel(ready)
                +(ready==requested?"":" (pozostałe rozłączone)"));
        }
    }
    private void refreshTargetLabel(){
        if(selectedTarget==null || light1==null || light2==null)return;
        int mask=selectedMask(),allowed=enabledMask(mask);
        String state=allowed==mask?"WŁĄCZONA":allowed==0?"NACIŚNIJ WŁĄCZ":"CZĘŚCIOWO WŁĄCZONE";
        selectedTarget.setText(targetLabel(mask).toUpperCase(java.util.Locale.ROOT)+" • "+state);
        selectedTarget.setTextColor(android.graphics.Color.parseColor(allowed==mask?"#84EBC8":"#CEB4FF"));
    }
    private void setupCollapsibleSections(){
        setTimerExpanded(prefs.getBoolean("timer_expanded",false));
        setDiagnosticsExpanded(prefs.getBoolean("diagnostics_expanded",false));
        findViewById(R.id.timerToggle).setOnClickListener(v->{
            boolean expanded=timerBody.getVisibility()!=View.VISIBLE;
            prefs.edit().putBoolean("timer_expanded",expanded).apply();
            setTimerExpanded(expanded);
        });
        findViewById(R.id.diagToggle).setOnClickListener(v->{
            boolean expanded=diagnosticsBody.getVisibility()!=View.VISIBLE;
            prefs.edit().putBoolean("diagnostics_expanded",expanded).apply();
            setDiagnosticsExpanded(expanded);
        });
    }
    private void setTimerExpanded(boolean expanded){
        timerBody.setVisibility(expanded?View.VISIBLE:View.GONE);
        ((Button)findViewById(R.id.timerToggle)).setText(expanded?"⌄ Ukryj timer":"⏱ Wyłącznik czasowy ▾");
    }
    private void setDiagnosticsExpanded(boolean expanded){
        diagnosticsBody.setVisibility(expanded?View.VISIBLE:View.GONE);
        ((Button)findViewById(R.id.diagToggle)).setText(expanded?"⌄ Ukryj diagnostykę":"⚙ Serwis i diagnostyka ▾");
    }
    private void updateTimerPresets(){
        int[] ids={R.id.timer5,R.id.timer15,R.id.timer30,R.id.timer60,R.id.timer120};
        int current=timerDuration.getSelectedItemPosition();
        for(int i=0;i<ids.length;i++){
            ((Button)findViewById(ids[i])).setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor(i==current?"#7445CE":"#29334E")));
        }
    }
    private void setupTimerControls(){
        String[] choices={"5 minut","15 minut","30 minut","1 godzina","2 godziny","4 godziny"};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        timerDuration.setAdapter(adapter);
        timerDuration.setSelection(Math.max(0,Math.min(5,prefs.getInt("last_timer_index",2))));
        int[] presets={R.id.timer5,R.id.timer15,R.id.timer30,R.id.timer60,R.id.timer120};
        for(int i=0;i<presets.length;i++){
            final int index=i;
            findViewById(presets[i]).setOnClickListener(v->timerDuration.setSelection(index));
        }
        timerDuration.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){
                prefs.edit().putInt("last_timer_index",pos).apply();updateTimerPresets();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        updateTimerPresets();
        findViewById(R.id.startTimerBtn).setOnClickListener(v->{
            int mask=selectedMask();
            int ready=readyMask(mask);
            if(ready!=mask){
                status.setText("Połącz najpierw wszystkie wybrane lampy");
                Toast.makeText(this,"Wymagane połączenie obu wybranych lamp",Toast.LENGTH_LONG).show();
                return;
            }
            long duration=timerMinutes[timerDuration.getSelectedItemPosition()]*60_000L;
            Intent intent=new Intent(this,LampTimerService.class);
            intent.setAction(LampTimerService.ACTION_SET);
            intent.putExtra("mask",mask);
            intent.putExtra("duration",duration);
            try{
                if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);else startService(intent);
                status.setText("Timer aktywny • "+targetLabel(mask));
                timerUi.postDelayed(this::refreshTimers,350);
            }catch(Exception ex){
                status.setText("Nie można włączyć timera: "+ex.getClass().getSimpleName());
            }
        });
        findViewById(R.id.cancelTimerBtn).setOnClickListener(v->{
            cancelTimer(selectedMask());
            status.setText("Anulowano timer • "+targetLabel(selectedMask()));
        });
        refreshTimers();
    }
    private void cancelTimer(int mask){
        Intent intent=new Intent(this,LampTimerService.class);
        intent.setAction(LampTimerService.ACTION_CANCEL);
        intent.putExtra("mask",mask);
        try{
            // The service may already be active. startService updates it without
            // forcing a new foreground service when no timer is running.
            startService(intent);
        }catch(Exception ignored){}
        timerUi.postDelayed(this::refreshTimers,300);
    }
    private void refreshTimers(){
        long now=System.currentTimeMillis();
        TextView[] labels={timerStatus1,timerStatus2};
        for(int i=0;i<2;i++){
            long end=prefs.getLong("timer_end_"+(i+1),0L);
            long remaining=Math.max(0L,end-now);
            String value=remaining<=0?"brak odliczania":
                String.format(java.util.Locale.getDefault(),"%02d:%02d:%02d",
                    remaining/3600000L,(remaining/60000L)%60,(remaining/1000L)%60);
            labels[i].setText("Lampa "+(i+1)+": "+value);
        }
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter filter=new IntentFilter(LampTimerService.ACTION_CHANGED);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(timerReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(timerReceiver,filter);
        timerReceiverRegistered=true;
        timerUi.post(timerTick);
        djUi.post(djTick);
    }
    @Override protected void onStop(){
        closeLampPicker();
        if(manualPerformance!=null)manualPerformance.close();
        if(lightingSession!=null)lightingSession.music.clearLivePads(3);
        timerUi.removeCallbacks(timerTick);
        djUi.removeCallbacks(djTick);
        if(timerReceiverRegistered){unregisterReceiver(timerReceiver);timerReceiverRegistered=false;}
        super.onStop();
    }

    private String shortMac(String mac){
        if(mac==null || mac.length()<8) return "";
        return mac.substring(Math.max(0, mac.length()-8));
    }

    private void updateButtons(){
        String m1=prefs.getString(PREF_L1,null), m2=prefs.getString(PREF_L2,null);
        String n1=prefs.getString(PREF_L1_NAME,"YN360"), n2=prefs.getString(PREF_L2_NAME,"YN360");
        ((Button)findViewById(R.id.connect1)).setText(m1==null?"Połącz":"Zmień");
        ((Button)findViewById(R.id.connect2)).setText(m2==null?"Połącz":"Zmień");
        lamp1State.setText(light1.isReady()?"● "+n1+" • "+shortMac(light1.connectionAddress()):(m1!=null?"◌ Zapamiętana • "+shortMac(m1):"○ Rozłączona"));
        lamp2State.setText(light2.isReady()?"● "+n2+" • "+shortMac(light2.connectionAddress()):(m2!=null?"◌ Zapamiętana • "+shortMac(m2):"○ Rozłączona"));
        lamp1State.setTextColor(android.graphics.Color.parseColor(light1.isReady()?"#41E7A8":"#9CA9C4"));
        lamp2State.setTextColor(android.graphics.Color.parseColor(light2.isReady()?"#41E7A8":"#9CA9C4"));
        refreshTargetLabel();
    }

    private boolean hasBtPermissions(){
        if(Build.VERSION.SDK_INT>=31)
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }

    private void requestBtPermissions(){
        if(Build.VERSION.SDK_INT>=31 && !hasBtPermissions())
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT},55);
        else if(Build.VERSION.SDK_INT<31 && !hasBtPermissions())
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION},56);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults){
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if(requestCode==MIC_REQUEST){
            boolean granted=grantResults.length>0&&
                grantResults[0]==PackageManager.PERMISSION_GRANTED;
            if(granted && pendingMicMode>=0)startMusicLive(pendingMicMask,pendingMicMode);
            else if(musicStatus!=null)musicStatus.setText("Brak zgody na mikrofon • MUSIC LIVE wyłączony");
            pendingMicMode=-1;pendingMicMask=0;
            return;
        }
        if(hasBtPermissions()) new Handler(Looper.getMainLooper()).postDelayed(this::autoReconnectSaved,300);
    }

    @SuppressWarnings("MissingPermission")
    private void autoReconnectSaved(){
        if(!hasBtPermissions()||adapter==null||!adapter.isEnabled()||lampPicker!=null||isFinishing())return;
        String m1=prefs.getString(PREF_L1,null),m2=prefs.getString(PREF_L2,null);
        if(LampPairing.same(m1,m2)){status.setText("Powielony adres BLE • użyj LAMPY / RESET");return;}
        try{
            if(m1!=null&&light1.connectionAddress()==null&&!LampPairing.conflicts(m1,m2,light2.connectionAddress()))light1.connect(adapter.getRemoteDevice(m1));
            if(m2!=null&&light2.connectionAddress()==null&&!LampPairing.conflicts(m2,m1,light1.connectionAddress()))light2.connect(adapter.getRemoteDevice(m2));
        }catch(Exception e){status.setText("Nie udało się połączyć zapamiętanej lampy");}
    }
    private void closeLampPicker(){
        Runnable stop=stopLampScan;stopLampScan=null;if(stop!=null)stop.run();
        AlertDialog d=lampPicker;lampPicker=null;if(d!=null&&d.isShowing())d.dismiss();
    }
    private void stopPairTarget(int mask){
        if(manualPerformance!=null)manualPerformance.close();
        stopDarkLabTarget(mask);cancelTimer(mask);cancelForMask(mask);
    }
    private void forgetPairTarget(int mask){
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0)pairingEpoch[i]++;stopPairTarget(mask);
        SharedPreferences.Editor ed=prefs.edit();
        if((mask&1)!=0){light1.disconnect();ed.remove(PREF_L1).remove(PREF_L1_NAME);}
        if((mask&2)!=0){light2.disconnect();ed.remove(PREF_L2).remove(PREF_L2_NAME);}
        ed.apply();updateButtons();
        status.setText("Wyczyszczono przypisania • "+targetLabel(mask));
    }
    private void showPairTools(){
        String a=light1.connectionAddress(),b=light2.connectionAddress();
        String summary="L1: "+(a==null?"brak":a)+"\nL2: "+(b==null?"brak":b)+"\nJeśli obie lampy reagują razem, sprawdź ich fizyczne kanały: L1 = H1, L2 = H2. Test używa stałych kolorów, bez migania.";
        new AlertDialog.Builder(this).setTitle("Lampy • przypisania").setMessage(summary)
            .setPositiveButton("Test L1 / L2",(d,w)->showIsolationTest())
            .setNeutralButton("Reset obu",(d,w)->new AlertDialog.Builder(this).setTitle("Zresetować przypisania L1 i L2?")
                .setMessage("Zatrzyma efekty, anuluje timery i rozłączy obie lampy. Presety i kolory zostają.")
                .setPositiveButton("Reset",(dd,ww)->forgetPairTarget(3)).setNegativeButton("Anuluj",null).show())
            .setNegativeButton("Zamknij",null).show();
    }
    private void showIsolationTest(){
        if(!darkLabReady(3))return;
        if(LampPairing.same(light1.connectionAddress(),light2.connectionAddress())){
            Toast.makeText(this,"Ten sam adres BLE • najpierw reset",Toast.LENGTH_LONG).show();return;
        }
        stopDarkLabTarget(3);
        light1.setModeRgb(0,0,0);light2.setModeRgb(0,0,0);
        String[] steps={"Tylko L1 • czerwony","Tylko L2 • niebieski","L1 czerwony + L2 niebieski","Zamień kolory","Ciemno"};
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Test fizycznego rozdzielenia")
            .setItems(steps,null).setNegativeButton("Zakończ",null).create();
        d.setOnDismissListener(x->{if(light1.isUserEnabled())light1.setModeRgb(0,0,0);if(light2.isUserEnabled())light2.setModeRgb(0,0,0);});
        d.show();d.getListView().setOnItemClickListener((parent,v,position,id)->{
            if(!darkLabReady(3))return;
            int[][] colors={{0x600000,0},{0,0x000060},{0x600000,0x000060},{0x000060,0x600000},{0,0}};
            int c1=colors[position][0],c2=colors[position][1];
            light1.setModeRgb(c1>>16&255,c1>>8&255,c1&255);light2.setModeRgb(c2>>16&255,c2>>8&255,c2&255);
            status.setText("TEST • "+steps[position]);
        });
    }
    @SuppressWarnings("MissingPermission")
    private void chooseVerifiedLamp(int slot){
        requestBtPermissions();
        if(!hasBtPermissions())return;
        if(adapter==null||!adapter.isEnabled()){Toast.makeText(this,"Włącz Bluetooth",Toast.LENGTH_SHORT).show();return;}
        closeLampPicker();
        BluetoothLeScanner scanner=adapter.getBluetoothLeScanner();
        if(scanner==null)return;
        final LinkedHashMap<String,Candidate> found=new LinkedHashMap<>();
        final ArrayList<Candidate> rows=new ArrayList<>();
        final ArrayList<String> labels=new ArrayList<>();
        final ArrayAdapter<String> listAdapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        TextView info=new TextView(this);info.setPadding(16,12,16,12);info.setText("Skanuję… wybierz lampę od razu po pojawieniu się. GATT sprawdzę tylko dla wybranej.");body.addView(info);
        CheckBox otherDevices=new CheckBox(this);otherDevices.setText("Pokaż też nierozpoznane BLE");body.addView(otherDevices);
        ListView list=new ListView(this);list.setAdapter(listAdapter);body.addView(list,new LinearLayout.LayoutParams(-1,(int)(280*getResources().getDisplayMetrics().density)));
        final boolean[] active={true};
        final String otherSaved=prefs.getString(slot==1?PREF_L2:PREF_L1,null);
        final BleLightController otherLamp=slot==1?light2:light1;
        Runnable refresh=()->{
            rows.clear();labels.clear();
            for(Candidate c:found.values()){
                if(LampPairing.conflicts(c.device.getAddress(),otherSaved,otherLamp.connectionAddress()))continue;
                if(LampPairing.likely(c.name,c.advertisesYnService)||otherDevices.isChecked())rows.add(c);
            }
            for(Candidate c:rows)labels.add((c.name==null||c.name.trim().isEmpty()?"BLE bez nazwy":c.name)+" • "+c.rssi+" dBm\n"+c.device.getAddress()+" • "+(c.advertisesYnService?"usługa YN360":LampPairing.likely(c.name,false)?"prawdopodobna lampa":"niezweryfikowane"));
            listAdapter.notifyDataSetChanged();
        };
        ScanCallback cb=new ScanCallback(){
            @Override public void onScanResult(int type,ScanResult result){
                runOnUiThread(()->{
                    if(!active[0])return;
                    BluetoothDevice d=result.getDevice();ScanRecord sr=result.getScanRecord();
                    String name=sr==null?null:sr.getDeviceName();
                    if(name==null)try{name=d.getName();}catch(Exception ignored){}
                    boolean adv=false;
                    if(sr!=null&&sr.getServiceUuids()!=null)for(android.os.ParcelUuid u:sr.getServiceUuids())if(BleLightController.SERVICE_UUID.equals(u.getUuid()))adv=true;
                    Candidate old=found.get(d.getAddress());
                    // Preserve row ordering during the scan to avoid a device changing under a tap.
                    if(old==null){found.put(d.getAddress(),new Candidate(d,result.getRssi(),name,adv));refresh.run();}
                    else if((old.name==null&&name!=null)||(!old.advertisesYnService&&adv)){
                        if(name!=null)old.name=name;old.advertisesYnService|=adv;refresh.run();
                    }
                });
            }
            @Override public void onScanFailed(int code){runOnUiThread(()->{if(active[0])info.setText("Błąd skanowania BLE "+code+" • otwórz ponownie.");});}
        };
        Runnable stop=()->{if(!active[0])return;active[0]=false;try{scanner.stopScan(cb);}catch(Exception ignored){}};
        stopLampScan=stop;
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Wybierz lampę "+slot).setView(body)
            .setNeutralButton("Wyczyść L"+slot,(dd,w)->forgetPairTarget(slot==1?1:2))
            .setNegativeButton("Zamknij",null).create();
        lampPicker=d;d.setOnDismissListener(dd->{stop.run();if(lampPicker==d){lampPicker=null;stopLampScan=null;}});
        otherDevices.setOnCheckedChangeListener((b,checked)->refresh.run());
        list.setOnItemClickListener((parent,v,position,id)->{
            if(position<0||position>=rows.size())return;
            Candidate c=rows.get(position);d.dismiss();
            if(LampPairing.conflicts(c.device.getAddress(),prefs.getString(slot==1?PREF_L2:PREF_L1,null),otherLamp.connectionAddress())){
                Toast.makeText(this,"Ta lampa jest już przypisana do drugiej pozycji",Toast.LENGTH_LONG).show();return;
            }
            int bit=slot==1?1:2;stopPairTarget(bit);
            BleLightController lamp=slot==1?light1:light2;
            final int epoch=++pairingEpoch[slot-1];lamp.connect(c.device);
            String address=c.device.getAddress();String name=c.name==null?"YN360":c.name;
            status.setText("Sprawdzam tylko wybraną lampę • "+shortMac(address));
            long deadline=SystemClock.uptimeMillis()+12000;
            Runnable verify=new Runnable(){public void run(){
                if(epoch!=pairingEpoch[slot-1]||isFinishing())return;
                if(lamp.isReady()&&LampPairing.same(address,lamp.connectionAddress())){
                    if(LampPairing.conflicts(address,prefs.getString(slot==1?PREF_L2:PREF_L1,null),otherLamp.connectionAddress())){lamp.disconnect();status.setText("Konflikt adresów • użyj resetu");return;}
                    prefs.edit().putString(slot==1?PREF_L1:PREF_L2,address).putString(slot==1?PREF_L1_NAME:PREF_L2_NAME,name).apply();
                    updateButtons();status.setText("L"+slot+" gotowa • "+shortMac(address));return;
                }
                if(SystemClock.uptimeMillis()>=deadline||!LampPairing.same(address,lamp.connectionAddress())){
                    lamp.disconnect();updateButtons();status.setText("Nie potwierdzono usługi YN360 • wybierz ponownie");return;
                }
                ui.postDelayed(this,250);
            }};ui.postDelayed(verify,250);
        });
        d.show();status.setText("Skanowanie BLE • wyniki na żywo");
        try{scanner.startScan(cb);}catch(Exception e){info.setText("Nie można rozpocząć skanu");stop.run();}
        ui.postDelayed(()->{if(active[0]){stop.run();info.setText("Skan zakończony. Możesz wybrać urządzenie lub pokazać nierozpoznane BLE.");}},12000);
    }

    private void identify(BleLightController light, String label){
        if(!light.isReady()){Toast.makeText(this,label+" nie jest połączona",Toast.LENGTH_SHORT).show();return;}
        if(!light.isUserEnabled()){status.setText("Najpierw naciśnij Włącz, aby wykonać test");return;}
        stopDarkLabTarget(light==light1?1:2);
        lampEffects.start(LampEffects.Kind.IDENTIFY,light==light1?1:2,220,45,255,255,255);
        status.setText(label+" miga 3×");
    }

    // Live controls: throttle BLE writes to avoid flooding GATT queues.
    private void queueLiveRgb(int mask,int r,int g,int b) {
        if(palettePending!=null) ui.removeCallbacks(palettePending);
        stageRgb(mask);
        int allowed=enabledMask(mask);
        if(allowed==0){
            palettePending=null;
            status.setText("Kolor zapisany w podglądzie • naciśnij Włącz");
            return;
        }
        final int rr=r,gg=g,bb=b,mm=allowed;
        long delay=Math.max(0,85-(android.os.SystemClock.uptimeMillis()-lastLiveSend));
        palettePending=()->{
            palettePending=null;
            lastLiveSend=android.os.SystemClock.uptimeMillis();
            applyRgbToMask(mm,rr,gg,bb);
        };
        ui.postDelayed(palettePending,delay);
    }

    private void setupManualSliders(){
        SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean fromUser){
                if(!fromUser || slidersFromPalette) return;
                stopFx(false);
                final int mask=selectedMask();
                if(s==red || s==green || s==blue) {
                    manualMode=1;
                    paletteR=red.getProgress(); paletteG=green.getProgress(); paletteB=blue.getProgress();
                    updatePreview(paletteR,paletteG,paletteB);
                    queueLiveRgb(mask,paletteR,paletteG,paletteB);
                } else if(s==brightness) {
                    if(manualMode==1) queueLiveRgb(mask,red.getProgress(),green.getProgress(),blue.getProgress());
                    else { stageWhite(mask);applyWhiteToMask(mask); }
                } else if(s==brightnessCct || s==whiteTemp){
                    manualMode=0;
                    stageWhite(mask);
                    applyWhiteToMask(mask);
                }
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        };
        brightness.setOnSeekBarChangeListener(listener);
        brightnessCct.setOnSeekBarChangeListener(listener);
        whiteTemp.setOnSeekBarChangeListener(listener);
        red.setOnSeekBarChangeListener(listener);
        green.setOnSeekBarChangeListener(listener);
        blue.setOnSeekBarChangeListener(listener);
    }

    private void setupColorPalette(){
        updatePreview(paletteR,paletteG,paletteB);
        colorPalette.setOnColorChangedListener((r,g,b)->{
            if(lampEffects.hasActive(selectedMask())) stopFx(false);
            manualMode=1;
            paletteR=r; paletteG=g; paletteB=b;
            slidersFromPalette=true;
            red.setProgress(r); green.setProgress(g); blue.setProgress(b);
            slidersFromPalette=false;
            updatePreview(r,g,b);
            queueLiveRgb(selectedMask(),r,g,b);
        });
    }


    private void setupTabs() {
        findViewById(R.id.tabRgb).setOnClickListener(v->applySelectedMode(0));
        findViewById(R.id.tabWhite).setOnClickListener(v->applySelectedMode(1));
        findViewById(R.id.tabFx).setOnClickListener(v->showTab(2));
        showTab(0);  // Display only during initial UI setup, no BLE writes yet.
    }

    private void setupDiagnostics2() {
        String[] channels={"CH1","CH2","CH3","CH4","CH5","CH6","CH7","CH8"};
        ArrayAdapter<String> channelAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,channels);
        channelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cctChannel2.setAdapter(channelAdapter);
        int savedChannel=prefs.getInt("cct_channel_2",1);
        cctChannel2.setSelection(Math.max(0,Math.min(7,savedChannel-1)));
        cctChannel2.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                int channel=position+1;
                light2.setWhiteChannel(channel);
                prefs.edit().putInt("cct_channel_2",channel).apply();
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        findViewById(R.id.testCctChannel2).setOnClickListener(v->{
            int channel=cctChannel2.getSelectedItemPosition()+1;
            light2.setWhiteChannel(channel);
            runLamp2Test("CCT LAMPA 2 • CH"+channel,()->light2.setModeWhite(70,70));
        });

        diagUseAck2.setChecked(prefs.getBoolean("lamp2_prefer_ack",false));
        light2.setPreferResponse(diagUseAck2.isChecked());
        diagUseAck2.setOnCheckedChangeListener((button,enabled)->{
            prefs.edit().putBoolean("lamp2_prefer_ack",enabled).apply();
            light2.setPreferResponse(enabled);
            diagLast2=enabled?"Tryb testowy: WRITE z ACK, o ile obsługiwany":"Automatyczny tryb GATT";
            showDiag2();
        });
        findViewById(R.id.diagIdentify1).setOnClickListener(v->{
            if(!light1.isReady()){Toast.makeText(this,"Lampa 1 niepołączona",Toast.LENGTH_SHORT).show();return;}
            identify(light1,"Lampa 1");
        });
        findViewById(R.id.diagIdentify2).setOnClickListener(v->{
            if(!light2.isReady()){Toast.makeText(this,"Lampa 2 niepołączona",Toast.LENGTH_SHORT).show();return;}
            identify(light2,"Lampa 2");
            diagLast2="Identyfikacja fizyczna Lampy 2 — sprawdź, która lampa miga";
            showDiag2();
        });
        findViewById(R.id.diagRgb2).setOnClickListener(v->runLamp2Test("RGB CZERWONY",()->light2.setModeRgb(255,0,0)));
        findViewById(R.id.diagWhite2).setOnClickListener(v->runLamp2Test("NATYWNE CCT • CH"+light2.getWhiteChannel(),()->light2.setModeWhite(50,50)));
        findViewById(R.id.diagFallback2).setOnClickListener(v->runLamp2Test("BIEL PRZEZ RGB",()->light2.setModeRgb(255,220,180)));
        findViewById(R.id.diagReconnect2).setOnClickListener(v->{
            String addr=prefs.getString(PREF_L2,null);
            if(addr==null || adapter==null || !adapter.isEnabled() || !hasBtPermissions()) {
                diagLast2="Nie można połączyć — brak zapisanej Lampy 2 lub pozwolenia Bluetooth";
                showDiag2();
                return;
            }
            lampEffects.stop(2);
            light2.disconnect();
            diagLast2="Ponowne łączenie Lampy 2…";
            showDiag2();
            ui.postDelayed(()->{
                try{light2.connect(adapter.getRemoteDevice(addr));}
                catch(Exception error){diagLast2="Błąd ponownego łączenia: "+error.getClass().getSimpleName();showDiag2();}
            },500);
        });
        findViewById(R.id.diagCopy2).setOnClickListener(v->{
            String report="YN360 Control v1.3 • Lampa 2\n"+diagLast2+"\n"+light2.debugSnapshot();
            android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("YN360 diagnostyka L2",report));
            Toast.makeText(this,"Skopiowano diagnostykę Lampy 2",Toast.LENGTH_SHORT).show();
        });
        showDiag2();
    }
    private void runLamp2Test(String name,Runnable command) {
        lampEffects.stop(2);
        if(!light2.isReady()){
            diagLast2=name+": brak aktywnego połączenia BLE. Użyj Połącz ponownie.";
            showDiag2();return;
        }
        if(!light2.isUserEnabled()){
            diagLast2=name+": najpierw naciśnij Włącz dla Lampy 2";
            showDiag2();return;
        }
        command.run();
        diagLast2=name+": żądanie wysłane do kolejki Lampy 2 (sprawdź reakcję)";
        showDiag2();
        ui.postDelayed(this::showDiag2,1200);
    }
    private void showDiag2(){
        if(diagResults2==null || light2==null)return;
        diagResults2.setText(diagLast2+"\n"+light2.debugSnapshot());
    }

    private void setupCctFallback() {
        cctRgbFallback2.setChecked(prefs.getBoolean("cct_rgb_fallback_2",false));
        cctRgbFallback2.setOnCheckedChangeListener((button,checked)->{
            prefs.edit().putBoolean("cct_rgb_fallback_2",checked).apply();
            if(activeTab==1 && light2!=null && light2.isUserEnabled()) applySelectedMode(1);
        });
    }
    private void applySelectedMode(int mode) {
        showTab(mode);
        stopFx(false);
        int mask=selectedMask();
        manualMode=mode==1?0:1;
        if(mode==1)stageWhite(mask);else stageRgb(mask);
        int allowed=enabledMask(mask);
        if(allowed==0){
            status.setText((mode==1?"Biel":"Kolor")+" zapisany w podglądzie • naciśnij Włącz");
            return;
        }
        if(mode==1) applyWhiteToMask(allowed,true);
        else forMask(allowed,l->l.setModeRgb(scaled(red.getProgress()),scaled(green.getProgress()),scaled(blue.getProgress())));
        status.setText((mode==1?"CCT":"RGB")+" • "+targetLabel(allowed));
    }
    private void showTab(int selected) {
        activeTab=selected;
        findViewById(R.id.rgbSection).setVisibility(selected==0?View.VISIBLE:View.GONE);
        findViewById(R.id.whiteSection).setVisibility(selected==1?View.VISIBLE:View.GONE);
        findViewById(R.id.fxSection).setVisibility(selected==2?View.VISIBLE:View.GONE);
        int active=android.graphics.Color.parseColor("#7742D9");
        int inactive=android.graphics.Color.parseColor("#252F46");
        int[] ids={R.id.tabRgb,R.id.tabWhite,R.id.tabFx};
        for(int i=0;i<3;i++) {
            ((Button)findViewById(ids[i])).setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(i==selected?active:inactive));
        }
    }
    private void setupQuickColors() {
        int[] ids={R.id.quickRed,R.id.quickOrange,R.id.quickYellow,R.id.quickGreen,R.id.quickCyan,R.id.quickBlue,R.id.quickPink};
        int[][] colors={{255,20,40},{255,125,8},{255,225,20},{20,235,70},{0,225,250},{25,75,255},{255,0,180}};
        for(int i=0;i<ids.length;i++) {
            final int index=i;
            findViewById(ids[i]).setOnClickListener(v->selectQuickColor(colors[index]));
        }
    }
    private void selectQuickColor(int[] c) {
        stopFx(false);
        manualMode=1;
        slidersFromPalette=true;
        red.setProgress(c[0]); green.setProgress(c[1]); blue.setProgress(c[2]);
        slidersFromPalette=false;
        paletteR=c[0]; paletteG=c[1]; paletteB=c[2];
        colorPalette.setColor(c[0],c[1],c[2]);
        updatePreview(c[0],c[1],c[2]);
        queueLiveRgb(selectedMask(),c[0],c[1],c[2]);
    }

    private void updatePreview(int r,int g,int b){
        colorPalette.setColor(r,g,b);
        colorPreview.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.rgb(r,g,b)));
        if(colorValue!=null) colorValue.setText(String.format(java.util.Locale.US,"#%02X%02X%02X • RGB %d, %d, %d",r,g,b,r,g,b));
    }

    /** Switching the target never sends a light command or interrupts the other lamp. */
    private void selectTarget(int mask){
        selectedTargetMask=mask==2?2:mask==3?3:1;
        prefs.edit().putInt("target_mask",selectedTargetMask).apply();
        int active=android.graphics.Color.parseColor("#7545D6");
        int normal=android.graphics.Color.parseColor("#222D47");
        Button[] tabs={target1,target2,targetBoth};
        for(int i=0;i<tabs.length;i++){
            boolean chosen=(i==0&&selectedTargetMask==1)
                ||(i==1&&selectedTargetMask==2)||(i==2&&selectedTargetMask==3);
            tabs[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(chosen?active:normal));
            tabs[i].setTextColor(android.graphics.Color.parseColor(chosen?"#FFFFFF":"#B8C5E0"));
            tabs[i].setSelected(chosen);
        }
        refreshTargetLabel();
        if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
        status.setText("Sterowanie: "+targetLabel(selectedTargetMask)+" • bez zmiany ustawień lamp");
    }

    private interface Action { void run(BleLightController l); }

    private int selectedMask(){ return selectedTargetMask; }

    private void forMask(int mask, Action a){
        if((mask&1)!=0 && light1.isReady()) a.run(light1);
        if((mask&2)!=0 && light2.isReady()) a.run(light2);
    }

    private void cancelForMask(int mask){
        if((mask&1)!=0) light1.cancelPending();
        if((mask&2)!=0) light2.cancelPending();
    }

    private int scaled(int v){ return Math.max(0,Math.min(255, v*brightness.getProgress()/255)); }
    private int enabledMask(int mask){
        return ((mask&1)!=0&&light1.isReady()&&light1.isUserEnabled()?1:0)
            |((mask&2)!=0&&light2.isReady()&&light2.isUserEnabled()?2:0);
    }
    private void stageRgb(int mask){
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
            draftMode[i]=DRAFT_RGB;
            draftRgb[i][0]=scaled(red.getProgress());
            draftRgb[i][1]=scaled(green.getProgress());
            draftRgb[i][2]=scaled(blue.getProgress());
        }
    }
    private void stageWhite(int mask){
        int temp=whiteTemp.getProgress(),brightnessValue=brightnessCct.getProgress();
        int value99=Math.max(0,brightnessValue*99/255);
        int cool=value99*temp/255,warm=value99*(255-temp)/255;
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
            draftMode[i]=DRAFT_CCT;
            draftCct[i][0]=cool;draftCct[i][1]=warm;
            draftCct[i][2]=temp;draftCct[i][3]=brightnessValue;
        }
    }
    private void applyPowerOn(int index){
        BleLightController lamp=index==0?light1:light2;
        if(!lamp.isReady())return;
        lamp.setUserEnabled(true);
        if(draftMode[index]==DRAFT_RGB){
            lamp.setModeRgb(draftRgb[index][0],draftRgb[index][1],draftRgb[index][2]);
        }else if(draftMode[index]==DRAFT_CCT){
            if(index==1&&cctRgbFallback2!=null&&cctRgbFallback2.isChecked()){
                float fraction=draftCct[index][2]/255f,level=draftCct[index][3]/255f;
                lamp.setModeRgb(Math.round((255-28*fraction)*level),
                    Math.round((149+90*fraction)*level),
                    Math.round((80+175*fraction)*level));
            }else lamp.setModeWhite(draftCct[index][0],draftCct[index][1]);
        }else lamp.turnOn();
    }
    private void applyRgb(int r,int g,int b){ applyRgbToMask(selectedMask(),r,g,b); }
    private void applyRgbToMask(int mask,int r,int g,int b){ forMask(enabledMask(mask),l->l.rgb(scaled(r),scaled(g),scaled(b))); }
    private void applyWhite(){ applyWhiteToMask(selectedMask()); }
    private void applyWhiteToMask(int mask){ applyWhiteToMask(mask,false); }
    private void applyWhiteToMask(int mask,boolean priority){
        mask=enabledMask(mask);
        final int temp=whiteTemp.getProgress();
        final int b99=Math.max(0,brightnessCct.getProgress()*99/255);
        final int cool=b99*temp/255;
        final int warm=b99*(255-temp)/255;
        if((mask&1)!=0 && light1.isReady()) { if(priority)light1.setModeWhite(cool,warm); else light1.white(cool,warm); }
        if((mask&2)!=0 && light2.isReady()){
            if(cctRgbFallback2!=null && cctRgbFallback2.isChecked()){
                // Compatibility option for a lamp that accepts RGB but ignores native white packets.
                // Approximate cool/warm appearance using the RGB LEDs (not true high-CRI CCT).
                float fraction=temp/255f;
                int r=Math.round((255-28*fraction)*brightnessCct.getProgress()/255f);
                int g=Math.round((149+90*fraction)*brightnessCct.getProgress()/255f);
                int b=Math.round((80+175*fraction)*brightnessCct.getProgress()/255f);
                if(priority)light2.setModeRgb(r,g,b);else light2.rgb(r,g,b);
            } else {if(priority)light2.setModeWhite(cool,warm);else light2.white(cool,warm);}
        }
    }


    private void stopFx(boolean announce) {
        if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
        lampEffects.stop(selectedMask());
        if(!lightingSession.hasRunningScenes()){
            try{stopService(new Intent(this,EffectsForegroundService.class));}catch(Exception ignored){}
        }
        stopMusicForMask(selectedMask());
        if(announce) status.setText("Zatrzymano • "+targetLabel(selectedMask()));
    }
    private boolean ensureEffectsForeground(){
        if(!lightingSession.hasRunningScenes())return false;
        Intent intent=new Intent(this,EffectsForegroundService.class);
        intent.setAction(EffectsForegroundService.ACTION_KEEP);
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);else startService(intent);
            return true;
        }catch(Exception failure){
            lampEffects.stop(3);
            status.setText("Usługa efektów w tle niedostępna: "+failure.getClass().getSimpleName());
            Toast.makeText(this,"Nie można uruchomić efektu w tle",Toast.LENGTH_LONG).show();
            return false;
        }
    }
    private void startScene(LampEffects.Kind kind,String name) {
        if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
        int mask=selectedMask();
        int allowed=enabledMask(mask);
        if(allowed==0){status.setText("Najpierw naciśnij Włącz • scena nie uruchomiona");return;}
        stopMusicForMask(allowed);
        int actual=lampEffects.start(kind,allowed,brightness.getProgress(),fxSpeed.getProgress(),red.getProgress(),green.getProgress(),blue.getProgress());
        if(actual==0){status.setText("Połącz wybraną lampę przez Bluetooth");Toast.makeText(this,"Brak połączenia",Toast.LENGTH_SHORT).show();}
        else if(ensureEffectsForeground()){
            status.setText(name+" • "+targetLabel(actual)+" • działa w tle");
            if(djStatus!=null)
                djStatus.setText(lampEffects.getDjStatus(selectedMask()));
            rememberFavorite("FX:"+kind.name(),name);
        }
    }
    /** Tempo works even when both lamps are off; no Bluetooth write until an effect is started. */
    private void setupBpmControls(){
        bpmSlider=findViewById(R.id.bpmSlider);
        bpmInput=findViewById(R.id.bpmInput);
        bpmValue=findViewById(R.id.bpmValue);
        tapBpmResult=findViewById(R.id.tapBpmResult);
        djStatus=findViewById(R.id.djStatus);
        djBpmValue=findViewById(R.id.djBpmValue);
        djBpmValue.setOnClickListener(v->showFxCategory(3));
        selectedBpm=Math.max(40,Math.min(200,prefs.getInt("custom_bpm",125)));
        lampEffects.setMusicBpm(selectedBpm);
        bpmSlider.setProgress(selectedBpm-40);
        bpmInput.setText(String.valueOf(selectedBpm));
        bpmValue.setText(selectedBpm+" BPM");
        djBpmValue.setText("🎵 "+selectedBpm+" BPM • zmień");
        bpmSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int p,boolean fromUser){
                if(fromUser)setSelectedBpm(p+40);
            }
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
        });
        findViewById(R.id.bpmApplyBtn).setOnClickListener(v->applyBpmFromInput());
        bpmInput.setOnEditorActionListener((text,action,event)->{
            applyBpmFromInput();
            return true;
        });
        findViewById(R.id.bpmMinusBtn).setOnClickListener(v->setSelectedBpm(selectedBpm-1));
        findViewById(R.id.bpmPlusBtn).setOnClickListener(v->setSelectedBpm(selectedBpm+1));
        findViewById(R.id.tapTempoBtn).setOnClickListener(v->tapTempo());
        findViewById(R.id.tapResetBtn).setOnClickListener(v->{
            recentTaps.clear();
            tapBpmResult.setText("Gotowe • 4 stuknięcia do wstępnego BPM, następne synchronizują");
        });
    }

    private void setSelectedBpm(int bpm){
        selectedBpm=Math.max(40,Math.min(200,bpm));
        lampEffects.setMusicBpm(selectedBpm);
        bpmValue.setText(selectedBpm+" BPM");
        if(djBpmValue!=null)djBpmValue.setText("🎵 "+selectedBpm+" BPM • zmień");
        if(bpmSlider.getProgress()!=selectedBpm-40)
            bpmSlider.setProgress(selectedBpm-40);
        String desired=String.valueOf(selectedBpm);
        if(!bpmInput.getText().toString().equals(desired))
            bpmInput.setText(desired);
        prefs.edit().putInt("custom_bpm",selectedBpm).apply();
    }

    private void applyBpmFromInput(){
        try{
            String raw=bpmInput.getText().toString().trim();
            if(raw.length()==0)throw new NumberFormatException();
            int entered=Integer.parseInt(raw);
            if(entered<40||entered>200){
                tapBpmResult.setText("Wpisz BPM z zakresu 40–200");
                return;
            }
            setSelectedBpm(entered);
            tapBpmResult.setText("Ustawiono "+selectedBpm+" BPM • aktywne efekty dopasowane");
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(bpmInput.getWindowToken(),0);
            bpmInput.clearFocus();
        }catch(NumberFormatException invalid){
            tapBpmResult.setText("Podaj liczbę od 40 do 200 BPM");
        }
    }

    /** Early lock after four taps, then continuous BPM refinement on further taps.
     * Uses a rolling 12-tap window with median-based outlier rejection.
     * Every valid additional tap also rephases active music/DJ effects on that beat.
     */
    private void tapTempo(){
        long now=SystemClock.elapsedRealtime();
        if(!recentTaps.isEmpty()){
            long gap=now-recentTaps.peekLast();
            if(gap>2300L)recentTaps.clear();
            else if(gap<225L)return;
        }
        recentTaps.addLast(now);
        while(recentTaps.size()>TAP_HISTORY)recentTaps.removeFirst();
        int count=recentTaps.size();
        if(count<TAP_START){
            tapBpmResult.setText("TAP • "+count+"/"+TAP_START+
                " uderzenia do odczytu • stukaj w takt");
            return;
        }
        long[] gaps=new long[count-1];
        long prev=-1;
        int n=0;
        for(long stamp:recentTaps){
            if(prev>=0)gaps[n++]=stamp-prev;
            prev=stamp;
        }
        long[] sorted=gaps.clone();
        java.util.Arrays.sort(sorted);
        double median=n%2==0?(sorted[n/2-1]+sorted[n/2])/2d:sorted[n/2];
        double tolerance=Math.max(65d,median*.20d);
        double sum=0d,sumSquare=0d;
        int accepted=0;
        for(long gap:gaps){
            if(Math.abs(gap-median)>tolerance)continue;
            sum+=gap;
            sumSquare+=((double)gap)*gap;
            accepted++;
        }
        int needed=Math.max(2,n>=7?n-2:n-1);
        if(accepted<needed){
            tapBpmResult.setText("TAP • nierówne odstępy • stukaj dalej w rytm");
            return;
        }
        double avg=sum/accepted;
        double jitter=Math.sqrt(Math.max(0d,sumSquare/accepted-avg*avg))/avg;
        if(jitter>(n<=4?.18d:.15d)){
            tapBpmResult.setText("TAP • duże różnice między uderzeniami • popraw rytm");
            return;
        }
        int measured=(int)Math.round(60000d/avg);
        if(measured<40||measured>200){
            tapBpmResult.setText("Wystukano około "+measured+
                " BPM • poza skalą 40–200");
            return;
        }
        // Keep the detected BPM stable when the finger adds a few milliseconds
        // of latency; allow intentional large tempo changes without locking it.
        int target=measured;
        if(count>=6 && Math.abs(measured-selectedBpm)<=4)
            target=(int)Math.round(selectedBpm*.60d+measured*.40d);
        setSelectedBpm(target);
        boolean aligned=lampEffects.syncMusic(3);
        String certainty=count<6?"wstępne":count<9?"doprecyzowane":"stabilne";
        tapBpmResult.setText("TAP: "+target+" BPM • "+certainty+
            " • "+count+" stuknięć • "+(aligned?"SYNC aktywnych scen":"gotowe do gry"));
    }

    /** Eight compact tabs; BPM controls stay above them at all times. */
    private static final int[] FX_HEADERS={
        R.id.catDjHeader,R.id.catLiveHeader,R.id.catFavHeader,R.id.catBpmHeader,
        R.id.catGamingHeader,R.id.catAmbientHeader,R.id.catDualHeader,
        R.id.catFlashHeader
    };
    private static final int[] FX_BODIES={
        R.id.catDjBody,R.id.catLiveBody,R.id.catFavBody,R.id.catBpmBody,
        R.id.catGamingBody,R.id.catAmbientBody,R.id.catDualBody,
        R.id.catFlashBody
    };
    private void setupFxCategories(){
        int chosen=prefs.getInt("fx_tab_114",0);
        if(chosen<0||chosen>=FX_HEADERS.length)chosen=0;
        showFxCategory(chosen);
        for(int i=0;i<FX_HEADERS.length;i++){
            final int index=i;
            findViewById(FX_HEADERS[i]).setOnClickListener(v->showFxCategory(index));
        }
    }
    private void showFxCategory(int chosen){
        for(int i=0;i<FX_BODIES.length;i++){
            boolean active=i==chosen;
            findViewById(FX_BODIES[i]).setVisibility(active?View.VISIBLE:View.GONE);
            ((Button)findViewById(FX_HEADERS[i])).setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor(active?"#6650AD":"#242F48")));
            ((Button)findViewById(FX_HEADERS[i])).setTextColor(
                android.graphics.Color.parseColor(active?"#FFFFFF":"#B9C3DD"));
        }
        prefs.edit().putInt("fx_tab_114",chosen).apply();
        if(chosen==2 && favoritesList!=null)renderFavorites();
    }

    /** Two separate live channels. Auto LIVE affects only the spinner's lamp. */
    private void setupDjMixer(){
        djLamp1Mode=findViewById(R.id.djLamp1Mode);
        djLamp2Mode=findViewById(R.id.djLamp2Mode);
        mixStatus=findViewById(R.id.djMixStatus);
        djMixStatusL1=findViewById(R.id.djMixStatusL1);
        djMixStatusL2=findViewById(R.id.djMixStatusL2);
        djAutoApply=findViewById(R.id.djAutoApply);
        djAutoApply.setChecked(prefs.getBoolean("dj_auto_apply",true));
        djAutoApply.setOnCheckedChangeListener((button,enabled)->
            prefs.edit().putBoolean("dj_auto_apply",enabled).apply());
        ArrayAdapter<String> adapter1=new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item,MIX_LABELS);
        adapter1.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        ArrayAdapter<String> adapter2=new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item,MIX_LABELS);
        adapter2.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        djLamp1Mode.setAdapter(adapter1);djLamp2Mode.setAdapter(adapter2);
        djLamp1Mode.setSelection(Math.max(0,Math.min(MIX_KINDS.length-1,
            prefs.getInt("dj_mix_l1",1))));
        djLamp2Mode.setSelection(Math.max(0,Math.min(MIX_KINDS.length-1,
            prefs.getInt("dj_mix_l2",11))));
        for(int i=0;i<2;i++){
            final int bit=1<<i;
            Spinner spinner=i==0?djLamp1Mode:djLamp2Mode;
            spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
                @Override public void onItemSelected(android.widget.AdapterView<?> parent,
                                                        View view,int position,long id){
                    prefs.edit().putInt(bit==1?"dj_mix_l1":"dj_mix_l2",position).apply();
                    if(mixerCallbacksReady && !mixerBatchChange &&
                       SystemClock.elapsedRealtime()>mixerIgnoreChangesUntil &&
                       djAutoApply.isChecked())
                        applyDjMixToMask(bit,false);
                }
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
            });
        }
        // Ignore initial Spinner callbacks, which are not user actions.
        ui.postDelayed(()->mixerCallbacksReady=true,350);
        findViewById(R.id.djMixStartBtn).setOnClickListener(v->applyDjMix());
        findViewById(R.id.djMixStart1Btn).setOnClickListener(v->applyDjMixToMask(1,true));
        findViewById(R.id.djMixStart2Btn).setOnClickListener(v->applyDjMixToMask(2,true));
        findViewById(R.id.djMixStop1Btn).setOnClickListener(v->stopDjLamp(1));
        findViewById(R.id.djMixStop2Btn).setOnClickListener(v->stopDjLamp(2));
        findViewById(R.id.djMixSwapBtn).setOnClickListener(v->quickDjMix(
            djLamp2Mode.getSelectedItemPosition(),djLamp1Mode.getSelectedItemPosition()));
        findViewById(R.id.djMixColorStrobeBtn).setOnClickListener(v->quickDjMix(1,11));
        findViewById(R.id.djMixStrobeColorBtn).setOnClickListener(v->quickDjMix(11,1));
        findViewById(R.id.djMixGrooveSnapBtn).setOnClickListener(v->quickDjMix(3,11));
        refreshDjMixStatus();
    }
    private void quickDjMix(int first,int second){
        mixerBatchChange=true;
        mixerIgnoreChangesUntil=SystemClock.elapsedRealtime()+600L;
        djLamp1Mode.setSelection(first);
        djLamp2Mode.setSelection(second);
        mixerBatchChange=false;
        applyDjMix();
    }
    private void stopDjLamp(int mask){
        lampEffects.stop(mask);
        stopMusicForMask(mask);
        if(!lightingSession.hasRunningScenes()){
            try{stopService(new Intent(this,EffectsForegroundService.class));}
            catch(Exception ignored){}
        }
        refreshDjMixStatus();
        if(status!=null)status.setText("Zatrzymano efekt • "+targetLabel(mask)+
            " (bez gaszenia lampy)");
    }
    private int applyDjMixToMask(int bit,boolean restart){
        int index=(bit==1?djLamp1Mode:djLamp2Mode).getSelectedItemPosition();
        if(index<0||index>=MIX_KINDS.length)return 0;
        prefs.edit().putInt(bit==1?"dj_mix_l1":"dj_mix_l2",index).apply();
        if((enabledMask(bit)&bit)==0){
            if(mixStatus!=null)mixStatus.setText(
                "Włącz ręcznie "+targetLabel(bit)+" i połącz ją z Bluetooth");
            refreshDjMixStatus();
            return 0;
        }
        LampEffects.Kind chosen=MIX_KINDS[index];
        if(chosen==null){stopDjLamp(bit);return bit;}
        if(!restart && lampEffects.getActiveKind(bit==1?0:1)==chosen &&
           lightingSession.music.getMode(bit==1?0:1)==-1){
            refreshDjMixStatus();return bit;
        }
        stopMusicForMask(bit);
        int launched=lampEffects.start(chosen,bit,
            brightness.getProgress(),fxSpeed.getProgress(),
            red.getProgress(),green.getProgress(),blue.getProgress());
        if(launched!=0){
            ensureEffectsForeground();
            rememberFavorite("FX:"+chosen.name(),MIX_LABELS[index]);
        }
        refreshDjMixStatus();
        return launched;
    }
    private void applyDjMix(){
        int first=applyDjMixToMask(1,true),second=applyDjMixToMask(2,true);
        if(first!=0 && second!=0){
            String key="MIX:"+djLamp1Mode.getSelectedItemPosition()+":"+
                djLamp2Mode.getSelectedItemPosition();
            rememberFavorite(key,"L1 "+djLamp1Mode.getSelectedItem()+
                " • L2 "+djLamp2Mode.getSelectedItem());
        }
        refreshDjMixStatus();
    }
    private String lampLiveStatus(int i){
        BleLightController lamp=i==0?light1:light2;
        if(!lamp.isReady())return "Brak połączenia Bluetooth";
        if(!lamp.isUserEnabled())return "Ręcznie naciśnij WŁĄCZ";
        int live=lightingSession.music.getMode(i);
        if(live>=0)return "🎙 MUSIC LIVE • tryb "+(live+1);
        LampEffects.Kind k=lampEffects.getActiveKind(i);
        return k==null?"Brak aktywnej animacji":
            "▶ "+k.name().replace('_',' ');
    }
    private void refreshDjMixStatus(){
        if(mixStatus==null||djMixStatusL1==null||djMixStatusL2==null)return;
        String left=lampLiveStatus(0),right=lampLiveStatus(1);
        djMixStatusL1.setText(left);djMixStatusL2.setText(right);
        mixStatus.setText("L1: "+left+"   |   L2: "+right);
    }

    /** Persist only safe enum keys and simple preset parameters. No audio, BLE
     * addresses, lamp power states or microphone permissions are saved in favorites.
     */
    private void setupFavorites(){
        favoriteSaveBtn=findViewById(R.id.favoriteSaveBtn);
        favoritesList=findViewById(R.id.favoritesList);
        String stored=prefs.getString("favorite_keys_v114","");
        if(stored!=null&&!stored.isEmpty()){
            for(String key:stored.split(","))if(isValidFavorite(key))favorites.add(key);
        }
        favoriteSaveBtn.setOnClickListener(v->{
            if(lastFavoriteKey==null){
                Toast.makeText(this,"Najpierw uruchom efekt, który chcesz zapisać",
                    Toast.LENGTH_SHORT).show();
                return;
            }
            if(favorites.contains(lastFavoriteKey))favorites.remove(lastFavoriteKey);
            else favorites.add(lastFavoriteKey);
            persistFavorites();
            renderFavorites();
            updateFavoriteButton();
        });
        updateFavoriteButton();
        renderFavorites();
    }
    private boolean isValidFavorite(String key){
        if(key==null)return false;
        if(key.startsWith("ROOM:")){
            try{int n=Integer.parseInt(key.substring(5));return n>=0&&n<ROOM_RGB.length;}
            catch(NumberFormatException e){return false;}
        }
        if(key.startsWith("FX:")){
            try{return LampEffects.Kind.valueOf(key.substring(3))!=LampEffects.Kind.STUDIO_PROGRAM;}
            catch(IllegalArgumentException e){return false;}
        }
        if(key.startsWith("LIVE:")){
            try{
                int i=Integer.parseInt(key.substring(5));
                return i>=0&&i<LIVE_NAMES.length;
            }catch(NumberFormatException e){return false;}
        }
        if(key.startsWith("MIX:")){
            String[] parts=key.split(":");
            try{
                return parts.length==3 &&
                    Integer.parseInt(parts[1])>=0 &&
                    Integer.parseInt(parts[1])<MIX_KINDS.length &&
                    Integer.parseInt(parts[2])>=0 &&
                    Integer.parseInt(parts[2])<MIX_KINDS.length;
            }catch(NumberFormatException e){return false;}
        }
        return false;
    }
    private String favoriteTitle(String key){
        if(key.startsWith("ROOM:"))return "☾ "+ROOM_NAMES[Integer.parseInt(key.substring(5))];
        if(key.startsWith("FX:"))return key.substring(3).replace('_',' ');
        if(key.startsWith("LIVE:")){
            int index=Integer.parseInt(key.substring(5));
            return "🎙 "+LIVE_NAMES[index];
        }
        if(key.startsWith("MIX:")){
            String[] p=key.split(":");
            return "L1 "+MIX_LABELS[Integer.parseInt(p[1])]+
                " / L2 "+MIX_LABELS[Integer.parseInt(p[2])];
        }
        return "Nieznany efekt";
    }
    private void persistFavorites(){
        prefs.edit().putString("favorite_keys_v114",
            android.text.TextUtils.join(",",favorites)).apply();
    }
    private void rememberFavorite(String key,String label){
        if(!isValidFavorite(key))return;
        lastFavoriteKey=key;
        lastFavoriteName=label;
        updateFavoriteButton();
    }
    private void updateFavoriteButton(){
        if(favoriteSaveBtn==null)return;
        boolean has=lastFavoriteKey!=null;
        favoriteSaveBtn.setEnabled(has);
        if(!has){
            favoriteSaveBtn.setText("☆ Uruchom efekt, aby dodać go do Ulubionych");
            return;
        }
        String title=lastFavoriteName==null?favoriteTitle(lastFavoriteKey):lastFavoriteName;
        if(title.length()>38)title=title.substring(0,37)+"…";
        favoriteSaveBtn.setText(
            (favorites.contains(lastFavoriteKey)?"★ Usuń z Ulubionych: ":"☆ Dodaj do Ulubionych: ")+title);
    }
    private void playFavorite(String key){
        if(!isValidFavorite(key))return;
        if(key.startsWith("ROOM:")){
            applyRoomPreset(Integer.parseInt(key.substring(5)));
        }else if(key.startsWith("FX:")){
            LampEffects.Kind kind=LampEffects.Kind.valueOf(key.substring(3));
            startScene(kind,favoriteTitle(key));
        }else if(key.startsWith("LIVE:")){
            requestMusicLive(Integer.parseInt(key.substring(5)));
        }else if(key.startsWith("MIX:")){
            String[] p=key.split(":");
            quickDjMix(Integer.parseInt(p[1]),Integer.parseInt(p[2]));
        }
    }
    private void renderFavorites(){
        if(favoritesList==null)return;
        favoritesList.removeAllViews();
        int dp=(int)(getResources().getDisplayMetrics().density*46f);
        if(favorites.isEmpty()){
            TextView empty=new TextView(this);
            empty.setText("Brak zapisanych efektów. Uruchom scenę i naciśnij ☆.");
            empty.setTextSize(13f);
            empty.setTextColor(android.graphics.Color.parseColor("#B8C6DD"));
            empty.setPadding(8,12,8,12);
            favoritesList.addView(empty);
            return;
        }
        for(String key:new ArrayList<>(favorites)){
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button play=new Button(this);
            play.setAllCaps(false);
            play.setText("▶ "+favoriteTitle(key));
            play.setTextSize(12f);
            play.setSingleLine(false);
            play.setTextColor(android.graphics.Color.WHITE);
            play.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor("#39536C")));
            row.addView(play,new LinearLayout.LayoutParams(0,dp,1f));
            Button remove=new Button(this);
            remove.setText("✕");
            remove.setAllCaps(false);
            remove.setTextColor(android.graphics.Color.WHITE);
            remove.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor("#5E394E")));
            row.addView(remove,new LinearLayout.LayoutParams(
                (int)(55*getResources().getDisplayMetrics().density),dp));
            play.setOnClickListener(v->playFavorite(key));
            remove.setOnClickListener(v->{
                favorites.remove(key);
                persistFavorites();renderFavorites();updateFavoriteButton();
            });
            favoritesList.addView(row);
        }
    }

    private void stopMusicForMask(int mask){
        lightingSession.music.stop(mask);
        if(!lightingSession.music.isActive()){
            try{stopService(new Intent(this,MusicSyncService.class));}catch(Exception ignored){}
        }
    }
    private void requestMusicLive(int mode){
        requestMusicLive(selectedMask(),mode);
    }
    private void requestMusicLive(int requestedMask,int mode){
        int mask=enabledMask(requestedMask);
        if(mask==0){
            musicStatus.setText("Najpierw połącz i ręcznie WŁĄCZ wybraną lampę");
            return;
        }
        // Microphone service must be launched while Activity is visible.
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            pendingMicMode=mode;pendingMicMask=mask;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_REQUEST);
            musicStatus.setText("Potrzebna zgoda na mikrofon");
            return;
        }
        startMusicLive(mask,mode);
    }
    private void startMusicLive(int mask,int mode){
        if(mask==0)return;
        lampEffects.stop(mask);
        if(!lightingSession.hasRunningScenes()){
            try{stopService(new Intent(this,EffectsForegroundService.class));}
            catch(Exception ignored){}
        }
        lightingSession.music.start(mask,mode,micSensitivity.getProgress(),
            brightness.getProgress());
        Intent intent=new Intent(this,MusicSyncService.class);
        intent.setAction(MusicSyncService.START);
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);
            else startService(intent);
            musicStatus.setText("MUSIC LIVE • "+targetLabel(mask)+
                " • mikrofon aktywny po uruchomieniu usługi");
            status.setText("MUSIC SYNC • reaguje na muzykę z głośników");
            if(mode>=0&&mode<LIVE_NAMES.length)
                rememberFavorite("LIVE:"+mode,"🎙 "+LIVE_NAMES[mode]);
        }catch(RuntimeException e){
            lightingSession.music.stop(mask);
            musicStatus.setText("Nie można uruchomić mikrofonu: "+
                e.getClass().getSimpleName());
        }
    }


    // Dark Studio: curated presets are kept separate from the long list of manual effects.
    private void setupStudioPresets(){
        quickRoomLevel=Math.max(0,Math.min(100,prefs.getInt("quick_room_level",80)));
        LinearLayout quick=StudioPresetPanel.insert(this,R.id.quickPresetHost,
            "✦ SZYBKIE SCENY • POKÓJ",
            "Stałe światło • jasne sceny korzystają z białych LED (jeśli obsługiwane) • wybierz cel u góry",
            new StudioPresetPanel.Entry("☾ WIECZÓR","ciepły bursztyn",0xFFFFAA52,
                ()->applyRoomPreset(0)),
            new StudioPresetPanel.Entry("▣ KINO","przygaszony fiolet",0xFFA87CFA,
                ()->applyRoomPreset(1)),
            new StudioPresetPanel.Entry("✧ RELAKS","delikatny turkus",0xFF50D6CC,
                ()->applyRoomPreset(2)),
            new StudioPresetPanel.Entry("◕ NOC","łagodna czerwień",0xFFF07880,
                ()->applyRoomPreset(3)),
            new StudioPresetPanel.Entry("☀ JASNY POKÓJ","mocna biel neutralna",0xFFF1F5FF,()->applyRoomPreset(4)),
            new StudioPresetPanel.Entry("☕ CIEPŁY DOM","przyjemna ciepła biel",0xFFFFCC83,()->applyRoomPreset(5)),
            new StudioPresetPanel.Entry("✦ FOCUS","chłodniejsze światło",0xFFB7DCFF,()->applyRoomPreset(6)),
            new StudioPresetPanel.Entry("☾ ZŁOTA GODZINA","ciepłe światło RGB",0xFFFFB56A,()->applyRoomPreset(7))
        );
        if(quick!=null){
            TextView quickLevel=new TextView(this);quickLevel.setTextColor(0xFFF7F5FF);quickLevel.setText("Jasność scen: "+quickRoomLevel+"%");
            quick.addView(quickLevel);
            SeekBar quickSlider=new SeekBar(this);quickSlider.setMax(100);quickSlider.setProgress(quickRoomLevel);quick.addView(quickSlider);
            TextView help=new TextView(this);help.setTextSize(11);help.setTextColor(0xFFB9C4DB);help.setText("Suwak po puszczeniu stosuje ostatnią szybką scenę na tym samym włączonym celu. Gdy zmienisz lampę, wybierz scenę ponownie.");quick.addView(help);
            quickSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int progress,boolean user){if(user){quickRoomLevel=progress;quickLevel.setText("Jasność scen: "+progress+"%");}}
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){
                    prefs.edit().putInt("quick_room_level",quickRoomLevel).apply();
                    if(quickRoomId>=0&&quickRoomMask==selectedMask()&&enabledMask(quickRoomMask)==quickRoomMask)applyRoomPreset(quickRoomId);
                }
            });
        }
        StudioPresetPanel.insert(this,R.id.catAmbientBody,
            "☾ AMBIENT • GOTOWE NASTROJE",
            "Łagodne sceny bez stroboskopu • wybierz lampę u góry",
            new StudioPresetPanel.Entry("🔥 KOMINEK","ciepły płomień",0xFFFF9F59,
                ()->launchPreset(LampEffects.Kind.CANDLE,"Kominek",selectedMask(),95,18)),
            new StudioPresetPanel.Entry("🌇 ZACHÓD","złota poświata",0xFFFFBE7B,
                ()->launchPreset(LampEffects.Kind.SUNSET,"Zachód",selectedMask(),110,14)),
            new StudioPresetPanel.Entry("♫ LO-FI","powolna atmosfera",0xFFA994F9,
                ()->launchPreset(LampEffects.Kind.LOFI_NIGHT,"Lo-Fi",selectedMask(),105,14)),
            new StudioPresetPanel.Entry("☁ COZY","miękkie przejścia",0xFF69BCCF,
                ()->launchPreset(LampEffects.Kind.COZY_GLOW,"Cozy Glow",selectedMask(),100,12))
        );
        StudioPresetPanel.insert(this,R.id.catDualBody,
            "✦ DUO • PRESETY NA DWIE LAMPY",
            "Presety używają Lampy 1 i 2 niezależnie od aktualnie wybranego celu",
            new StudioPresetPanel.Entry("≈ DUO FLOW","spokojne fale",0xFF6FC9E8,
                ()->launchPreset(LampEffects.Kind.DUO_WAVE,"DUO Flow",3,145,14)),
            new StudioPresetPanel.Entry("◐ COLOR SPLIT","dwa osobne kolory",0xFFD69BFB,
                ()->launchPreset(LampEffects.Kind.CHROMA_SPLIT,"Color Split",3,165,28)),
            new StudioPresetPanel.Entry("→ DUO CHASE","światło w pogoni",0xFFFF6BBA,
                ()->launchPreset(LampEffects.Kind.DUO_CHASE,"DUO Chase",3,190,62)),
            new StudioPresetPanel.Entry("↔ PING PONG","naprzemienny rytm",0xFF71E3D2,
                ()->launchPreset(LampEffects.Kind.DUO_PINGPONG,"Ping Pong",3,185,62)),
            new StudioPresetPanel.Entry("✴ NEON RAVE","klubowy duet",0xFFAE92FF,
                ()->launchPreset(LampEffects.Kind.NEON_RAVE,"Neon Rave Duo",3,180,58)),
            new StudioPresetPanel.Entry("♥ HEARTBEAT","puls dwóch lamp",0xFFFF738A,
                ()->launchPreset(LampEffects.Kind.HEARTBEAT_DUO,"Heartbeat Duo",3,115,30))
        );
        StudioPresetPanel.insert(this,R.id.catFlashBody,
            "⚡ FLASH • SZYBKIE PRESETY",
            "Uwaga: światło migające • unikaj przy nadwrażliwości na błyski",
            new StudioPresetPanel.Entry("✧ SOFT FLASH","łagodny błysk",0xFFFFD49D,
                ()->launchPreset(LampEffects.Kind.FLASH,"Soft Flash",selectedMask(),95,8)),
            new StudioPresetPanel.Entry("✦ TRIPLE FLASH","seria trzech błysków",0xFFF7B7DF,
                ()->launchPreset(LampEffects.Kind.FLASH,"Triple Flash",selectedMask(),175,60)),
            new StudioPresetPanel.Entry("◌ SLOW STROBE","wolny rytm",0xFF9ABCEB,
                ()->launchPreset(LampEffects.Kind.STROBE,"Slow Strobe",selectedMask(),135,10)),
            new StudioPresetPanel.Entry("⚡ SNAP","szybkie błyski",0xFFF2CB81,
                ()->launchPreset(LampEffects.Kind.STROBE_SNAP,"Snap",selectedMask(),185,57)),
            new StudioPresetPanel.Entry("⚡ RAPID","intensywny efekt",0xFFFF7D88,
                ()->launchPreset(LampEffects.Kind.STROBE_RAPID,"Rapid",selectedMask(),190,67)),
            new StudioPresetPanel.Entry("◉ POLICE","niebieski / czerwony",0xFF8FAAFF,
                ()->launchPreset(LampEffects.Kind.POLICE,"Police",selectedMask(),170,48))
        );
    }

    private void setupStudioPro(){
        StudioProPanel pro=new StudioProPanel(this,this::startStudioProgram,
            level->{brightness.setProgress(level*255/100);requestMusicLive(MusicReactiveController.MELODIC_TECHNO);});
        DarkLabPanel lab=new DarkLabPanel(this,this::applyDarkRoom,this::startDarkFlash);
        ShowDirectorPanel director=new ShowDirectorPanel(this,new ShowDirectorPanel.Deck(){
            public boolean start(ShowEngine.Config show,int mask){return startDarkShow(show,mask);}
            public String status(int mask){return lampEffects.showStatus(mask);}
            public String action(int mask,ShowEngine.Action command){return lampEffects.controlShow(mask,command);}
            public void stop(int mask){stopDarkLabTarget(mask);status.setText("SHOW • zatrzymano "+targetLabel(mask));}
        });
        StudioPresetPanel.insert(this,R.id.quickPresetHost,"✦ DARK LAB • v1.30",
            "Twoje studio światła • własne nastroje, rytm i sceny • wybierz cel u góry",
            new StudioPresetPanel.Entry("ROOM STUDIO","dwie barwy • własne zapisy",0xFFFFB46A,()->lab.room(selectedMask())),
            new StudioPresetPanel.Entry("FLASH STUDIO","BPM • 8 kroków • puls",0xFFFF73AC,()->lab.flash(selectedMask())),
            new StudioPresetPanel.Entry("DUO PRO","dwie lampy • przesunięcie",0xFF8989FF,pro::duo),
            new StudioPresetPanel.Entry("DJ PRO 3.0","5 różnych silników • LIVE",0xFFDC76ED,this::showDjPro),
            new StudioPresetPanel.Entry("LIVE PERFORMANCE","STAGE 3.0 • AUTO DUO / SOLO",0xFFEE776A,this::showManualPerformance),
            new StudioPresetPanel.Entry("SHOW DIRECTOR","pokazy • sekcje • LIVE",0xFFFFB46A,()->director.open(selectedMask())),
            new StudioPresetPanel.Entry("SCENE CREATOR","własna oś czasu",0xFF70D6CF,pro::creator),
            new StudioPresetPanel.Entry("ADAPTIVE","doba i nastrój",0xFF8CA8FF,pro::adaptive),
            new StudioPresetPanel.Entry("STOP","zatrzymaj wybrane efekty",0xFFF07880,()->stopFx(true)),
            new StudioPresetPanel.Entry("SERWIS","diagnostyka i Pixel Lab",0xFF75B9E9,this::showDarkLabService));
    }
    private void showDarkLabService(){
        new AlertDialog.Builder(this).setTitle("Dark Lab • serwis")
            .setItems(new String[]{"BLE Performance","BLE Test • 12 s","RGB Lab • 21 / 46 s","RGB Monitor","Mapa BLE (GATT)","Pixel Lab • Group Scan"},(d,i)->{
                switch(i){
                    case 0:showPerformance();break;case 1:confirmBenchmark();break;case 2:showRgbLab();break;
                    case 3:showRgbMonitor();break;case 4:showPixelCapabilityReport();break;
                    case 5:launchPreset(LampEffects.Kind.GROUP_SCAN,"Group Scan (3 grupy)",selectedMask(),130,24);break;
                }
            }).setNegativeButton("Zamknij",null).show();
    }
    private boolean darkLabReady(int mask){
        if(enabledMask(mask)==mask)return true;
        Toast.makeText(this,"Połącz i ręcznie włącz "+targetLabel(mask),Toast.LENGTH_LONG).show();return false;
    }
    private void stopDarkLabTarget(int mask){
        if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
        lampEffects.stop(mask);stopMusicForMask(mask);
    }
    private boolean applyDarkRoom(DarkLabEngine.Room room,String name,int mask){
        if(!darkLabReady(mask))return false;
        stopDarkLabTarget(mask);
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
            StudioEngine.Frame f=room.frame(i);
            draftMode[i]=DRAFT_RGB;draftRgb[i][0]=f.r;draftRgb[i][1]=f.g;draftRgb[i][2]=f.b;
            (i==0?light1:light2).setModeRgb(f.r,f.g,f.b);
        }
        status.setText("ROOM STUDIO • "+name+" • "+targetLabel(mask));
        Toast.makeText(this,"Wysłano ustawienie "+name+" • "+targetLabel(mask),Toast.LENGTH_SHORT).show();
        return true;
    }
    private boolean startDarkFlash(DarkLabEngine.Flash flash,String name,int mask){
        if(!darkLabReady(mask))return false;
        stopDarkLabTarget(mask);
        int active=lampEffects.startProgram(StudioEngine.Program.flash(flash),mask);
        if(active!=mask){lampEffects.stop(active);Toast.makeText(this,"Utracono połączenie z wybraną lampą",Toast.LENGTH_SHORT).show();return false;}
        if(!ensureEffectsForeground())return false;
        status.setText("▶ FLASH STUDIO • "+name+" • "+flash.bpm+" BPM • "+targetLabel(active));return true;
    }
    private boolean startDarkShow(ShowEngine.Config show,int mask){
        if(!darkLabReady(mask))return false;
        stopDarkLabTarget(mask);
        int active=lampEffects.startProgram(StudioEngine.Program.show(show),mask);
        if(active!=mask){lampEffects.stop(active);Toast.makeText(this,"Utracono połączenie z wybraną lampą",Toast.LENGTH_SHORT).show();return false;}
        if(!ensureEffectsForeground())return false;
        status.setText("▶ SHOW DIRECTOR • "+show.name+" • "+targetLabel(active));return true;
    }
    private void showManualPerformance(){
        if(manualPerformance!=null)manualPerformance.close();
        int mask=readyMask(3);
        if(mask==0){
            status.setText("LIVE PERFORMANCE • brak połączonych lamp");
            new AlertDialog.Builder(this).setTitle("LIVE PERFORMANCE")
                .setMessage("Połącz przynajmniej jedną lampę przez Bluetooth. Nie musisz naciskać Włącz — panel przygotuje lampę w ciemności.")
                .setPositiveButton("Połącz L1",(d,w)->chooseVerifiedLamp(1))
                .setNeutralButton("Połącz L2",(d,w)->chooseVerifiedLamp(2))
                .setNegativeButton("Zamknij",null).show();
            return;
        }
        stopDarkLabTarget(mask);
        manualPerformance=new ManualPerformancePanel(this,light1,light2,mask,prefs,lightingSession.music,brightness.getProgress());
        if(manualPerformance.open())status.setText("LIVE PERFORMANCE • MANUAL • "+targetLabel(mask));
    }
    private void showDjPro(){
        final int mask=selectedMask();
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);int pad=(int)(18*getResources().getDisplayMetrics().density);
        body.setPadding(pad,pad,pad,pad);
        TextView info=new TextView(this);info.setText("Cel: "+targetLabel(mask)+" • analiza mikrofonu działa lokalnie. Ustawienia palety, jasności, dynamiki i czułości są wspólne dla aktywnych trybów MUSIC LIVE.");body.addView(info);
        String[] genres=DjProfileEngine.NAMES;
        int activeProfile=lightingSession.music.getMode(mask==2?1:0);
        final int[] chosen={activeProfile>=13&&activeProfile<=17?activeProfile-13:0};
        Button profile=new Button(this);profile.setAllCaps(false);profile.setText("Gatunek: "+genres[chosen[0]]+" ▾");body.addView(profile);
        TextView character=new TextView(this);character.setText(DjProfileEngine.DESCRIPTIONS[chosen[0]]);character.setPadding(0,pad/3,0,pad/2);body.addView(character);
        profile.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Wybierz profil")
            .setItems(genres,(dialog,position)->{
                chosen[0]=position;profile.setText("Gatunek: "+genres[position]+" ▾");character.setText(DjProfileEngine.DESCRIPTIONS[position]);
                if(lightingSession.music.switchProProfile(mask,MusicReactiveController.HIGH_TECH_MINIMAL+position)){
                    status.setText("DJ PRO 3.0 • "+genres[position]+" • "+targetLabel(mask));
                }
            }).setNegativeButton("Anuluj",null).show());
        addLivePerformancePads(body,mask);
        Spinner pal=new Spinner(this);ArrayAdapter<String> colors=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,MusicReactiveController.PALETTE_NAMES);colors.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);pal.setAdapter(colors);pal.setSelection(lightingSession.music.getPalette());body.addView(pal);
        SeekBar sensitivity=djDeckSlider(body,"Czułość mikrofonu",0,100,micSensitivity.getProgress());
        SeekBar power=djDeckSlider(body,"Jasność (%)",8,100,Math.max(8,Math.round(brightness.getProgress()*100/255f)));
        SeekBar dynamics=djDeckSlider(body,"Dynamika pulsu (na żywo)",0,100,lightingSession.music.getProDynamics(),v->{
            lightingSession.music.setProDynamics(v);prefs.edit().putInt("dj_pro_dynamics",v).apply();
        });
        TextView live=new TextView(this);live.setTextSize(15);body.addView(live);
        TextView hint=new TextView(this);hint.setText("Gdy LIVE działa na wybranym celu, wybór gatunku przełącza go natychmiast. START / ZASTOSUJ uruchamia mikrofon i stosuje paletę, jasność oraz czułość. Dynamika działa na żywo. BPM jest estymacją; unikaj pulsującego światła przy nadwrażliwości.");body.addView(hint);
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("DJ PRO 3.0 • LIVE DECK").setView(scroll).setPositiveButton("Start / zastosuj",null).setNeutralButton("Stop",null).setNegativeButton("Zamknij",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!darkLabReady(mask))return;
            micSensitivity.setProgress(sensitivity.getProgress());lightingSession.music.setSensitivity(sensitivity.getProgress());
            prefs.edit().putInt("mic_sensitivity",sensitivity.getProgress()).apply();
            brightness.setProgress(Math.round((power.getProgress()+8)*255/100f));musicPaletteSpinner.setSelection(pal.getSelectedItemPosition());
            lightingSession.music.setPalette(pal.getSelectedItemPosition());
            lightingSession.music.setProDynamics(dynamics.getProgress());prefs.edit().putInt("dj_pro_dynamics",dynamics.getProgress()).apply();
            requestMusicLive(mask,MusicReactiveController.HIGH_TECH_MINIMAL+chosen[0]);
        });
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->stopMusicForMask(mask));
        Handler handler=new Handler(Looper.getMainLooper());
        Runnable poll=new Runnable(){public void run(){if(!d.isShowing())return;int active=lightingSession.music.getMask()&mask;
            String state="AKTYWNE PROFILE";
            for(int i=0;i<2;i++)if((mask&(1<<i))!=0)state+="\nL"+(i+1)+" • "+lightingSession.music.profileLabel(lightingSession.music.getMode(i));
            if(active!=0&&lightingSession.music.hasProMode())state+="\n"+lightingSession.music.getAnalysisStatus();
            live.setText(state);handler.postDelayed(this,300);}};
        d.setOnDismissListener(x->{handler.removeCallbacks(poll);lightingSession.music.clearLivePads(mask);});handler.post(poll);
    }
    private void addLivePerformancePads(LinearLayout body,int mask){
        TextView heading=new TextView(this);heading.setText("LIVE PERFORMANCE • uruchom DJ PRO, potem dotykaj lub trzymaj pady");body.addView(heading);
        Button[] pads=new Button[LivePadEngine.NAMES.length];
        int dp=(int)(getResources().getDisplayMetrics().density*68);
        for(int row=0;row<3;row++){
            LinearLayout strip=new LinearLayout(this);strip.setOrientation(LinearLayout.HORIZONTAL);body.addView(strip);
            for(int j=0;j<3;j++){
                final int pad=row*3+j;Button b=new Button(this);pads[pad]=b;b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);
                b.setText(LivePadEngine.NAMES[pad]);styleLivePad(b,pad);
                strip.addView(b,new LinearLayout.LayoutParams(0,dp,1));
                b.setOnTouchListener((v,event)->{
                    int action=event.getActionMasked();
                    if(action==android.view.MotionEvent.ACTION_DOWN){
                        boolean ok=lightingSession.music.pressLivePad(pad,mask);
                        if(!ok){Toast.makeText(this,"Najpierw START DJ PRO dla wybranych lamp",Toast.LENGTH_SHORT).show();return true;}
                        v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);v.setAlpha(.65f);return true;
                    }
                    if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
                        lightingSession.music.releaseLivePad(pad);v.setPressed(false);v.setAlpha(1f);return true;
                    }
                    return true;
                });
                b.setOnClickListener(v->{if(lightingSession.music.pressLivePad(pad,mask))lightingSession.music.releaseLivePad(pad);});
            }
        }
        Button edit=new Button(this);edit.setAllCaps(false);edit.setText("Kolory padów");body.addView(edit);
        edit.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Kolor pada")
            .setItems(java.util.Arrays.copyOf(LivePadEngine.NAMES,8),(dlg,pad)->{
                EditText hex=new EditText(this);hex.setSingleLine(true);hex.setText(String.format(java.util.Locale.US,"#%06X",lightingSession.music.getLivePadColor(pad)));
                new AlertDialog.Builder(this).setTitle(LivePadEngine.NAMES[pad]+" • HEX RGB").setView(hex)
                    .setPositiveButton("Zapisz",(dd,w)->{
                        String input=hex.getText().toString().trim().replace("#","");
                        if(!input.matches("[0-9a-fA-F]{6}")){Toast.makeText(this,"Wpisz 6 znaków HEX, np. FF3030",Toast.LENGTH_SHORT).show();return;}
                        int color=Integer.parseInt(input,16);lightingSession.music.setLivePadColor(pad,color);prefs.edit().putInt("live_pad_color_"+pad,color).apply();styleLivePad(pads[pad],pad);
                    }).setNeutralButton("Domyślny",(dd,w)->{int color=LivePadEngine.DEFAULTS[pad];lightingSession.music.setLivePadColor(pad,color);prefs.edit().remove("live_pad_color_"+pad).apply();styleLivePad(pads[pad],pad);})
                    .setNegativeButton("Anuluj",null).show();
            }).setNegativeButton("Zamknij",null).show());
        TextView tip=new TextView(this);tip.setText("KICK → L1, HI-HAT → L2 gdy wybrane OBIE; pozostałe pady działają na wybrany cel. Najnowszy pad wygrywa na danej lampie, BLACKOUT ma priorytet. Puść: płynny powrót do muzyki. Kolory zapisują się lokalnie.");body.addView(tip);
    }
    private void styleLivePad(Button b,int pad){
        int color=lightingSession.music.getLivePadColor(pad);
        int bg=pad==LivePadEngine.BLACKOUT?0xff303039:0xff000000|color;
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(bg));
        int l=((bg>>16)&255)*299+((bg>>8)&255)*587+(bg&255)*114;
        b.setTextColor(l>145000?0xff15151b:0xffffffff);
    }
    private SeekBar djDeckSlider(LinearLayout body,String title,int min,int max,int value){
        return djDeckSlider(body,title,min,max,value,null);
    }
    private SeekBar djDeckSlider(LinearLayout body,String title,int min,int max,int value,java.util.function.IntConsumer onLiveChange){
        TextView label=new TextView(this);label.setText(title+": "+value);body.addView(label);
        SeekBar slider=new SeekBar(this);slider.setMax(max-min);slider.setProgress(value-min);body.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){label.setText(title+": "+(progress+min));if(user&&onLiveChange!=null)onLiveChange.accept(progress+min);}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}
        });return slider;
    }
    private void startStudioProgram(StudioEngine.Program program,String title,boolean both){
        int mask=both?3:selectedMask();
        if(enabledMask(mask)!=mask){Toast.makeText(this,"Połącz i ręcznie włącz "+targetLabel(mask),Toast.LENGTH_LONG).show();return;}
        if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
        lampEffects.stop(mask);stopMusicForMask(mask);
        int active=lampEffects.startProgram(program,mask);
        if(active!=0&&ensureEffectsForeground())status.setText("▶ "+title+" • "+targetLabel(active));
    }
    private void confirmBenchmark(){
        int mask=selectedMask();
        if(enabledMask(mask)!=mask){Toast.makeText(this,"Najpierw połącz i włącz wybrane lampy",Toast.LENGTH_LONG).show();return;}
        new AlertDialog.Builder(this).setTitle("BLE • test wydajności")
            .setMessage("12 sekund spokojnych, przygaszonych kolorów. Zastąpi bieżący efekt wybranych lamp. Wynik to wydajność transmisji, nie pomiar optycznej reakcji lamp.")
            .setPositiveButton("Rozpocznij",(d,w)->{forMask(mask,BleLightController::resetPerformance);
                startStudioProgram(new StudioEngine.Program(StudioEngine.Mode.BENCHMARK,null,false,1000,0,0,0,35,0),"BLE TEST",false);
                ui.postDelayed(()->{if(!isFinishing()&&!isDestroyed())showPerformance();},12500);
            }).setNegativeButton("Anuluj",null).show();
    }
    private void showRgbMonitor(){
        String report="RGB MONITOR • profil referencyjny dwóch zbadanych lamp\n\nL1\n"+
            light1.rgbMonitorReport()+"\n\nL2\n"+light2.rgbMonitorReport()+
            "\n\nZakres: 0 i 16–255; dopasowanie liniowe dla niezerowych poziomów z marginesem ±2 jednostki RX wokół zakresu obu lamp."+
            " Porównujemy pierwszy F0 A1 w oknie 250–1000 ms po komendzie poprzedzonej min. 1 s przerwy (lub pierwszym zapisie)."+
            " Nie jest to dowód wykonania komendy, ACK ani pomiar światła. Przy szybkich efektach i niebadanych poziomach 1–15 nie wydajemy oceny. Monitor niczego nie wysyła ani nie zmienia kolorów.";
        new AlertDialog.Builder(this).setTitle("RGB MONITOR • stan diagnostyki").setMessage(report)
            .setPositiveButton("Kopiuj",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("YN360 RGB MONITOR",report));})
            .setNeutralButton("Odśwież",(d,w)->showRgbMonitor())
            .setNegativeButton("Zamknij",null).show();
    }
    private void showRgbLab(){
        int mask=selectedMask();
        new AlertDialog.Builder(this).setTitle("RGB LAB • "+targetLabel(mask))
            .setItems(new String[]{"Szybki test • 21 s","Pełny profil • 46 s","Ostatni raport"},(d,i)->{
                if(i==2){showRgbProbeReport();return;}
                confirmRgbProbe(mask,i==1);
            }).setNegativeButton("Zamknij",null).show();
    }
    private void confirmRgbProbe(int mask,boolean full){
        StudioEngine.Program program=new StudioEngine.Program(full?StudioEngine.Mode.RGB_PROFILE:StudioEngine.Mode.RGB_PROBE,null,false,1000,0,0,0,100,0);
        String sequence=full?"23 kroki co 2 s: czarny, każdy kanał na poziomach 16, 32, 64, 128, 192, 255, następnie 4 mieszanki RGB. Czyste kanały osiągną pełną moc; test bez stroboskopu. Ostatni kolor 64/64/64.":
            "7 kroków co 3 s: 0, R64, R128, G64, G128, B64, B128. Ostatni kolor niebieski 128.";
        new AlertDialog.Builder(this).setTitle("RGB LAB • "+program.probeName())
            .setMessage("Cel: "+targetLabel(mask)+". "+sequence+" Zastąpi aktualny efekt. Testujemy zależność wartości F0 A1 od komend, nie mierzymy światła.")
            .setPositiveButton("Uruchom test",(d,w)->{
                if(enabledMask(mask)!=mask){Toast.makeText(this,"Połącz i ręcznie włącz wybrane lampy",Toast.LENGTH_LONG).show();return;}
                if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
                lampEffects.stop(mask);stopMusicForMask(mask);
                int active=lampEffects.startProgram(program,mask);
                if(active!=0&&ensureEffectsForeground()){
                    status.setText("▶ RGB LAB • "+targetLabel(active)+" • "+program.probeName());
                    ui.postDelayed(()->{if(!isFinishing()&&!isDestroyed())showRgbProbeReport();},program.durationMs+800);
                }
            }).setNegativeButton("Anuluj",null).show();
    }
    private void showRgbProbeReport(){
        String report="RGB LAB v1.25 • TX: przyjęcie przez Android • RX: F0 A1\n"+
            "RX pokazany w kolejności RGB (bajty ramki RBG). Dane nie są pomiarem optycznym ani ACK. Pierwszy RX po TX to powiązanie czasowe, nie potwierdzenie przyczynowości.\n"+
            "Szybki: 7 kroków co 3 s; pełny: 23 kroki co 2 s (0, R/G/B po 16/32/64/128/192/255, cztery mieszanki 64/128/32, 32/64/128, 128/32/64, 64/64/64).\n\nL1\n"+
            light1.rgbProbeReport()+"\n\nL2\n"+light2.rgbProbeReport();
        new AlertDialog.Builder(this).setTitle("RGB LAB • raport").setMessage(report)
            .setPositiveButton("Kopiuj",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("YN360 RGB LAB",report));})
            .setNegativeButton("Zamknij",null).show();
    }
    private void showPerformance(){
        long a=light1.lastAcceptedTimestamp(),b=light2.lastAcceptedTimestamp();
        String transport=(a==0||b==0)?"brak wspólnych danych":Math.abs(a-b)+" ms (ostatnie żądania, nie optyczny sync)";
        String report="L1\n"+light1.performanceReport()+"\n\nL2\n"+light2.performanceReport()+
            "\n\nOdstęp ostatnich przyjętych zapisów: "+transport+
            "\nACK mierzy Bluetooth, nie reakcję diod. Odczyt stanu AE33 z oryginalnej aplikacji dotyczy bieli i numeru kanału, nie baterii/RGB. F0 A1: mapa R-B-G potwierdzona testem pojedynczych kanałów obu lamp; wartości zgodne z empirycznym profilem, ale ich fizyczna skala pozostaje nieznana. To nie pomiar światła ani ACK. Nieznane ramki pozostają surowe.";
        new AlertDialog.Builder(this).setTitle("BLE Performance • raport").setMessage(report)
            .setPositiveButton("Kopiuj",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("YN360 BLE Performance",report));})
            .setNeutralButton("Odczytaj stan",(d,w)->requestLampStatus())
            .setNegativeButton("Zamknij",null).show();
    }
    private void requestLampStatus(){
        int mask=selectedMask();
        if(lampEffects.hasActive(mask)||(lightingSession.music.getMask()&mask)!=0){
            Toast.makeText(this,"Najpierw zatrzymaj efekt wybranej lampy",Toast.LENGTH_LONG).show();return;
        }
        boolean sent=false;
        if((mask&1)!=0)sent|=light1.requestDeviceStatus();
        if((mask&2)!=0)sent|=light2.requestDeviceStatus();
        if(!sent){Toast.makeText(this,"Brak kanału powiadomień AA63 na wybranych lampach",Toast.LENGTH_LONG).show();return;}
        Toast.makeText(this,"Odczyt stanu z oryginalnego protokołu…",Toast.LENGTH_SHORT).show();
        ui.postDelayed(()->{if(!isFinishing()&&!isDestroyed())showPerformance();},1800);
    }

    /**
     * Pixel Lab never guesses hidden BLE packets. Only established RGB/CCT
     * opcodes are used for the optical test; capability mapping is read-only.
     */
    private void showPixelCapabilityReport(){
        String report="YN360 PIXEL LAB • PASYWNA MAPA BLUETOOTH\n\n"
            +"LAMPA 1\n"+light1.gattCapabilityReport()
            +"\n\nLAMPA 2\n"+light2.gattCapabilityReport()
            +"\n\nTo jest mapa kanałów Bluetooth, nie dowód na sterowanie każdą diodą.";
        new AlertDialog.Builder(this)
            .setTitle("Pixel Lab • mapa GATT")
            .setMessage(report)
            .setPositiveButton("Kopiuj raport",(dialog,which)->{
                android.content.ClipboardManager cm=
                    (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText(
                    "YN360 Pixel Lab GATT",report));
                Toast.makeText(this,"Raport skopiowany",Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Zamknij",null)
            .show();
    }

    private static final String[] ROOM_NAMES={"Wieczór","Kino","Relaks","Noc","Jasny pokój","Ciepły dom","Focus","Złota godzina"};
    private static final int[][] ROOM_RGB={
        {255,114,30},{130,52,245},{52,210,204},{130,12,22},{255,255,255},{255,200,139},{218,235,255},{255,168,75}
    };
    private static int roomWhiteTemp(int id){return id==4?128:id==5?12:id==6?225:-1;}
    private void applyRoomPreset(int id){
        if(id<0||id>=ROOM_RGB.length)return;
        int mask=selectedMask();
        if(readyMask(mask)!=mask){
            status.setText("Najpierw połącz "+targetLabel(mask)+" • preset nie uruchomiony");
            Toast.makeText(this,"Najpierw połącz wybrane lampy",Toast.LENGTH_LONG).show();
            return;
        }
        stopDarkLabTarget(mask);
        forMask(mask,l->l.setUserEnabled(true));
        int temp=roomWhiteTemp(id),level=Math.round(quickRoomLevel*255/100f);
        if(temp>=0){
            manualMode=0;
            whiteTemp.setProgress(temp);brightnessCct.setProgress(level);
            stageWhite(mask);applyWhiteToMask(mask,true);showTab(1);
        }else{
            int[] rgb=ROOM_RGB[id];
            manualMode=1;brightness.setProgress(level);
            slidersFromPalette=true;
            red.setProgress(rgb[0]);green.setProgress(rgb[1]);blue.setProgress(rgb[2]);
            slidersFromPalette=false;
            paletteR=rgb[0];paletteG=rgb[1];paletteB=rgb[2];
            updatePreview(rgb[0],rgb[1],rgb[2]);stageRgb(mask);
            forMask(mask,l->l.setModeRgb(scaled(rgb[0]),scaled(rgb[1]),scaled(rgb[2])));showTab(0);
        }
        quickRoomId=id;quickRoomMask=mask;
        if(!lightingSession.hasRunningScenes()){
            try{stopService(new Intent(this,EffectsForegroundService.class));}catch(Exception ignored){}
        }
        status.setText("☾ "+ROOM_NAMES[id]+" • "+targetLabel(mask)+" • "+quickRoomLevel+"%");
        rememberFavorite("ROOM:"+id,"☾ "+ROOM_NAMES[id]);
    }

    /** Scene presets never change the global lamp selection or touch other lamps. */
    private void launchPreset(LampEffects.Kind kind,String title,int mask,int level,int speed){
        if(enabledMask(mask)!=mask){
            String message=mask==3?"Połącz i włącz obie lampy":"Połącz i włącz "+targetLabel(mask);
            status.setText(message+" • preset "+title+" nie został uruchomiony");
            Toast.makeText(this,message,Toast.LENGTH_LONG).show();
            return;
        }
        if(palettePending!=null){ui.removeCallbacks(palettePending);palettePending=null;}
        stopMusicForMask(mask);
        brightness.setProgress(level);
        fxSpeed.setProgress(speed);
        int actual=lampEffects.start(kind,mask,level,speed,
            red.getProgress(),green.getProgress(),blue.getProgress());
        if(actual!=0 && ensureEffectsForeground())
            status.setText("▶ "+title+" • "+targetLabel(actual)+" • "+level*100/255+"% mocy");
    }

    private void startPolice(){startScene(LampEffects.Kind.POLICE,"POLICE");}
    private void startDisco(){startScene(LampEffects.Kind.DISCO,"DISCO");}
    private void startStrobe(){startScene(LampEffects.Kind.STROBE,"STROBE ⚠");}
    private void startFlash(){startScene(LampEffects.Kind.FLASH,"FLASH");}
    private void startFade(){startScene(LampEffects.Kind.FADE,"COLOR FADE");}
    private void startLightning(){startScene(LampEffects.Kind.LIGHTNING,"LIGHTNING");}
    private void startCandle(){startScene(LampEffects.Kind.CANDLE,"FIRE / CANDLE");}

    private String targetLabel(int mask){ return mask==1?"Lampa 1":(mask==2?"Lampa 2":"Obie"); }

    private void openUpdates(){
        try {
            Intent intent=new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/grbk420/YN360CONTROL/releases/latest"));
            startActivity(intent);
        } catch(Exception e){
            Toast.makeText(this,"Nie mogę otworzyć strony aktualizacji",Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onDestroy(){
        if(manualPerformance!=null)manualPerformance.close();
        if(palettePending!=null)ui.removeCallbacks(palettePending);
        lightingSession.detach(lightingObserver);
        if(!lightingSession.hasBackgroundWork()){
            light1.disconnect();
            light2.disconnect();
        }
        super.onDestroy();
    }
}
