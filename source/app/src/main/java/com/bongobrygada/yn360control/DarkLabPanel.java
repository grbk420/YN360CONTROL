package com.bongobrygada.yn360control;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Practical builders: local edits never send a command until Apply or Start. */
final class DarkLabPanel {
    interface RoomLauncher { boolean apply(DarkLabEngine.Room room,String name,int mask); }
    interface FlashLauncher { boolean start(DarkLabEngine.Flash flash,String name,int mask); }
    private final Activity a;
    private final SharedPreferences prefs;
    private final RoomLauncher roomLauncher;
    private final FlashLauncher flashLauncher;
    DarkLabPanel(Activity a,RoomLauncher roomLauncher,FlashLauncher flashLauncher){
        this.a=a;this.roomLauncher=roomLauncher;this.flashLauncher=flashLauncher;
        prefs=a.getSharedPreferences("yn360",Activity.MODE_PRIVATE);
    }
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private LinearLayout box(){LinearLayout b=new LinearLayout(a);b.setOrientation(LinearLayout.VERTICAL);b.setPadding(dp(18),dp(10),dp(18),dp(14));return b;}
    private TextView label(LinearLayout b,String text){TextView v=new TextView(a);v.setText(text);v.setTextSize(13);v.setTextColor(0xFFCFD8EE);v.setPadding(0,dp(8),0,dp(4));b.addView(v);return v;}
    private Button btn(LinearLayout b,String s,Runnable run){Button v=new Button(a);v.setText(s);v.setAllCaps(false);v.setOnClickListener(x->run.run());b.addView(v);return v;}
    private EditText name(LinearLayout b,String value){label(b,"Nazwa własnego presetu");EditText e=new EditText(a);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);e.setText(value);b.addView(e);return e;}
    private ScrollView scroll(LinearLayout b){ScrollView v=new ScrollView(a);v.addView(b);return v;}
    private SeekBar slider(LinearLayout b,String title,int min,int max,int value,Consumer<Integer> changed){
        TextView l=label(b,title+": "+value);SeekBar s=new SeekBar(a);s.setMax(max-min);s.setProgress(value-min);b.addView(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){int n=progress+min;l.setText(title+": "+n);changed.accept(n);}
            public void onStartTrackingTouch(SeekBar bar){} public void onStopTrackingTouch(SeekBar bar){}
        });return s;
    }
    private static String target(int mask){return mask==3?"OBIE LAMPY":mask==1?"LAMPA 1":"LAMPA 2";}
    private void fail(Exception e){Toast.makeText(a,e.getMessage()==null?"Nieprawidłowe dane":e.getMessage(),Toast.LENGTH_LONG).show();}
    private JSONObject read(String key){try{return new JSONObject(prefs.getString(key,"{}"));}catch(Exception e){return new JSONObject();}}
    private String validName(EditText name){String s=name.getText().toString().trim();if(s.isEmpty()||s.length()>60)throw new IllegalArgumentException("Nazwa: 1–60 znaków");return s;}
    private void save(String storage,EditText field,Supplier<JSONObject> payload){
        try{
            String name=validName(field);JSONObject value=payload.get();
            Runnable write=()->{try{JSONObject db=read(storage);if(db.length()>=100&&!db.has(name))throw new IllegalArgumentException("Limit 100 presetów");db.put(name,value);prefs.edit().putString(storage,db.toString()).apply();Toast.makeText(a,"Zapisano: "+name,Toast.LENGTH_SHORT).show();}catch(Exception e){fail(e);}};
            if(read(storage).has(name))new AlertDialog.Builder(a).setTitle("Nadpisać "+name+"?").setPositiveButton("Zapisz", (d,w)->write.run()).setNegativeButton("Anuluj",null).show();else write.run();
        }catch(Exception e){fail(e);}
    }
    private void library(String storage,EditText title,Consumer<JSONObject> load){
        JSONObject db=read(storage);ArrayList<String> names=new ArrayList<>();db.keys().forEachRemaining(names::add);Collections.sort(names);
        if(names.isEmpty()){Toast.makeText(a,"Brak własnych zapisów",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(a).setTitle("Twoje presety").setItems(names.toArray(new String[0]),(d,n)->{
            String key=names.get(n);new AlertDialog.Builder(a).setTitle(key).setItems(new String[]{"Wczytaj do edycji","Usuń"},(di,i)->{
                if(i==0){try{load.accept(read(storage).getJSONObject(key));title.setText(key);}catch(Exception e){fail(e);}}
                else new AlertDialog.Builder(a).setTitle("Usunąć "+key+"?").setPositiveButton("Usuń",(x,w)->{JSONObject current=read(storage);current.remove(key);prefs.edit().putString(storage,current.toString()).apply();}).setNegativeButton("Anuluj",null).show();
            }).show();
        }).setNegativeButton("Zamknij",null).show();
    }
    private JSONObject json(int... values){
        try{JSONArray ar=new JSONArray();for(int v:values)ar.put(v);return new JSONObject().put("values",ar);}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    private int[] values(JSONObject json,int n){
        try{JSONArray ar=json.getJSONArray("values");if(ar.length()!=n)throw new IllegalArgumentException("Nieprawidłowy preset");int[] v=new int[n];for(int i=0;i<n;i++)v[i]=ar.getInt(i);return v;}catch(JSONException e){throw new IllegalArgumentException("Nieprawidłowy preset",e);}
    }

    private final class ColorControl {
        int value,level;
        final ColorPaletteView wheel; final TextView preview;final SeekBar brightness;
        ColorControl(LinearLayout b,String name,int color,int level,boolean withBrightness){
            value=color&0xffffff;this.level=level;
            TextView title=label(b,name);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            wheel=new ColorPaletteView(a);b.addView(wheel,new LinearLayout.LayoutParams(-1,dp(160)));
            preview=label(b,"");preview.setGravity(Gravity.CENTER);preview.setPadding(dp(8),dp(10),dp(8),dp(10));
            wheel.setOnColorChangedListener((r,g,bl)->{value=Color.rgb(r,g,bl)&0xffffff;refresh();});
            brightness=withBrightness?slider(b,"Jasność (%)",0,100,level,n->{this.level=n;refresh();}):null;
            set(color,level);
        }
        void set(int color,int level){value=color&0xffffff;this.level=StudioEngine.clamp(level,0,100);wheel.setColor(Color.red(value),Color.green(value),Color.blue(value));if(brightness!=null)brightness.setProgress(this.level);refresh();}
        void refresh(){
            StudioEngine.Frame f=StudioEngine.Frame.rgb(value,level);
            GradientDrawable bg=new GradientDrawable();bg.setColor(Color.rgb(f.r,f.g,f.b));bg.setCornerRadius(dp(10));bg.setStroke(dp(1),0xFF77819C);
            preview.setBackground(bg);preview.setText(String.format(Locale.US,"#%06X • %d%%",value,level));
            preview.setTextColor(f.r*299+f.g*587+f.b*114>145000?Color.BLACK:Color.WHITE);
        }
    }
    private LinearLayout pair(LinearLayout parent){
        LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);parent.addView(row);return row;
    }
    private LinearLayout column(LinearLayout row,boolean second){
        LinearLayout col=new LinearLayout(a);col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(second)p.leftMargin=dp(8);row.addView(col,p);return col;
    }
    void room(int mask){
        LinearLayout b=box();label(b,"Cel: "+target(mask)+". Edytujesz osobno L1 i L2; zapis nie zmienia lamp. Zastosuj wysyła ustawienie tylko do wybranego celu.");
        EditText n=name(b,"Mój pokój");
        String[] presetNames={"Sunset • bursztyn / róż","Cinema • granat / fiolet","Lo-fi • turkus / fiolet","Night • czerwienie","Focus • chłodne RGB","Club • neon"};
        int[][] presets={{0xFF8A30,0xCE4C94,45,22},{0x183EFF,0x8B34DD,15,12},{0x26CBB5,0x7045EF,32,28},
            {0xFF2C1A,0xC52631,7,5},{0xBBDFFF,0xE2F0FF,65,55},{0x00C9FF,0xCE29FF,60,55}};
        LinearLayout row=pair(b);ColorControl left=new ColorControl(column(row,false),"LAMPA 1",presets[0][0],presets[0][2],true),
            right=new ColorControl(column(row,true),"LAMPA 2",presets[0][1],presets[0][3],true);
        btn(b,"Wybierz gotowy nastrój",()->new AlertDialog.Builder(a).setTitle("Room Studio • nastroje").setItems(presetNames,(d,i)->{int[] p=presets[i];left.set(p[0],p[2]);right.set(p[1],p[3]);n.setText(presetNames[i]);}).show());
        btn(b,"Skopiuj L1 → L2",()->right.set(left.value,left.level));
        btn(b,"Zamień strony",()->{int c=left.value,l=left.level;left.set(right.value,right.level);right.set(c,l);});
        btn(b,"Zapisz własny preset",()->save("darklab_rooms_v123",n,()->json(left.value,right.value,left.level,right.level)));
        btn(b,"Moje zapisane pokoje",()->library("darklab_rooms_v123",n,o->{int[] v=values(o,4);left.set(v[0],v[2]);right.set(v[1],v[3]);}));
        AlertDialog d=new AlertDialog.Builder(a).setTitle("ROOM STUDIO • własne światło").setView(scroll(b)).setPositiveButton("Zastosuj",null).setNegativeButton("Zamknij",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{if(roomLauncher.apply(new DarkLabEngine.Room(left.value,right.value,left.level,right.level),validName(n),mask))d.dismiss();}catch(Exception e){fail(e);}});
    }

    private final class BeatRow {
        final ToggleButton[] buttons=new ToggleButton[8];int mask;
        BeatRow(LinearLayout parent,String name,int initial){
            label(parent,name);LinearLayout row=pair(parent);
            for(int i=0;i<8;i++){final int index=i;ToggleButton t=new ToggleButton(a);buttons[i]=t;t.setTextOn(""+(i+1));t.setTextOff(""+(i+1));t.setMinWidth(0);t.setMinimumWidth(0);t.setPadding(0,0,0,0);
                t.setContentDescription(name+" krok "+(i+1));row.addView(t,new LinearLayout.LayoutParams(0,dp(44),1));
                t.setOnCheckedChangeListener((button,checked)->{if(checked)mask|=1<<index;else mask&=~(1<<index);t.setBackgroundTintList(ColorStateList.valueOf(checked?0xFF7C4BD4:0xFF303A54));});
            }set(initial);
        }
        void set(int value){mask=value&255;for(int i=0;i<8;i++){boolean on=(mask&(1<<i))!=0;buttons[i].setChecked(on);buttons[i].setText(""+(i+1));buttons[i].setBackgroundTintList(ColorStateList.valueOf(on?0xFF7C4BD4:0xFF303A54));}}
    }
    void flash(int mask){
        LinearLayout b=box();label(b,"Cel: "+target(mask)+". Osiem kroków rytmu, osobno dla obu lamp. Fioletowy krok = puls, ciemny = delikatne tło. BPM jest tempem programu, nie pomiarem optycznego sync.");
        EditText n=name(b,"Mój rytm");
        int[] bpm={100},power={35};SeekBar tempo=slider(b,"Tempo (BPM)",40,120,bpm[0],v->bpm[0]=v);
        SeekBar strength=slider(b,"Szczyt jasności (%)",1,65,power[0],v->power[0]=v);
        LinearLayout row=pair(b);ColorControl left=new ColorControl(column(row,false),"LAMPA 1",0x33C5FF,100,false),
            right=new ColorControl(column(row,true),"LAMPA 2",0xE73AFF,100,false);
        Spinner style=new Spinner(a);ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,new String[]{"Soft pulse • płynny","Accent • krótsze uderzenie"});adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);style.setAdapter(adapter);label(b,"Kształt pulsu");b.addView(style);
        BeatRow l=new BeatRow(b,"L1 • 8 uderzeń",0x55),r=new BeatRow(b,"L2 • 8 uderzeń",0xAA);
        String[] patterns={"Razem • każdy beat","Ping pong • na zmianę","Break • 1, 2, 5, 6","Kick / offbeat • 1,5 i 3,7","Build • gęściej pod koniec"};
        int[][] masks={{255,255},{0x55,0xAA},{0x33,0x33},{0x11,0x44},{0xD1,0xE2}};
        btn(b,"Wczytaj układ rytmu",()->new AlertDialog.Builder(a).setTitle("8-krokowe sekwencje").setItems(patterns,(d,i)->{l.set(masks[i][0]);r.set(masks[i][1]);n.setText(patterns[i]);}).show());
        btn(b,"Zapisz własną sekwencję",()->save("darklab_flash_v123",n,()->json(left.value,right.value,bpm[0],power[0],l.mask,r.mask,style.getSelectedItemPosition())));
        btn(b,"Moje zapisane rytmy",()->library("darklab_flash_v123",n,o->{int[] v=values(o,7);left.set(v[0],100);right.set(v[1],100);tempo.setProgress(StudioEngine.clamp(v[2],40,120)-40);strength.setProgress(StudioEngine.clamp(v[3],1,65)-1);l.set(v[4]);r.set(v[5]);style.setSelection(StudioEngine.clamp(v[6],0,1));}));
        label(b,"Uwaga: pulsujące światło. Nie używaj przy nadwrażliwości na błyski. Limit 120 BPM i 65% jasności; bez twardych, szybkich stroboskopów.");
        AlertDialog d=new AlertDialog.Builder(a).setTitle("FLASH STUDIO • sequencer").setView(scroll(b)).setPositiveButton("Uruchom",null).setNegativeButton("Zamknij",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            if(((mask&1)==0||l.mask==0)&&((mask&2)==0||r.mask==0))throw new IllegalArgumentException("Zaznacz co najmniej jeden krok dla wybranej lampy");
            String title=validName(n);DarkLabEngine.Flash f=new DarkLabEngine.Flash(left.value,right.value,power[0],bpm[0],l.mask,r.mask,style.getSelectedItemPosition());
            new AlertDialog.Builder(a).setTitle("Uruchomić pulsowanie?").setMessage("Wybrane lampy będą pulsować według Twojej sekwencji. Zatrzymasz ją w Dark Lab przyciskiem STOP lub w powiadomieniu.")
                .setPositiveButton("Start",(x,w)->{if(flashLauncher.start(f,title,mask))d.dismiss();}).setNegativeButton("Anuluj",null).show();
        }catch(Exception e){fail(e);}});
    }
}
