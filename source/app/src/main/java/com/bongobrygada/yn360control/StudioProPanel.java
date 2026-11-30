package com.bongobrygada.yn360control;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** User-facing controls for software-only Pro scenes, in the existing Dark Studio UI. */
final class StudioProPanel {
    interface Launcher { void start(StudioEngine.Program program,String name,boolean both); }
    private final Activity a;private final Launcher launcher;private final SharedPreferences prefs;
    private final java.util.function.IntConsumer musicAdaptive;
    private final ArrayList<StudioEngine.Step> steps=new ArrayList<>();
    StudioProPanel(Activity activity,Launcher start,java.util.function.IntConsumer music){a=activity;launcher=start;musicAdaptive=music;
        prefs=a.getSharedPreferences("yn360",Activity.MODE_PRIVATE);}
    private LinearLayout box(){LinearLayout b=new LinearLayout(a);b.setOrientation(LinearLayout.VERTICAL);b.setPadding(dp(18),dp(10),dp(18),dp(12));return b;}
    private int dp(int x){return Math.round(x*a.getResources().getDisplayMetrics().density);}
    private void label(LinearLayout b,String s){TextView v=new TextView(a);v.setText(s);v.setTextSize(13);v.setPadding(0,dp(8),0,dp(3));b.addView(v);}
    private EditText field(LinearLayout b,String prompt,String value,boolean numeric){label(b,prompt);EditText e=new EditText(a);e.setSingleLine(true);e.setText(value);e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT);b.addView(e);return e;}
    private Spinner pick(LinearLayout b,String prompt,String[] values){label(b,prompt);Spinner s=new Spinner(a);ArrayAdapter<String> ad=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,values);ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(ad);b.addView(s);return s;}
    private Button btn(LinearLayout b,String name,Runnable r){Button x=new Button(a);x.setText(name);x.setAllCaps(false);x.setOnClickListener(v->r.run());b.addView(x);return x;}
    private ScrollView scroll(LinearLayout b){ScrollView s=new ScrollView(a);s.addView(b);return s;}
    private int integer(EditText e,int min,int max){int x=Integer.parseInt(e.getText().toString().trim());if(x<min||x>max)throw new IllegalArgumentException("Zakres: "+min+"–"+max);return x;}
    private int color(EditText e){String s=e.getText().toString().trim();if(s.startsWith("#"))s=s.substring(1);if(!s.matches("[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Podaj kolor jako 6 cyfr HEX, np. 20D9FF");return Integer.parseInt(s,16);}
    private String hex(int x){return String.format(java.util.Locale.US,"%06X",x&0xffffff);}
    private void fail(Exception x){Toast.makeText(a,x.getMessage()==null?"Nieprawidłowe dane":x.getMessage(),Toast.LENGTH_LONG).show();}
    private void action(AlertDialog dialog,Runnable run){dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{run.run();dialog.dismiss();}catch(Exception e){fail(e);}});}
    void duo(){
        LinearLayout b=box();label(b,"Obie lampy muszą być połączone i ręcznie włączone. Offset zmienia fazę Lampy 2.");
        Spinner style=pick(b,"Animacja",new String[]{"Fala • niezależne kolory","Crossfade • zamiana kolorów","Chase • płynny puls"});
        EditText left=field(b,"Kolor L1 (HEX)","2D66FF",false),right=field(b,"Kolor L2 (HEX)","DA278D",false);
        EditText period=field(b,"Pełny cykl (ms, 1000–30000)","4000",true),offset=field(b,"Przesunięcie startu L2 (ms)","2000",true),level=field(b,"Jasność (%)","65",true);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("DUO ENGINE PRO").setView(scroll(b)).setPositiveButton("Uruchom",null).setNegativeButton("Anuluj",null).create();d.show();
        action(d,()->{int p=integer(period,1000,30000),o=integer(offset,0,30000);
            launcher.start(new StudioEngine.Program(StudioEngine.Mode.DUO,null,true,p,o,color(left),color(right),integer(level,0,100),style.getSelectedItemPosition()),"DUO Engine Pro",true);});
    }
    void adaptive(){
        LinearLayout b=box();label(b,"Tryb dobowy aktualizuje ciepłą/chłodną biel według czasu telefonu. Nastroje używają statycznych kolorów. Muzyka wymaga mikrofonu.");
        Spinner style=pick(b,"Tryb",new String[]{"Doba • automatyczna biel","Relaks • ciepły nastrój","Focus • chłodny nastrój","Muzyka • Melodic Techno LIVE"});
        EditText level=field(b,"Maksymalna jasność (%)","70",true);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("ADAPTIVE LIGHTING").setView(scroll(b)).setPositiveButton("Uruchom",null).setNegativeButton("Anuluj",null).create();d.show();
        action(d,()->{int v=integer(level,0,100);int m=style.getSelectedItemPosition();if(m==3){musicAdaptive.accept(v);return;}
            launcher.start(new StudioEngine.Program(StudioEngine.Mode.ADAPTIVE,null,true,1000,0,0,0,v,m),"Adaptive Lighting",false);});
    }
    private JSONArray encode(){JSONArray out=new JSONArray();for(StudioEngine.Step s:steps){JSONArray j=new JSONArray();j.put(s.left).put(s.right).put(s.levelLeft).put(s.levelRight).put(s.durationMs).put(s.fadeMs);out.put(j);}return out;}
    private JSONObject saved(){try{return new JSONObject(prefs.getString("studio_scenes_v119","{}"));}catch(Exception e){return new JSONObject();}}
    private void load(JSONObject db,String name) throws JSONException{
        JSONArray ar=db.getJSONObject(name).getJSONArray("steps");ArrayList<StudioEngine.Step> list=new ArrayList<>();
        for(int i=0;i<Math.min(32,ar.length());i++){JSONArray s=ar.getJSONArray(i);list.add(new StudioEngine.Step(s.getInt(0),s.getInt(1),s.getInt(2),s.getInt(3),s.getInt(4),s.getInt(5)));}
        steps.clear();steps.addAll(list);
    }
    void creator(){
        if(steps.isEmpty()){
            steps.add(new StudioEngine.Step(0x244DFF,0xC9218D,65,65,2500,1200));
            steps.add(new StudioEngine.Step(0xEE6D22,0x1CDBCB,55,55,2500,1500));
        }
        LinearLayout b=box();label(b,"Każdy krok ma osobny kolor i jasność L1/L2. Fade oznacza czas przejścia od poprzedniego kroku. Wybierz cel lampy na głównym ekranie.");
        EditText name=field(b,"Nazwa sceny","Moja scena",false);
        CheckBox loop=new CheckBox(a);loop.setText("Zapętlaj scenę");loop.setChecked(true);b.addView(loop);
        LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);b.addView(list);
        Runnable refresh=()->{list.removeAllViews();int start=0;
            for(int i=0;i<steps.size();i++){final int index=i;StudioEngine.Step s=steps.get(i);
                label(list,String.format(java.util.Locale.US,"%d.  %.1f–%.1f s  •  fade %.1f s",i+1,start/1000f,(start+s.durationMs)/1000f,s.fadeMs/1000f));start+=s.durationMs;
                TextView l=new TextView(a);l.setText("L1 #"+hex(s.left)+"  •  "+s.levelLeft+"%");l.setTextColor(0xFF000000|s.left);l.setTextSize(15);list.addView(l);
                TextView r=new TextView(a);r.setText("L2 #"+hex(s.right)+"  •  "+s.levelRight+"%");r.setTextColor(0xFF000000|s.right);r.setTextSize(15);list.addView(r);
                LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);list.addView(row);
                Button edit=new Button(a);edit.setText("Edytuj");row.addView(edit,new LinearLayout.LayoutParams(0,-2,2));
                Button up=new Button(a);up.setText("↑");row.addView(up,new LinearLayout.LayoutParams(0,-2,1));up.setEnabled(i>0);
                Button down=new Button(a);down.setText("↓");row.addView(down,new LinearLayout.LayoutParams(0,-2,1));down.setEnabled(i<steps.size()-1);
                Button del=new Button(a);del.setText("×");row.addView(del,new LinearLayout.LayoutParams(0,-2,1));
                edit.setOnClickListener(v->editStep(index,()->refreshList.run()));up.setOnClickListener(v->{Collections.swap(steps,index,index-1);refreshList.run();});down.setOnClickListener(v->{Collections.swap(steps,index,index+1);refreshList.run();});
                del.setOnClickListener(v->{if(steps.size()>1){steps.remove(index);refreshList.run();}});del.setEnabled(steps.size()>1);
            }
        };refreshList=refresh;refresh.run();
        btn(b,"＋ Dodaj krok",()->{if(steps.size()>=32){Toast.makeText(a,"Maks. 32 kroki",Toast.LENGTH_SHORT).show();return;}editStep(-1,refresh);});
        btn(b,"Zapisz scenę",()->{try{String key=name.getText().toString().trim();if(key.isEmpty()||key.length()>60)throw new IllegalArgumentException("Nazwa: 1–60 znaków");
            JSONObject db=saved();JSONObject scene=new JSONObject();scene.put("loop",loop.isChecked()).put("steps",encode());db.put(key,scene);prefs.edit().putString("studio_scenes_v119",db.toString()).apply();Toast.makeText(a,"Zapisano: "+key,Toast.LENGTH_SHORT).show();}catch(Exception e){fail(e);}});
        btn(b,"Wczytaj / usuń zapisaną scenę",()->{JSONObject db=saved();ArrayList<String> names=new ArrayList<>();db.keys().forEachRemaining(names::add);Collections.sort(names);if(names.isEmpty()){Toast.makeText(a,"Brak zapisanych scen",Toast.LENGTH_SHORT).show();return;}
            new AlertDialog.Builder(a).setTitle("Zapisane sceny").setItems(names.toArray(new String[0]),(di,n)->{String k=names.get(n);new AlertDialog.Builder(a).setTitle(k).setItems(new String[]{"Wczytaj","Usuń"},(d,x)->{if(x==0){try{load(db,k);name.setText(k);loop.setChecked(db.getJSONObject(k).optBoolean("loop",true));refresh.run();}catch(Exception e){fail(e);}}else new AlertDialog.Builder(a).setTitle("Usunąć scenę "+k+"?").setPositiveButton("Usuń",(z,w)->{db.remove(k);prefs.edit().putString("studio_scenes_v119",db.toString()).apply();}).setNegativeButton("Anuluj",null).show();}).show();}).show();});
        AlertDialog d=new AlertDialog.Builder(a).setTitle("SCENE CREATOR • Timeline").setView(scroll(b)).setPositiveButton("Odtwórz",null).setNegativeButton("Zamknij",null).create();d.show();
        action(d,()->launcher.start(new StudioEngine.Program(StudioEngine.Mode.TIMELINE,steps,loop.isChecked(),1000,0,0,0,100,0),name.getText().toString(),false));
    }
    private Runnable refreshList;
    private void editStep(int index,Runnable refresh){
        StudioEngine.Step s=index<0?new StudioEngine.Step(0x2277FF,0xFF3377,60,60,3000,1000):steps.get(index);
        LinearLayout b=box();EditText l=field(b,"L1 kolor HEX",hex(s.left),false),r=field(b,"L2 kolor HEX",hex(s.right),false),
            ll=field(b,"L1 jasność (%)",String.valueOf(s.levelLeft),true),rl=field(b,"L2 jasność (%)",String.valueOf(s.levelRight),true),
            duration=field(b,"Czas kroku w ms (500–60000)",String.valueOf(s.durationMs),true),fade=field(b,"Fade w ms (0–czas kroku)",String.valueOf(s.fadeMs),true);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Krok sceny").setView(scroll(b)).setPositiveButton("Zapisz",null).setNegativeButton("Anuluj",null).create();d.show();
        action(d,()->{int t=integer(duration,500,60000);StudioEngine.Step next=new StudioEngine.Step(color(l),color(r),integer(ll,0,100),integer(rl,0,100),t,integer(fade,0,t));if(index<0)steps.add(next);else steps.set(index,next);refresh.run();});
    }
}
