package com.bongobrygada.yn360control;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.HashSet;
import java.util.Random;

/**
 * Software lighting scenes using only the verified RGB/write protocol.
 * One session can control one or both lamps; changing one lamp detaches it
 * without stopping the other lamp's effect.
 */
public final class LampEffects {
    public enum Kind {
        POLICE, DISCO, STROBE, STROBE_TURBO, FLASH, FADE, LIGHTNING, CANDLE,
        OCEAN, SUNSET, PULSE, TV, NEON, AURORA, BREATHING, SLEEP, DREAM, MOONLIGHT, LAVA, FOREST, DUO_WAVE, STROBE_SNAP, CYBERPUNK, SYNTHWAVE, RAINBOW_FLOW, PLASMA, MATRIX_CODE, NEON_TUNNEL, ARCADE, BOSS_AURA, GALAXY, AQUA_RIPPLE, ICE_CAVE, SPACE_DRIFT, LOFI_NIGHT, COZY_GLOW, DEEP_FOCUS, STARFIELD, DUO_CHASE, CHROMA_SPLIT, NEON_RAVE, LASER_SWAP, TOXIC_GLOW, FIRE_ICE, PIXEL_PARTY, ELECTRIC_STORM, STROBE_RAPID, BEAT_120, BEAT_125, BEAT_130, HOUSE_CHASE, TECHNO_KICK, DISCO_RAINBOW, EDM_DROP, BASS_BOUNCE, KICK_SNARE, DUO_PINGPONG, TRAFFIC_NEON, COMET_TRAIL, HEARTBEAT_DUO, SUNRISE_20, DJ_INTRO, DJ_GROOVE, DJ_TRANSITION, DJ_BUILD_8, DJ_BUILD_16, DJ_PRE_DROP, DJ_DROP, DJ_BREAKDOWN, DJ_OUTRO, DJ_DROP_FLASH, DJ_STROBE_FILL, DJ_LASER_CLASH, DJ_OFFBEAT, HIPHOP_BOOM_BAP, HIPHOP_TRAP_HATS, HIPHOP_BOUNCE, HIPHOP_CHILL, HIPHOP_BREAK, GROUP_SCAN, IDENTIFY, STUDIO_PROGRAM
    }

    private static boolean isDj(Kind kind){
        switch(kind){
            case DJ_INTRO:
            case DJ_GROOVE:
            case DJ_TRANSITION:
            case DJ_BUILD_8:
            case DJ_BUILD_16:
            case DJ_PRE_DROP:
            case DJ_DROP:
            case DJ_BREAKDOWN:
            case DJ_OUTRO:
            case DJ_DROP_FLASH:
            case DJ_STROBE_FILL:
            case DJ_LASER_CLASH:
            case DJ_OFFBEAT:
                return true;
            default:return false;
        }
    }
    private static String djName(Kind kind){
        switch(kind){
            case DJ_INTRO:return "INTRO";
            case DJ_GROOVE:return "GROOVE";
            case DJ_TRANSITION:return "TRANSITION";
            case DJ_BUILD_8:return "BUILD 8 → DROP";
            case DJ_BUILD_16:return "BUILD 16 → DROP";
            case DJ_PRE_DROP:return "PRE-DROP";
            case DJ_DROP:return "DROP";
            case DJ_BREAKDOWN:return "BREAKDOWN";
            case DJ_OUTRO:return "OUTRO";
            case DJ_DROP_FLASH:return "DROP × STROBE";
            case DJ_STROBE_FILL:return "STROBE FILL → DROP";
            case DJ_LASER_CLASH:return "LASER CLASH";
            case DJ_OFFBEAT:return "OFFBEAT CLUB";
            default:return "DJ";
        }
    }

    private static boolean isMusic(Kind kind){
        switch(kind){
            case BEAT_120:
            case BEAT_125:
            case BEAT_130:
            case HOUSE_CHASE:
            case TECHNO_KICK:
            case DISCO_RAINBOW:
            case EDM_DROP:
            case BASS_BOUNCE:
            case KICK_SNARE:
            case DUO_PINGPONG:
            case HIPHOP_BOOM_BAP:
            case HIPHOP_TRAP_HATS:
            case HIPHOP_BOUNCE:
            case HIPHOP_CHILL:
            case HIPHOP_BREAK:
                return true;
            default:return isDj(kind);
        }
    }
    private static boolean isFastScene(Kind kind){
        return isMusic(kind)||kind==Kind.STROBE_TURBO||kind==Kind.STROBE_SNAP||
            kind==Kind.STROBE_RAPID;
    }

    private final BleLightController[] lamps;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Session[] owner = new Session[2];
    /** Shared music tempo for every manually paced club preset (40–200 BPM). */
    private volatile int musicBpm=125;

    public LampEffects(BleLightController one, BleLightController two) {
        lamps = new BleLightController[]{one, two};
    }

    public boolean hasActive(int mask) {
        for (int i=0;i<2;i++) if ((mask & (1<<i)) != 0 && owner[i] != null) return true;
        return false;
    }

    /** Actual per-lamp active mode for the mixer UI; null when stopped. */
    public Kind getActiveKind(int index){
        return index>=0 && index<2 && owner[index]!=null?owner[index].kind:null;
    }

    /** Clears only selected devices; any other light continues its current scene. */
    public void stop(int mask) {
        HashSet<Session> touched = new HashSet<>();
        for (int i=0;i<2;i++) {
            int bit = 1<<i;
            if ((mask & bit) == 0) continue;
            Session s = owner[i];
            if (s != null) {
                s.mask &= ~bit;
                owner[i] = null;
                touched.add(s);
            }
            lamps[i].cancelPending();
            lamps[i].setTurboStrobe(false);
            lamps[i].setAdaptivePacing(false);
            lamps[i].endRgbProbe(false);
        }
        for (Session s: touched) if (s.mask == 0) handler.removeCallbacks(s);
    }

    public int start(Kind kind, int requestedMask, int brightness, int speed,
                     int colorR, int colorG, int colorB) {
        int connectedMask = 0;
        for (int i=0;i<2;i++) if ((requestedMask & (1<<i)) != 0 && lamps[i].isReady()) connectedMask |= 1<<i;
        if (connectedMask == 0) return 0;
        stop(connectedMask);
        Session s = new Session(kind,connectedMask,brightness,speed,colorR,colorG,colorB);
        for (int i=0;i<2;i++) if ((connectedMask & (1<<i)) != 0) {
            owner[i]=s;
            lamps[i].setTurboStrobe(isFastScene(kind));
        }
        handler.post(s);
        return connectedMask;
    }

    public int startProgram(StudioEngine.Program program,int requestedMask){
        int active=0;
        for(int i=0;i<2;i++)if((requestedMask&(1<<i))!=0&&lamps[i].isReady()&&lamps[i].isUserEnabled())active|=1<<i;
        if(active==0||program==null)return 0;
        stop(active);
        Session session=new Session(Kind.STUDIO_PROGRAM,active,255,50,0,0,0);
        session.program=program;
        if(program.mode==StudioEngine.Mode.SHOW)session.showClock=new ShowEngine.Clock(SystemClock.uptimeMillis());
        for(int i=0;i<2;i++)if((active&(1<<i))!=0){owner[i]=session;lamps[i].setAdaptivePacing(true);if(program.isRgbProbe())lamps[i].beginRgbProbe(program.probeName(),program.probeSteps());}
        handler.post(session);
        return active;
    }

    public String showStatus(int mask){
        StringBuilder text=new StringBuilder();long now=SystemClock.uptimeMillis();
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
            if(text.length()>0)text.append("\n\n");
            Session s=owner[i];text.append("L").append(i+1).append(" • ");
            if(s==null||s.showClock==null)text.append("Brak aktywnego pokazu");
            else text.append(s.showClock.held()?"PAUZA\n":"LIVE\n").append(s.program.show.status(s.showClock.elapsed(now)));
        }
        return text.toString();
    }
    public String controlShow(int mask,ShowEngine.Action action){
        HashSet<Session> sessions=new HashSet<>();
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0&&owner[i]!=null&&owner[i].showClock!=null)sessions.add(owner[i]);
        if(sessions.isEmpty())return "Brak aktywnego pokazu";
        // Never seek/pause the other lamp in a shared show unless both are selected.
        for(Session s:sessions)if((s.mask&~mask)!=0)return "Wybierz Obie, aby sterować wspólnym pokazem";
        long now=SystemClock.uptimeMillis();for(Session s:sessions)s.showClock.action(s.program.show,action,now);
        return null;
    }
    /** Short UI status for the selected lamp(s), including build-up countdown. */
    public String getDjStatus(int selectedMask){
        for(int i=0;i<2;i++){
            if((selectedMask&(1<<i))==0)continue;
            Session session=owner[i];
            if(session==null||!isDj(session.kind))continue;
            return session.djStatus();
        }
        return "DJ Performance: wybierz scenę • lampy włączysz ręcznie";
    }

    /** Update every running BPM preset without restarting its colour cycle or losing beat phase. */
    public void setMusicBpm(int value){
        int next=clamp(value,40,200);
        musicBpm=next;
        HashSet<Session> unique=new HashSet<>();
        for(Session session:owner){
            if(session!=null && isMusic(session.kind))unique.add(session);
        }
        for(Session session:unique){
            long now=SystemClock.uptimeMillis();
            int before=session.bpm;
            if(before==next)continue;
            double beatPosition=Math.max(0,now-session.startedAt)*before/60000d;
            session.startedAt=now-Math.round(beatPosition*60000d/next);
            session.bpm=next;
            session.lastMusicFrame=Long.MIN_VALUE;
            java.util.Arrays.fill(session.lastDjFrame,-1);
            java.util.Arrays.fill(session.lastHipHopFrame,-1);
        }
    }
    public int getMusicBpm(){return musicBpm;}

    /** Tap on a known kick/downbeat to align an existing manually paced music scene. */
    public boolean syncMusic(int mask){
        HashSet<Session> unique=new HashSet<>();
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0&&owner[i]!=null&&isMusic(owner[i].kind))
            unique.add(owner[i]);
        for(Session s:unique){
            handler.removeCallbacks(s);
            s.startedAt=SystemClock.uptimeMillis();
            s.lastMusicFrame=Long.MIN_VALUE;
            java.util.Arrays.fill(s.lastDjFrame,-1);
            java.util.Arrays.fill(s.lastHipHopFrame,-1);
            handler.post(s);
        }
        return !unique.isEmpty();
    }

    public void changeSpeed(int value) {
        HashSet<Session> unique = new HashSet<>();
        for (Session s: owner) if (s!=null) unique.add(s);
        for (Session s: unique) s.speed = clamp(value,0,100);
    }

    public void close() { stop(3); handler.removeCallbacksAndMessages(null); }

    private static int clamp(int v,int min,int max) { return Math.max(min, Math.min(max,v)); }
    private static long pace(int setting,int slow,int fast) {
        return slow - ((long)(slow-fast)*setting)/100L;
    }

    private static double wave(double x){return .5d+.5d*Math.sin(x);}
    private static int byteValue(double x){return clamp((int)Math.round(x),0,255);}
    private static final int[] PALETTE_CYBERPUNK={0xFF00DC,0x00F0FF,0x5400FF,0xFF0059};
    private static final int[] PALETTE_SYNTHWAVE={0xFF5B00,0xFF007F,0x5C00FF,0x00B5FF,0xFFB000};
    private static final int[] PALETTE_RAINBOW_FLOW={0xFF1200,0xFF9800,0xF5F500,0x08FA50,0x00BCFF,0x3D00FF,0xFF00A8};
    private static final int[] PALETTE_PLASMA={0x00FFB8,0x3D00FF,0xFF00BA,0x0A7BFF,0xF300FF};
    private static final int[] PALETTE_MATRIX_CODE={0x05A800,0x02FF3B,0x01801A,0x4AFF00,0x04E543};
    private static final int[] PALETTE_NEON_TUNNEL={0x00EEFF,0xFF00CC,0x3B00FF,0x00FFAA};
    private static final int[] PALETTE_ARCADE={0xFF0027,0xFFD300,0x27FF00,0x00D7FF,0x7B00FF,0xFF0098};
    private static final int[] PALETTE_BOSS_AURA={0xFF1A00,0xFF6000,0xFFBF00,0xC40006};
    private static final int[] PALETTE_GALAXY={0x3200B7,0x6500FF,0x0068FF,0xA300FA,0x0024E7};
    private static final int[] PALETTE_AQUA_RIPPLE={0x00FFD5,0x00A6FF,0x003CFF,0x00ED91};
    private static final int[] PALETTE_ICE_CAVE={0x00BBFF,0x1661FF,0x00F3FF,0x3252D9};
    private static final int[] PALETTE_SPACE_DRIFT={0x4900E4,0x006FFF,0x00CCB9,0x7800F5,0x001EA8};
    private static final int[] PALETTE_LOFI_NIGHT={0xE75B00,0xDE2B79,0x7421CE,0xFF9500};
    private static final int[] PALETTE_COZY_GLOW={0xFF7900,0xFFB300,0xFF3E00,0xE67C00};
    private static final int[] PALETTE_DEEP_FOCUS={0x0040D9,0x008EBD,0x00A886,0x00389A};
    private static final int[] PALETTE_STARFIELD={0x2500E5,0x6000AD,0x0052EE,0x8B00E0};
    private static final int[] PALETTE_DUO_CHASE={0xFF00A8,0x00EFFF,0xFFD400,0x3300FF};
    private static final int[] PALETTE_CHROMA_SPLIT={0xFF0054,0x00D9FF,0xFFAE00,0x15F500};
    private static final int[] PALETTE_NEON_RAVE={0x00EAFF,0xFF00F6,0x0EFF00,0xFF9A00,0x5400FF};
    private static final int[] PALETTE_LASER_SWAP={0xFF0047,0x00F4F8,0xFF5400,0x09FF31};
    private static final int[] PALETTE_TOXIC_GLOW={0x65FF00,0x00B31D,0xF0E900,0x13FA32,0x4C00C8};
    private static final int[] PALETTE_FIRE_ICE={0xFF3300,0xFF9B00,0x008BFF,0x00E9FA};
    private static final int[] PALETTE_PIXEL_PARTY={0xFF005D,0x00ECFF,0xF3FF00,0x04F83E,0x8D00FF};
    private static final int[] PALETTE_ELECTRIC_STORM={0x1000FF,0x0075FF,0x00B9FF,0x5F00F0,0x00D5D9};
    private static int[] sceneColors(Kind kind){
        switch(kind){
            case CYBERPUNK:return PALETTE_CYBERPUNK;
            case SYNTHWAVE:return PALETTE_SYNTHWAVE;
            case RAINBOW_FLOW:return PALETTE_RAINBOW_FLOW;
            case PLASMA:return PALETTE_PLASMA;
            case MATRIX_CODE:return PALETTE_MATRIX_CODE;
            case NEON_TUNNEL:return PALETTE_NEON_TUNNEL;
            case ARCADE:return PALETTE_ARCADE;
            case BOSS_AURA:return PALETTE_BOSS_AURA;
            case GALAXY:return PALETTE_GALAXY;
            case AQUA_RIPPLE:return PALETTE_AQUA_RIPPLE;
            case ICE_CAVE:return PALETTE_ICE_CAVE;
            case SPACE_DRIFT:return PALETTE_SPACE_DRIFT;
            case LOFI_NIGHT:return PALETTE_LOFI_NIGHT;
            case COZY_GLOW:return PALETTE_COZY_GLOW;
            case DEEP_FOCUS:return PALETTE_DEEP_FOCUS;
            case STARFIELD:return PALETTE_STARFIELD;
            case DUO_CHASE:return PALETTE_DUO_CHASE;
            case CHROMA_SPLIT:return PALETTE_CHROMA_SPLIT;
            case NEON_RAVE:return PALETTE_NEON_RAVE;
            case LASER_SWAP:return PALETTE_LASER_SWAP;
            case TOXIC_GLOW:return PALETTE_TOXIC_GLOW;
            case FIRE_ICE:return PALETTE_FIRE_ICE;
            case PIXEL_PARTY:return PALETTE_PIXEL_PARTY;
            case ELECTRIC_STORM:return PALETTE_ELECTRIC_STORM;
            default:return PALETTE_CYBERPUNK;
        }
    }

    private final class Session implements Runnable {
        final Kind kind;
        StudioEngine.Program program;
        ShowEngine.Clock showClock;
        volatile int mask;
        final int brightness;
        volatile int speed;
        volatile int bpm;
        final int userR,userG,userB;
        int step=0;
        int burst=0;
        float hue=0f;
        volatile long startedAt=SystemClock.uptimeMillis();
        private long lastStrobeFrame=Long.MIN_VALUE;
        private long lastMusicFrame=Long.MIN_VALUE;
        private final int[] lastDjFrame={-1,-1};
        private final int[] lastHipHopFrame={-1,-1};

        Session(Kind k,int m,int b,int s,int r,int g,int bl) {
            kind=k; mask=m; brightness=clamp(b,0,255);
            speed=clamp(s,0,100);
            bpm=musicBpm;
            userR=clamp(r,0,255); userG=clamp(g,0,255); userB=clamp(bl,0,255);
        }

        private int dim(int v) { return clamp((v * brightness + 127)/255,0,255); }

        private void rgb(int m,int r,int g,int b) {
            for(int i=0;i<2;i++) if ((m & (1<<i)) != 0 && lamps[i].isReady())
                lamps[i].sceneRgb(dim(r),dim(g),dim(b));
        }

        private void emitHue(int mask,float hue,float sat,float value){
            int col=Color.HSVToColor(new float[]{(hue+360)%360,sat,value});
            rgb(mask,Color.red(col),Color.green(col),Color.blue(col));
        }

        /** Saturated HSV keyframe interpolation avoids the washed-out white midpoint
         * produced when additive RGB channels are interpolated independently. */
        private void renderSmoothScene(){
            final double elapsed=(SystemClock.uptimeMillis()-startedAt)/1000d;
            final int[] colors=sceneColors(kind);
            final boolean calm=kind==Kind.COZY_GLOW||kind==Kind.DEEP_FOCUS||
                kind==Kind.LOFI_NIGHT||kind==Kind.STARFIELD||
                kind==Kind.GALAXY||kind==Kind.SPACE_DRIFT;
            final boolean gaming=kind==Kind.ARCADE||kind==Kind.PIXEL_PARTY||
                kind==Kind.NEON_RAVE||kind==Kind.LASER_SWAP||kind==Kind.DUO_CHASE;
            final double perSecond=(calm?.085d:gaming?.19d:.135d)+
                speed*(calm?.0011d:.0021d);
            for(int i=0;i<2;i++){
                int bit=1<<i;
                if((mask&bit)==0 || !lamps[i].isReady())continue;
                final double offset=i==0?0d:kind==Kind.FIRE_ICE?2d:
                    (kind==Kind.DUO_CHASE||kind==Kind.CHROMA_SPLIT||
                     kind==Kind.LASER_SWAP?1.6d:.78d);
                if(kind==Kind.RAINBOW_FLOW){
                    emitHue(bit,(float)((elapsed*(14d+speed*.25d)+offset*70d)%360d),.99f,.93f);
                    continue;
                }
                double location=elapsed*perSecond+offset;
                int whole=(int)Math.floor(location);
                double fraction=location-whole;
                int from=Math.floorMod(whole,colors.length);
                int to=(from+1)%colors.length;
                double eased=.5d-.5d*Math.cos(Math.PI*fraction);
                if(kind==Kind.PIXEL_PARTY){
                    eased=fraction<.52d?0d:
                        .5d-.5d*Math.cos(Math.PI*(fraction-.52d)/.48d);
                }
                float[] first=new float[3],second=new float[3];
                Color.colorToHSV(0xFF000000|colors[from],first);
                Color.colorToHSV(0xFF000000|colors[to],second);
                float delta=(second[0]-first[0]+540f)%360f-180f;
                float hue=(first[0]+(float)(delta*eased)+360f)%360f;
                float sat=Math.max(calm?.90f:.96f,
                    (float)(first[1]*(1d-eased)+second[1]*eased));
                float value=calm?.49f:.90f;
                if(kind==Kind.MATRIX_CODE)
                    value=.57f+(float)(.27d*(.5d+.5d*Math.sin(elapsed*1.8+i)));
                if(kind==Kind.COZY_GLOW)
                    value=.40f+(float)(.12d*(.5d+.5d*Math.sin(elapsed*.7)));
                if(kind==Kind.PIXEL_PARTY)value=.96f;
                int color=Color.HSVToColor(new float[]{hue,Math.min(1f,sat),Math.min(1f,value)});
                rgb(bit,Color.red(color),Color.green(color),Color.blue(color));
            }
        }

        private long runClockStrobe(long litMs,long darkMs){
            long elapsed=Math.max(0,SystemClock.uptimeMillis()-startedAt);
            long period=litMs+darkMs;
            long cycle=elapsed/period;
            long within=elapsed%period;
            boolean lit=within<litMs;
            long frame=cycle*2+(lit?0:1);
            if(frame!=lastStrobeFrame){
                lastStrobeFrame=frame;
                rgb(mask,lit?255:0,lit?255:0,lit?255:0);
            }
            // Avoid drift: reschedule against monotonic uptime, not time after BLE writes.
            return Math.max(15,(lit?litMs:period)-within);
        }

        private long djElapsedBeats(){
            return Math.max(0L,SystemClock.uptimeMillis()-startedAt);
        }
        private String djStatus(){
            long ms=djElapsedBeats();
            double beat=ms*(double)bpm/60000d;
            if(kind==Kind.DJ_STROBE_FILL){
                double remaining=4d-beat;
                return remaining>0d?"STROBE FILL • "+Math.max(1,(int)Math.ceil(remaining))+
                    " uderzeń do DROP":"DROP AUTO • "+bpm+" BPM";
            }
            if(kind==Kind.DJ_BUILD_8||kind==Kind.DJ_BUILD_16){
                int bars=kind==Kind.DJ_BUILD_8?8:16;
                double remaining=bars*4d-beat;
                if(remaining<=0d)
                    return "DROP AUTO • "+bpm+" BPM • puls i kolor";
                return "BUILD-UP • "+Math.max(1,(int)Math.ceil(remaining/4d))+
                    " taktów do DROP • "+bpm+" BPM";
            }
            return djName(kind)+" • "+bpm+" BPM"+
                (kind==Kind.DJ_PRE_DROP?" • naciśnij DROP w wybranym momencie":"");
        }

        /** DJ show engine: high-contrast pulses, abrupt cuts and dark gaps.
         * Pattern timing follows the user's 40-200 BPM and 4/4 phrase count.
         * Each lamp is driven separately; RGB 0,0,0 represents an unlit gap.
         * Bluetooth throughput still limits actual visible strobe frequency.
         */
        private long runDjPerformance(){
            double totalBeats=Math.max(0d,(SystemClock.uptimeMillis()-startedAt)*
                (double)bpm/60000d);
            Kind stage=kind;
            double phraseBeats=totalBeats;
            if(kind==Kind.DJ_BUILD_8&&totalBeats>=32d){
                stage=Kind.DJ_DROP;phraseBeats=totalBeats-32d;
            }else if(kind==Kind.DJ_BUILD_16&&totalBeats>=64d){
                stage=Kind.DJ_DROP;phraseBeats=totalBeats-64d;
            }else if(kind==Kind.DJ_STROBE_FILL&&totalBeats>=4d){
                stage=Kind.DJ_DROP;phraseBeats=totalBeats-4d;
            }
            long beat=(long)Math.floor(phraseBeats);
            double phase=phraseBeats-beat;
            long bar=beat/4;
            int beatInBar=(int)(beat%4);
            double seconds=Math.max(0,SystemClock.uptimeMillis()-startedAt)/1000d;
            int targetBars=kind==Kind.DJ_BUILD_8?8:kind==Kind.DJ_BUILD_16?16:0;
            double buildup=targetBars==0?0:
                Math.min(1d,totalBeats/(targetBars*4d));
            boolean first=phase<.23d;
            boolean second=phase>=.52d&&phase<.71d;
            boolean third=phase>=.79d&&phase<.91d;

            for(int i=0;i<2;i++){
                int bit=1<<i;
                if((mask&bit)==0||!lamps[i].isReady()||!lamps[i].isUserEnabled())continue;
                boolean duo=(mask&3)==3;
                boolean lightOn=false,whiteHit=false;
                float hue=192f;
                double level=0d;
                switch(stage){
                    case DJ_INTRO:
                        // Low-key opening: one bright cyan/violet hit every two beats.
                        hue=i==0?190f:277f;
                        lightOn=(beat%2==i%2)&&phase<.31;
                        level=lightOn?.53:0d;
                        break;
                    case DJ_GROOVE:
                        // Quarter-note kick + offbeat snare, alternating between two lamps.
                        hue=beatInBar%2==0?184f:304f;
                        if(duo)hue=i==0?184f:314f;
                        lightOn=i==0?first:second;
                        if(!duo)lightOn=first||second;
                        level=lightOn?.96:0d;
                        break;
                    case DJ_TRANSITION:
                        hue=(float)((bar*46+(i==0?170:308))%360);
                        lightOn=first||second;
                        if(duo)lightOn=(i==beatInBar%2?first:second);
                        whiteHit=first&&beatInBar==0;
                        level=lightOn?.98:0d;
                        break;
                    case DJ_BUILD_8:
                    case DJ_BUILD_16:
                        // Progressively denser hits. Last bar: flash then full blackout
                        // for the final fraction of beat four, just before DROP.
                        hue=(float)((285+bar*13+(i==0?0:145))%360);
                        lightOn=first&&(
                            buildup>.40d||beatInBar==0||beatInBar==2);
                        if(buildup>.56d&&second)lightOn=true;
                        if(buildup>.82d&&third&&beatInBar%2==1)lightOn=true;
                        whiteHit=lightOn&&buildup>.66d&&(
                            (beatInBar==0&&first)||(buildup>.90d&&second));
                        if(buildup>.93d&&beatInBar==3&&phase>.58d){
                            lightOn=false;whiteHit=false;
                        }
                        level=lightOn?(.56d+.44d*buildup):0d;
                        break;
                    case DJ_PRE_DROP:
                        // Twin flash, gated silence and a dramatic black final beat.
                        hue=i==0?317f:184f;
                        lightOn=first||second;
                        if(duo)lightOn=i==0?first:second;
                        whiteHit=lightOn&&beatInBar%2==0;
                        if(beatInBar==3&&phase>.48d){
                            lightOn=false;whiteHit=false;
                        }
                        level=lightOn?1d:0d;
                        break;
                    case DJ_DROP:
                        hue=(float)((bar%4*63+(i==0?304:180))%360);
                        lightOn=first||second;
                        if(duo)lightOn=i==0?first:second;
                        whiteHit=(beatInBar==0&&first)
                            ||(duo&&i==1&&beatInBar==2&&second);
                        level=lightOn?1d:0d;
                        break;
                    case DJ_DROP_FLASH:
                        // Explicit two-role choreography. L1 runs saturated quarter-note
                        // colour hits, L2 a white pulse with genuine black gaps.
                        // For a single selected lamp, alternate colour and white hits.
                        if(duo){
                            if(i==0){
                                hue=(float)(beat%4==0?318:beat%4==1?180:
                                    beat%4==2?31:260);
                                lightOn=phase<.46d;
                                whiteHit=false;
                            }else{
                                lightOn=phase<.35d;
                                whiteHit=true;
                            }
                        }else{
                            hue=(float)(beat%2==0?315:185);
                            lightOn=phase<.36d;
                            whiteHit=beat%2==0;
                        }
                        level=lightOn?1d:0d;
                        break;
                    case DJ_STROBE_FILL:
                        // A reliable one-bar, four-kick build: ~150 ms of light
                        // per beat instead of short 16ths swallowed by the BLE queue.
                        hue=i==0?42f:274f;
                        lightOn=phase<.34d && (!duo || beatInBar%2==i);
                        whiteHit=lightOn && (beatInBar>=2 || i==1);
                        level=lightOn?1d:0d;
                        break;
                    case DJ_LASER_CLASH:
                        // Two lamps exchange neon strikes, with alternating half-beat.
                        hue=(float)(i==0?177:309);
                        lightOn=duo?(i==0?first:second):(first||second);
                        whiteHit=lightOn&&beatInBar==0&&i==0;
                        level=lightOn?1d:0d;
                        break;
                    case DJ_OFFBEAT:
                        // Club offbeat: one lamp drives the kick, other drives the snare.
                        hue=i==0?18f:192f;
                        lightOn=duo?(i==0?first:second):(first||second);
                        level=lightOn?.92d:0d;
                        break;
                    case DJ_BREAKDOWN:
                        hue=i==0?204f:275f;
                        lightOn=beatInBar==0&&phase<.38d;
                        if(duo)lightOn=beatInBar==i*2&&phase<.40d;
                        level=lightOn?.42:0d;
                        break;
                    case DJ_OUTRO:
                        hue=i==0?21f:300f;
                        double fade=Math.max(0d,1d-totalBeats/64d);
                        lightOn=beatInBar==0&&phase<.24d;
                        if(totalBeats>48d)lightOn=beat%8==0&&phase<.22d;
                        level=lightOn?fade*.58d:0d;
                        break;
                    default:return 140;
                }

                int rr=0,gg=0,bb=0;
                if(lightOn){
                    int c=Color.HSVToColor(new float[]{
                        hue,whiteHit?.04f:.99f,(float)Math.min(1d,level)});
                    rr=Color.red(c);gg=Color.green(c);bb=Color.blue(c);
                }
                // Genuinely black frames between kicks, not dim continuous pads.
                // Quantization reduces redundant writes but always distinguishes OFF.
                int key=(rr/8<<16)|(gg/8<<8)|(bb/8);
                if(key!=lastDjFrame[i]){
                    lastDjFrame[i]=key;
                    rgb(bit,rr,gg,bb);
                }
            }
            return stage==Kind.DJ_INTRO||stage==Kind.DJ_BREAKDOWN||
                stage==Kind.DJ_OUTRO?90:55;
        }

        /** Hip-hop patterns are distinct 4/4 visual drum arrangements.
         * Beat taps can re-phase these at any time; each lamp gets its own part.
         * 105ms minimum hits keep ON/OFF changes within realistic BLE write spacing.
         */
        private long runHipHopBeat(){
            double beatMs=60000d/Math.max(40,Math.min(200,bpm));
            double elapsed=Math.max(0d,SystemClock.uptimeMillis()-startedAt);
            double position=elapsed/beatMs;
            long beat=(long)Math.floor(position);
            int inBar=(int)(beat%4L);
            long bar=beat/4L;
            double phase=position-beat;
            double on=Math.max(.23d,Math.min(.43d,105d/beatMs));
            boolean down=phase<on;
            boolean up=phase>=.52d&&phase<Math.min(.98d,.52d+on);
            boolean kick=(inBar==0||inBar==2)&&down;
            boolean snare=(inBar==1||inBar==3)&&down;
            for(int i=0;i<2;i++){
                int bit=1<<i;
                if((mask&bit)==0||!lamps[i].isReady()||!lamps[i].isUserEnabled())continue;
                boolean duo=(mask&3)==3;
                boolean active=false,accent=false;
                float hue=220f;
                float level=.93f;
                switch(kind){
                    case HIPHOP_BOOM_BAP:
                        // Classic kick on 1/3, snare on 2/4, separate colours.
                        active=duo?(i==0?kick:snare):(kick||snare);
                        accent=snare;
                        hue=snare?188f:22f;
                        break;
                    case HIPHOP_TRAP_HATS:
                        // Heavy 808 kick + up-beat hi-hats, alternating sides.
                        active=duo?(i==0?kick:up):(kick||up);
                        accent=up;
                        hue=up?189f:282f;
                        break;
                    case HIPHOP_BOUNCE:
                        // Syncopated offbeats in the second half of each measure.
                        boolean bounce=(inBar==1||inBar==3)&&up;
                        active=duo?(i==0?down:bounce):(down||bounce);
                        accent=bounce;
                        hue=bounce?43f:330f;
                        break;
                    case HIPHOP_CHILL:
                        // Spacious, lower-intensity four-bar warm/cool lounge pulses.
                        active=(inBar==0||inBar==2)&&phase<Math.max(.42d,on);
                        if(duo)active=inBar==(i==0?0:2)&&phase<Math.max(.42d,on);
                        hue=i==0?28f:201f;
                        level=.40f;
                        break;
                    case HIPHOP_BREAK:
                        // Short call/response fill on last beat of each bar.
                        boolean finalFill=inBar==3&&up;
                        active=duo?(i==0?(kick||finalFill):(snare||finalFill)):
                            (kick||snare||finalFill);
                        accent=finalFill;
                        hue=finalFill?55f:snare?192f:7f;
                        break;
                    default:return 110;
                }
                int rgbColor=active?Color.HSVToColor(new float[]{
                    hue,accent?.76f:.99f,level}):Color.BLACK;
                int red=Color.red(rgbColor),green=Color.green(rgbColor),
                    blue=Color.blue(rgbColor);
                int key=(red/8<<16)|(green/8<<8)|(blue/8);
                if(key!=lastHipHopFrame[i]){
                    lastHipHopFrame[i]=key;
                    rgb(bit,red,green,blue);
                }
            }
            return 50;
        }

        private long runMusicBeat(){
            long elapsed=Math.max(0,SystemClock.uptimeMillis()-startedAt);
            // All club presets follow the same user-entered tempo.
            double beatMs=60000d/Math.max(40,Math.min(200,bpm));
            long beat=(long)(elapsed/beatMs);
            double within=elapsed-beat*beatMs;
            // Short beat accent with visible dark interval. Works from 40 to 200 BPM.
            int state=within<115d?1:0;
            if(kind==Kind.EDM_DROP && beat%4==3 && within>.71d*beatMs
               && within<.88d*beatMs)state=2; // short fill before the next bar
            long frame=beat*4+state;
            if(frame==lastMusicFrame)return 27;
            lastMusicFrame=frame;
            int index=(int)(beat%8);
            for(int i=0;i<2;i++){
                int bit=1<<i;
                if((mask&bit)==0||!lamps[i].isReady())continue;
                int color;
                switch(kind){
                    case BEAT_120:
                        color=(beat%4==0)?0x00F5FF:0x1260FF;
                        break;
                    case BEAT_125:
                        color=(beat%2==0)?0xFF00C8:0x00EEFF;
                        break;
                    case BEAT_130:
                        color=(beat%4==0)?0xFF3C00:0x7000FF;
                        break;
                    case HOUSE_CHASE:
                        color=(i==0)?0x00D8FF:0xFF00AA;
                        break;
                    case TECHNO_KICK:
                        color=(beat%4==0)?0xFF3200:0xC90013;
                        break;
                    case DISCO_RAINBOW: {
                        int[] colors={0xFF002F,0xFFAF00,0x23FF00,0x00E6FF,
                            0x5B00FF,0xFF00B6,0xFF6B00,0x00F4A6};
                        color=colors[index];
                        break;
                    }
                    case EDM_DROP:
                        color=(beat%4==0)?0xFFCA00:(beat%2==0?0x00CFFF:0xB800FF);
                        break;
                    case BASS_BOUNCE:
                        color=(beat%2==0)?0x00F5D5:0x3C00EF;
                        break;
                    case KICK_SNARE:
                        color=(beat%2==0)?0xFF5200:0x00B9FF;
                        break;
                    case DUO_PINGPONG:
                        color=(i==0)?0xFF00A5:0x00EBFF;
                        break;
                    default:color=0x00F0FF;
                }
                int level=state>0?255:(kind==Kind.BASS_BOUNCE||kind==Kind.DISCO_RAINBOW?35:0);
                if((kind==Kind.HOUSE_CHASE||kind==Kind.DUO_PINGPONG)
                   && (mask&3)==3 && (beat%2!=i))level=0;
                rgb(bit,Color.red(color)*level/255,
                    Color.green(color)*level/255,Color.blue(color)*level/255);
            }
            return 27; // frames are sent only on transitions; timing uses uptime
        }

        @Override public void run() {
            if(mask == 0) return;
            long delay;
            switch(kind) {
                case STUDIO_PROGRAM: {
                    long now=SystemClock.uptimeMillis();
                    long elapsed=showClock==null?now-startedAt:showClock.elapsed(now);
                    for(int i=0;i<2;i++){
                        if((mask&(1<<i))==0)continue;
                        if(!lamps[i].isReady()||!lamps[i].isUserEnabled()){stop(1<<i);continue;}
                        StudioEngine.Frame f=program.frame(i,elapsed,StudioEngine.minuteNow());
                        if(f.white)lamps[i].sceneAdaptiveWhite(f.r,f.g,i==1);else lamps[i].sceneRgb(f.r,f.g,f.b);
                    }
                    if(program.finished(elapsed)){
                        for(int i=0;i<2;i++)if(owner[i]==this){owner[i]=null;lamps[i].setAdaptivePacing(false);lamps[i].endRgbProbe(true);}
                        mask=0;return;
                    }
                    handler.postDelayed(this,program.mode==StudioEngine.Mode.ADAPTIVE?30000:75);
                    return;
                }
                case GROUP_SCAN: {
                    // Experiments only with EXISTING lamp populations, not individual LEDs:
                    // warm-white -> cool-white -> RGB. On two lamps, phase 2 is offset.
                    // Never send undocumented BLE opcodes or force power on.
                    int phase=step++%3;
                    int whiteLevel=brightness*44/255;
                    for(int i=0;i<2;i++){
                        int bit=1<<i;
                        if((mask&bit)==0 || !lamps[i].isReady())continue;
                        int local=(phase+(((mask&3)==3&&i==1)?1:0))%3;
                        if(local==0)lamps[i].sceneWhite(0,whiteLevel);
                        else if(local==1)lamps[i].sceneWhite(whiteLevel,0);
                        else lamps[i].sceneRgb(dim(175),dim(22),dim(105));
                    }
                    delay=pace(speed,1150,480);
                    break;
                }
                case IDENTIFY: {
                    if (step >= 6) {
                        for(int i=0;i<2;i++) if(owner[i]==this) owner[i]=null;
                        return;
                    }
                    if ((step & 1)==0) rgb(mask,255,255,255);
                    else rgb(mask,0,0,0);
                    step++;
                    delay=320;
                    break;
                }
                case STROBE_TURBO: {
                    delay=runClockStrobe(60,pace(speed,400,105));
                    break;
                }
                case STROBE_SNAP: {
                    delay=runClockStrobe(60,pace(speed,510,175));
                    break;
                }
                case STROBE_RAPID: {
                    // Experimental rapid rhythm. Hardware must still honour BLE writes.
                    delay=runClockStrobe(60,pace(speed,340,82));
                    break;
                }
                case STROBE: {
                    // Do not switch between RGB/white/off modes every 100ms.
                    // RGB lit/black frames work over the same established command.
                    boolean lit=(step++ % 2)==0;
                    rgb(mask,lit?255:0,lit?255:0,lit?255:0);
                    delay=pace(speed,540,150); // About 3.3 complete flashes/second max over current BLE queue
                    break;
                }
                case FLASH: {
                    int position=step++ % 8;
                    boolean lit=(position==0 || position==2 || position==4);
                    rgb(mask,lit?255:0,lit?235:0,lit?210:0);
                    delay=(position==5 || position==6)
                        ?pace(speed,1250,580):pace(speed,320,185);
                    break;
                }
                case POLICE: {
                    boolean swap=(step++ % 2)==1;
                    if ((mask & 3)==3) {
                        rgb(1,swap?0:255,0,swap?255:0);
                        rgb(2,swap?255:0,0,swap?0:255);
                    } else {
                        rgb(mask,swap?0:255,0,swap?255:0);
                    }
                    delay=pace(speed,660,240);
                    break;
                }
                case DISCO: {
                    hue=random.nextInt(360);
                    int c=Color.HSVToColor(new float[]{hue,.95f,1f});
                    rgb(mask,Color.red(c),Color.green(c),Color.blue(c));
                    step++;
                    delay=pace(speed,960,260);
                    break;
                }
                case FADE: {
                    hue=(hue+2f)%360; // smaller increments for smoother transitions
                    int c=Color.HSVToColor(new float[]{hue,.95f,1f});
                    rgb(mask,Color.red(c),Color.green(c),Color.blue(c));
                    delay=pace(speed,270,150);
                    break;
                }
                case LIGHTNING: {
                    if(burst<=0) {
                        rgb(mask,0,0,0);
                        burst=4+random.nextInt(4);
                        delay=850+random.nextInt(1700);
                    } else {
                        boolean bright=(burst%2)==0;
                        rgb(mask,bright?245:0,bright?248:0,bright?255:0);
                        burst--;
                        delay=180+random.nextInt(100);
                    }
                    break;
                }
                case CANDLE: {
                    // Soft amber flicker, deliberately avoiding white LED-like flashes.
                    float glow=(float)((Math.sin(step++*.57)+1d)*.5d);
                    float level=.64f+.25f*glow+.11f*random.nextFloat();
                    if(random.nextInt(18)==0) level*=.76f;
                    int rr=clamp(Math.round(255*level),0,255);
                    int gg=clamp(Math.round((89+random.nextInt(38))*level),0,155);
                    int bb=random.nextInt(5);
                    rgb(mask,rr,gg,bb);
                    delay=pace(speed,480,260)+random.nextInt(55);
                    break;
                }
                case OCEAN: {
                    float wave=(float)((Math.sin(step++ * .11)+1)*.5);
                    rgb(mask,(int)(8+18*wave),(int)(75+115*wave),(int)(175+80*wave));
                    delay=pace(speed,340,180);
                    break;
                }
                case SUNSET: {
                    float wave=(float)((Math.sin(step++ * .075)+1)*.5);
                    rgb(mask,255,(int)(48+95*wave),(int)(2+58*wave));
                    delay=pace(speed,390,210);
                    break;
                }
                case PULSE: {
                    float wave=(float)((Math.sin(step++ * .24)+1)*.5);
                    float strength=.12f+.88f*wave;
                    rgb(mask,(int)(userR*strength),(int)(userG*strength),(int)(userB*strength));
                    delay=pace(speed,300,170);
                    break;
                }
                case TV: {
                    int base=145+random.nextInt(110);
                    rgb(mask,base,Math.min(255,base+6),Math.min(255,base+22));
                    delay=pace(speed,480,190)+random.nextInt(150);
                    break;
                }
                case NEON: {
                    float wave=(float)((Math.sin(step++*.12)+1)*.5);
                    rgb(mask,(int)(40+215*wave),(int)(210-170*wave),255);
                    delay=pace(speed,370,195);
                    break;
                }
                case AURORA: {
                    // Slowly flowing cyan / indigo / violet, no hard colour jumps.
                    double phase=step++*.047;
                    int rr=(int)(50+53*(1+Math.sin(phase))*.5);
                    int gg=(int)(50+110*(1+Math.sin(phase+.9))*.5);
                    int bb=(int)(115+125*(1+Math.sin(phase+2.1))*.5);
                    rgb(mask,rr,gg,bb);
                    delay=pace(speed,360,195);
                    break;
                }
                case BREATHING: {
                    // Warm, extremely gentle breathing light, approximately 12-second cycles.
                    double wave=(Math.sin(step++*.105-Math.PI/2)+1d)*.5d;
                    float strength=(float)(.10+.55*wave);
                    rgb(mask,Math.round(238*strength),Math.round(110*strength),Math.round(42*strength));
                    delay=pace(speed,310,200);
                    break;
                }
                case SLEEP: {
                    // 15-minute fading amber light. Finishes with OFF only for session-owned lamps.
                    long elapsed=SystemClock.uptimeMillis()-startedAt;
                    if(elapsed>=900000L){
                        for(int i=0;i<2;i++)if(owner[i]==this){
                            owner[i]=null;
                            if(lamps[i].isReady())lamps[i].off();
                        }
                        mask=0;return;
                    }
                    float left=Math.max(0f,1f-elapsed/900000f);
                    float level=left*left;
                    rgb(mask,Math.round(96*level),Math.round(28*level),Math.round(7*level));
                    delay=1100;
                    break;
                }
                case DREAM: {
                    double p=step++*.037;
                    rgb(mask,49+(int)(33*(1+Math.sin(p))*.5),
                        24+(int)(24*(1+Math.sin(p+1.6))*.5),
                        86+(int)(51*(1+Math.sin(p+2.7))*.5));
                    delay=pace(speed,430,235);
                    break;
                }
                case MOONLIGHT: {
                    double p=step++*.035;
                    double swell=(1+Math.sin(p))*.5;
                    rgb(mask,4+(int)(3*swell),9+(int)(8*swell),30+(int)(24*swell));
                    delay=pace(speed,530,270);
                    break;
                }
                case LAVA: {
                    double p=step++*.063;
                    double lava=(1+Math.sin(p))*.5;
                    rgb(mask,130+(int)(70*lava),16+(int)(76*lava),3+(int)(7*lava));
                    delay=pace(speed,470,230);
                    break;
                }
                case FOREST: {
                    double p=step++*.044;
                    double greenWave=(1+Math.sin(p))*.5;
                    double cyanWave=(1+Math.sin(p+1.6))*.5;
                    rgb(mask,7+(int)(8*cyanWave),54+(int)(90*greenWave),
                        22+(int)(48*cyanWave));
                    delay=pace(speed,490,260);
                    break;
                }
                case DUO_WAVE: {
                    hue=(hue+1.7f)%360f;
                    int a=Color.HSVToColor(new float[]{hue,.82f,.8f});
                    int b=Color.HSVToColor(new float[]{(hue+180f)%360f,.82f,.8f});
                    if((mask&3)==3){
                        rgb(1,Color.red(a),Color.green(a),Color.blue(a));
                        rgb(2,Color.red(b),Color.green(b),Color.blue(b));
                    }else rgb(mask,Color.red(a),Color.green(a),Color.blue(a));
                    delay=pace(speed,390,220);
                    break;
                }
                case CYBERPUNK:
                case SYNTHWAVE:
                case RAINBOW_FLOW:
                case PLASMA:
                case MATRIX_CODE:
                case NEON_TUNNEL:
                case ARCADE:
                case BOSS_AURA:
                case GALAXY:
                case AQUA_RIPPLE:
                case ICE_CAVE:
                case SPACE_DRIFT:
                case LOFI_NIGHT:
                case COZY_GLOW:
                case DEEP_FOCUS:
                case STARFIELD:
                case DUO_CHASE:
                case CHROMA_SPLIT:
                case NEON_RAVE:
                case LASER_SWAP:
                case TOXIC_GLOW:
                case FIRE_ICE:
                case PIXEL_PARTY:
                case ELECTRIC_STORM: {
                    renderSmoothScene();
                    delay=pace(speed,310,165);
                    break;
                }
                case BEAT_120:
                case BEAT_125:
                case BEAT_130:
                case HOUSE_CHASE:
                case TECHNO_KICK:
                case DISCO_RAINBOW:
                case EDM_DROP:
                case BASS_BOUNCE:
                case KICK_SNARE:
                case DUO_PINGPONG: {
                    delay=runMusicBeat();
                    break;
                }
                case DJ_INTRO:
                case DJ_GROOVE:
                case DJ_TRANSITION:
                case DJ_BUILD_8:
                case DJ_BUILD_16:
                case DJ_PRE_DROP:
                case DJ_DROP:
                case DJ_BREAKDOWN:
                case DJ_OUTRO:
                case DJ_DROP_FLASH:
                case DJ_STROBE_FILL:
                case DJ_LASER_CLASH:
                case DJ_OFFBEAT: {
                    delay=runDjPerformance();
                    break;
                }
                case HIPHOP_BOOM_BAP:
                case HIPHOP_TRAP_HATS:
                case HIPHOP_BOUNCE:
                case HIPHOP_CHILL:
                case HIPHOP_BREAK: {
                    delay=runHipHopBeat();
                    break;
                }
                case TRAFFIC_NEON: {
                    long ms=(SystemClock.uptimeMillis()-startedAt)%10800L;
                    // Recognisable stoplight: a long saturated colour hold, not a crossfade.
                    int col=ms<3600?0xFF0800:ms<5400?0xFFAA00:0x00F443;
                    rgb(mask,Color.red(col),Color.green(col),Color.blue(col));
                    delay=320;
                    break;
                }
                case COMET_TRAIL: {
                    long ms=SystemClock.uptimeMillis()-startedAt;
                    for(int i=0;i<2;i++){
                        int bit=1<<i;
                        if((mask&bit)==0)continue;
                        long phase=(ms+(i==0?0:1750))%3500;
                        double strength=phase<190?1d:(phase<1400?
                            .07d+.93d*Math.pow(1d-(phase-190d)/1210d,2d):.03d);
                        int c=i==0?0x00E7FF:0xFF8A00;
                        rgb(bit,(int)(Color.red(c)*strength),
                            (int)(Color.green(c)*strength),(int)(Color.blue(c)*strength));
                    }
                    delay=150;
                    break;
                }
                case HEARTBEAT_DUO: {
                    long ms=SystemClock.uptimeMillis()-startedAt;
                    for(int i=0;i<2;i++){
                        int bit=1<<i;if((mask&bit)==0)continue;
                        long phase=(ms+(i==0?0:700))%1400;
                        double strength=(phase<105||phase>=225&&phase<320)?1d:.025d;
                        rgb(bit,(int)(220*strength),(int)(13*strength),
                            (int)(60*strength));
                    }
                    delay=80;
                    break;
                }
                case SUNRISE_20: {
                    double progress=Math.min(1d,
                        (SystemClock.uptimeMillis()-startedAt)/(20d*60d*1000d));
                    float hue=(float)(10d+35d*progress);
                    float value=(float)(.035d+.83d*Math.pow(progress,1.7d));
                    int c=Color.HSVToColor(new float[]{hue,.98f-(float)(.50d*progress),value});
                    rgb(mask,Color.red(c),Color.green(c),Color.blue(c));
                    if(progress>=1d){
                        for(int i=0;i<2;i++)if(owner[i]==this)owner[i]=null;
                        mask=0;return;
                    }
                    delay=2100;
                    break;
                }
                default: return;
            }
            if(mask!=0) handler.postDelayed(this,
                    Math.max(isFastScene(kind)?15:150,delay));
        }
    }
}
