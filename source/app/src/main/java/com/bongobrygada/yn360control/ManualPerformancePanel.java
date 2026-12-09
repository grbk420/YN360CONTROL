package com.bongobrygada.yn360control;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.*;
import java.util.Arrays;
import java.util.Locale;

/** Foreground-only manual controller. A closed or cancelled deck cannot emit new lit frames. */
final class ManualPerformancePanel {
    private final Activity activity;
    private final BleLightController[] lamps;
    private final int mask;
    private final SharedPreferences prefs;
    private final MusicReactiveController music;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ManualPadEngine engine=new ManualPadEngine();
    private final int[] colors=new int[9], last={-1,-1};
    private final Button[] buttons=new Button[9];
    private AlertDialog dialog;
    private TextView state;
    private int brightness;
    private int routing=0,availableMask;
    private int padMask(int pad){return routing==0?LivePadEngine.route(pad,availableMask):routing&availableMask;}
    private boolean running;
    private final boolean[] wasEnabled=new boolean[2];
    ManualPerformancePanel(Activity activity,BleLightController l1,BleLightController l2,int mask,SharedPreferences prefs,MusicReactiveController music,int brightness){
        this.activity=activity;lamps=new BleLightController[]{l1,l2};this.mask=mask;
        this.prefs=prefs;this.music=music;
        this.brightness=Math.min(166,Math.max(20,prefs.getInt("manual_pad_brightness",brightness)));
        for(int p=0;p<9;p++)colors[p]=prefs.getInt("manual_pad_color_"+p,p==LivePadEngine.DROP?0xffffff:music.getLivePadColor(p));
        engine.setBpm(prefs.getInt("manual_pad_bpm",120));
    }
    private int dp(int d){return Math.round(d*activity.getResources().getDisplayMetrics().density);}
    private int currentAvailable(){
        int available=0;
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0&&lamps[i].isReady()&&lamps[i].isUserEnabled())available|=1<<i;
        return available;
    }
    boolean open(){
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0&&!lamps[i].isReady()){
            new AlertDialog.Builder(activity).setTitle("LIVE PERFORMANCE").setMessage("Lampa rozłączyła się. Połącz ją ponownie.").setPositiveButton("OK",null).show();
            return false;
        }
        if(mask==0)return false;
        running=true;availableMask=mask;
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
            wasEnabled[i]=lamps[i].isUserEnabled();
            lamps[i].cancelPending();lamps[i].setAdaptivePacing(true);
            // Opening the deck is explicit consent to use RGB, but never restore a lit preset.
            lamps[i].setUserEnabled(true);lamps[i].setModeRgb(0,0,0);last[i]=0;
        }
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);body.setMotionEventSplittingEnabled(true);body.setPadding(dp(12),dp(10),dp(12),dp(8));
        state=new TextView(activity);state.setText("STAGE • "+(mask==3?"AUTO DUO":"AUTO SOLO")+" • cisza świetlna");body.addView(state);
        TextView tip=new TextView(activity);tip.setText("Trzymaj = rytm. DROP narasta przez 5 s; przy dwóch lampach automatycznie przechodzi w naprzemienną falę. Puść = ciemność. Nie używaj pulsów przy nadwrażliwości na miganie.");body.addView(tip);
        Spinner route=new Spinner(activity);String[] routes={"AUTO • DUO / SOLO","L1","L2","OBIE"};
        ArrayAdapter<String> routingAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,routes);routingAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);route.setAdapter(routingAdapter);body.addView(route);
        route.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,android.view.View v,int pos,long id){if(routing!=pos){clearHeld();routing=pos;}}public void onNothingSelected(AdapterView<?> a){}});
        for(int row=0;row<3;row++){
            LinearLayout strip=new LinearLayout(activity);strip.setOrientation(LinearLayout.HORIZONTAL);strip.setMotionEventSplittingEnabled(true);body.addView(strip);
            for(int j=0;j<3;j++){
                final int pad=row*3+j;Button b=new Button(activity);buttons[pad]=b;b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);b.setText(LivePadEngine.NAMES[pad]);style(pad);
                strip.addView(b,new LinearLayout.LayoutParams(0,dp(72),1));
                final int[] pointer={-1};
                b.setOnTouchListener((v,e)->{
                    int action=e.getActionMasked(),idx=e.getActionIndex();
                    if(action==MotionEvent.ACTION_DOWN){
                        int target=padMask(pad);if(target==0){Toast.makeText(activity,"Wybrana lampa niedostępna • wybierz AUTO",Toast.LENGTH_SHORT).show();return true;}
                        pointer[0]=e.getPointerId(idx);v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);v.setAlpha(.65f);engine.pressRouted(pad,target,SystemClock.uptimeMillis());render();return true;
                    }
                    if(action==MotionEvent.ACTION_CANCEL||(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP)&&e.getPointerId(idx)==pointer[0]){
                        pointer[0]=-1;engine.release(pad);v.setPressed(false);v.setAlpha(1f);render();return true;
                    }
                    return true;
                });
                // Accessibility activation is a bounded single hit; actual touch stays strictly held.
                b.setOnClickListener(v->{if(!running)return;engine.pressRouted(pad,padMask(pad),SystemClock.uptimeMillis());render();ui.postDelayed(()->{engine.release(pad);render();},220);});
            }
        }
        TextView level=new TextView(activity);level.setText("Jasność: "+Math.round(brightness*100/255f)+"%");body.addView(level);
        SeekBar slider=new SeekBar(activity);slider.setMax(166);slider.setProgress(brightness);body.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){brightness=progress;level.setText("Jasność: "+Math.round(progress*100/255f)+"%");if(user){prefs.edit().putInt("manual_pad_brightness",progress).apply();render();}}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}
        });
        TextView tempo=new TextView(activity);int bpm=prefs.getInt("manual_pad_bpm",120);tempo.setText("Tempo: "+bpm+" BPM");body.addView(tempo);
        SeekBar speed=new SeekBar(activity);speed.setMax(60);speed.setProgress(Math.max(0,Math.min(60,bpm-60)));body.addView(speed);
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int progress,boolean user){int v=60+progress;engine.setBpm(v);tempo.setText("Tempo: "+v+" BPM");if(user)prefs.edit().putInt("manual_pad_bpm",v).apply();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        Button edit=new Button(activity);edit.setAllCaps(false);edit.setText("Kolory padów");body.addView(edit);edit.setOnClickListener(v->{clearHeld();editColors();});
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);scroll.addView(body);
        dialog=new AlertDialog.Builder(activity).setTitle("LIVE PERFORMANCE 3.0 • STAGE").setView(scroll).setPositiveButton("Zakończ",null).create();
        dialog.setOnDismissListener(d->close());
        dialog.setOnKeyListener((d,key,event)->{if(key==android.view.KeyEvent.KEYCODE_BACK){clearHeld();}return false;});
        dialog.show();ui.post(tick);return true;
    }
    private void style(int pad){
        int c=pad==8?0xff303039:0xff000000|colors[pad];Button b=buttons[pad];b.setBackgroundTintList(ColorStateList.valueOf(c));
        int l=((c>>16)&255)*299+((c>>8)&255)*587+(c&255)*114;b.setTextColor(l>145000?0xff15151b:0xffffffff);
    }
    private void editColors(){
        new AlertDialog.Builder(activity).setTitle("Kolor pada").setItems(Arrays.copyOf(LivePadEngine.NAMES,8),(d,p)->{
            EditText input=new EditText(activity);input.setSingleLine(true);input.setText(String.format(Locale.US,"#%06X",colors[p]));
            new AlertDialog.Builder(activity).setTitle(LivePadEngine.NAMES[p]+" • HEX RGB").setView(input)
                .setPositiveButton("Zapisz",(dd,w)->{
                    String value=input.getText().toString().trim().replace("#","");
                    if(!value.matches("[0-9a-fA-F]{6}")){Toast.makeText(activity,"Wpisz 6 znaków HEX",Toast.LENGTH_SHORT).show();return;}
                    save(p,Integer.parseInt(value,16));
                }).setNeutralButton("Domyślny",(dd,w)->save(p,p==LivePadEngine.DROP?0xffffff:LivePadEngine.DEFAULTS[p])).setNegativeButton("Anuluj",null).show();
        }).setNegativeButton("Zamknij",null).show();
    }
    private void save(int p,int c){colors[p]=c;prefs.edit().putInt("manual_pad_color_"+p,c).apply();style(p);}
    private final Runnable tick=new Runnable(){public void run(){if(!running)return;render();if(running)ui.postDelayed(this,100);}};
    private void clearHeld(){engine.clear();for(Button b:buttons)if(b!=null){b.setPressed(false);b.setAlpha(1f);}render();}
    private void render(){
        if(!running)return;
        int available=currentAvailable();
        if(available==0){close();Toast.makeText(activity,"Utracono połączenie • MANUAL zatrzymany",Toast.LENGTH_SHORT).show();return;}
        if(available!=availableMask){
            // Require a new gesture after a disconnect rather than unexpectedly moving a held light to another fixture.
            engine.clear();availableMask=available;routing=0;
            for(Button b:buttons)if(b!=null){b.setPressed(false);b.setAlpha(1f);}
            Toast.makeText(activity,"Zmiana połączenia • puść pady i zagraj ponownie",Toast.LENGTH_SHORT).show();
        }
        long now=SystemClock.uptimeMillis();
        for(int i=0;i<2;i++)if((availableMask&(1<<i))!=0){
            int rgb=engine.frame(i,brightness,colors,now);
            if(rgb==last[i])continue;
            if(rgb==0)lamps[i].setModeRgb(0,0,0); // prioritise release; clear stale colour frames
            else lamps[i].sceneRgb((rgb>>16)&255,(rgb>>8)&255,rgb&255);
            last[i]=rgb;
        }
        if(state!=null){long held=engine.dropHeldMs(now);String s=(availableMask==3?"DUO":"SOLO")+" • "+(held<0?"MANUAL":held<5000?"DROP BUILD "+Math.min(100,held/50)+"%":"DROP PEAK");
            for(int i=0;i<2;i++)if((availableMask&(1<<i))!=0)s+="  • L"+(i+1)+(last[i]==0?" ciemna":" aktywna");state.setText(s); }
    }
    void close(){
        if(!running)return;
        running=false;ui.removeCallbacksAndMessages(null);engine.clear();
        for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
            lamps[i].cancelPending();lamps[i].setAdaptivePacing(false);
            if(lamps[i].isReady()&&lamps[i].isUserEnabled()){
                if(wasEnabled[i])lamps[i].setModeRgb(0,0,0);else lamps[i].off();
            }
        }
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
    }
}
