package com.bongobrygada.yn360control;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;
import java.util.Collections;

final class ShowDirectorPanel {
    interface Deck {
        boolean start(ShowEngine.Config show,int mask);
        String status(int mask);
        String action(int mask,ShowEngine.Action action);
        void stop(int mask);
    }
    private final Activity a;private final Deck deck;private final SharedPreferences prefs;
    private static final String DB="darklab_shows_v124";
    ShowDirectorPanel(Activity a,Deck deck){this.a=a;this.deck=deck;prefs=a.getSharedPreferences("yn360",Activity.MODE_PRIVATE);}
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private LinearLayout box(){LinearLayout b=new LinearLayout(a);b.setOrientation(LinearLayout.VERTICAL);b.setPadding(dp(18),dp(10),dp(18),dp(14));return b;}
    private TextView label(LinearLayout b,String s){TextView t=new TextView(a);t.setText(s);t.setTextSize(13);t.setPadding(0,dp(7),0,dp(3));b.addView(t);return t;}
    private Button btn(LinearLayout b,String s,Runnable run){Button v=new Button(a);v.setAllCaps(false);v.setText(s);v.setOnClickListener(x->run.run());b.addView(v);return v;}
    private ScrollView scroll(LinearLayout b){ScrollView v=new ScrollView(a);v.addView(b);return v;}
    private Spinner pick(LinearLayout b,String caption,String[] entries){label(b,caption);Spinner s=new Spinner(a);ArrayAdapter<String> ad=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,entries);ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(ad);b.addView(s);return s;}
    private SeekBar slider(LinearLayout b,String title,int min,int max,int value){
        TextView t=label(b,title+": "+value);SeekBar s=new SeekBar(a);s.setMax(max-min);s.setProgress(value-min);b.addView(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean u){t.setText(title+": "+(v+min));}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        return s;
    }
    private String target(int mask){return mask==3?"OBIE":mask==1?"L1":"L2";}
    void open(int mask){
        new AlertDialog.Builder(a).setTitle("SHOW DIRECTOR • "+target(mask)).setItems(new String[]{"Stwórz / wczytaj pokaz","Steruj aktywnym pokazem"},(d,i)->{if(i==0)editor(mask);else player(mask);}).setNegativeButton("Zamknij",null).show();
    }
    private void player(int mask){
        LinearLayout b=box();TextView state=label(b,deck.status(mask));state.setTextSize(17);
        label(b,"Sterowanie programową osią czasu. Pauza zamraża aktualne światło; nie gasi lamp. Zamknięcie panelu nie zatrzymuje pokazu.");
        for(ShowEngine.Action action:ShowEngine.Action.values()){
            String title=action==ShowEngine.Action.NEXT?"Następna sekcja":action==ShowEngine.Action.PREVIOUS?"Poprzednia sekcja":action==ShowEngine.Action.RESTART?"Od początku":"Pauza / wznów";
            btn(b,title,()->{String error=deck.action(mask,action);if(error!=null)Toast.makeText(a,error,Toast.LENGTH_SHORT).show();state.setText(deck.status(mask));});
        }
        btn(b,"STOP • zatrzymaj wybrane",()->{deck.stop(mask);state.setText(deck.status(mask));});
        AlertDialog d=new AlertDialog.Builder(a).setTitle("SHOW LIVE • "+target(mask)).setView(scroll(b)).setNegativeButton("Zamknij",null).create();
        Handler handler=new Handler(Looper.getMainLooper());
        Runnable poll=new Runnable(){public void run(){if(!d.isShowing())return;state.setText(deck.status(mask));handler.postDelayed(this,250);}};
        d.setOnDismissListener(x->handler.removeCallbacks(poll));d.show();handler.post(poll);
    }
    private JSONObject read(){try{return new JSONObject(prefs.getString(DB,"{}"));}catch(Exception e){return new JSONObject();}}
    private void fail(Exception e){Toast.makeText(a,e.getMessage()==null?"Nieprawidłowy pokaz":e.getMessage(),Toast.LENGTH_LONG).show();}
    private void save(ShowEngine.Config cfg){
        try{
            JSONObject data=new JSONObject();JSONArray list=new JSONArray();for(ShowEngine.Section s:cfg.sections)list.put(new JSONArray().put(s.stage.ordinal()).put(s.bars));
            data.put("bpm",cfg.bpm).put("level",cfg.level).put("palette",cfg.palette).put("loop",cfg.loop).put("sections",list);
            Runnable write=()->{try{JSONObject db=read();if(db.length()>=100&&!db.has(cfg.name))throw new IllegalArgumentException("Limit 100 pokazów");db.put(cfg.name,data);prefs.edit().putString(DB,db.toString()).apply();Toast.makeText(a,"Zapisano: "+cfg.name,Toast.LENGTH_SHORT).show();}catch(Exception e){fail(e);}};
            if(read().has(cfg.name))new AlertDialog.Builder(a).setTitle("Nadpisać "+cfg.name+"?").setPositiveButton("Zapisz",(d,w)->write.run()).setNegativeButton("Anuluj",null).show();else write.run();
        }catch(Exception e){fail(e);}
    }
    private void editor(int mask){
        LinearLayout b=box();label(b,"Cel: "+target(mask)+". Automatyczny pokaz liczony w taktach 4/4. Tempo ustawiasz ręcznie; nie pobieramy muzyki. Wbudowane sceny używają całych lamp.");
        label(b,"Nazwa pokazu");EditText name=new EditText(a);name.setSingleLine(true);name.setText(ShowEngine.PRESETS[0]);b.addView(name);
        SeekBar bpm=slider(b,"Tempo (BPM)",60,160,125),level=slider(b,"Maksymalna jasność (%)",1,65,40);
        Spinner palette=pick(b,"Kolorystyka",ShowEngine.PALETTES);
        CheckBox loop=new CheckBox(a);loop.setText("Zapętlaj pokaz");loop.setChecked(true);b.addView(loop);
        ArrayList<ShowEngine.Section> sections=new ArrayList<>(ShowEngine.template(0));
        LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);b.addView(list);
        TextView total=label(b,"");
        Runnable[] refresh=new Runnable[1];
        refresh[0]=()->{
            list.removeAllViews();int bars=0;
            for(int i=0;i<sections.size();i++){int index=i;ShowEngine.Section section=sections.get(i);bars+=section.bars;
                label(list,(i+1)+". "+section.stage+" • "+section.bars+" taktów");
                LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);list.addView(row);
                for(String cmd:new String[]{"Edytuj","↑","↓","×"}){
                    Button v=new Button(a);v.setAllCaps(false);v.setText(cmd);v.setMinWidth(0);v.setMinimumWidth(0);row.addView(v,new LinearLayout.LayoutParams(0,-2,"Edytuj".equals(cmd)?2:1));
                    v.setEnabled(!("↑".equals(cmd)&&index==0||"↓".equals(cmd)&&index==sections.size()-1||"×".equals(cmd)&&sections.size()==1));
                    v.setOnClickListener(x->{if("Edytuj".equals(cmd))edit(section,s->{sections.set(index,s);refresh[0].run();});
                        else if("↑".equals(cmd)){Collections.swap(sections,index,index-1);refresh[0].run();}
                        else if("↓".equals(cmd)){Collections.swap(sections,index,index+1);refresh[0].run();}
                        else if(sections.size()>1){sections.remove(index);refresh[0].run();}});
                }
            }
            total.setText(sections.size()+" sekcji • "+bars+" taktów");
        };
        refresh[0].run();
        btn(b,"Wczytaj gotowy pokaz",()->new AlertDialog.Builder(a).setTitle("Pokazy klubowe").setItems(ShowEngine.PRESETS,(d,i)->{sections.clear();sections.addAll(ShowEngine.template(i));name.setText(ShowEngine.PRESETS[i]);bpm.setProgress(new int[]{125,140,124,138,122}[i]-60);palette.setSelection(new int[]{0,2,1,3,2}[i]);refresh[0].run();}).show());
        btn(b,"＋ Dodaj sekcję",()->{if(sections.size()>=16){Toast.makeText(a,"Maks. 16 sekcji",Toast.LENGTH_SHORT).show();return;}edit(new ShowEngine.Section(ShowEngine.Stage.GROOVE,4),s->{sections.add(s);refresh[0].run();});});
        java.util.function.Supplier<ShowEngine.Config> config=()->{
            String title=name.getText().toString().trim();if(title.isEmpty()||title.length()>60)throw new IllegalArgumentException("Nazwa: 1–60 znaków");
            return new ShowEngine.Config(title,sections,bpm.getProgress()+60,level.getProgress()+1,palette.getSelectedItemPosition(),loop.isChecked());
        };
        btn(b,"Zapisz pokaz",()->{try{save(config.get());}catch(Exception e){fail(e);}});
        btn(b,"Moje pokazy",()->{
            ArrayList<String> names=new ArrayList<>();read().keys().forEachRemaining(names::add);Collections.sort(names);if(names.isEmpty()){Toast.makeText(a,"Brak zapisów",Toast.LENGTH_SHORT).show();return;}
            new AlertDialog.Builder(a).setTitle("Moje pokazy").setItems(names.toArray(new String[0]),(d,n)->{
                String key=names.get(n);new AlertDialog.Builder(a).setTitle(key).setItems(new String[]{"Wczytaj do edycji","Usuń"},(w,i)->{
                    if(i==1){new AlertDialog.Builder(a).setTitle("Usunąć "+key+"?").setPositiveButton("Usuń",(dia,idx)->{JSONObject db=read();db.remove(key);prefs.edit().putString(DB,db.toString()).apply();}).setNegativeButton("Anuluj",null).show();return;}
                    try{JSONObject data=read().getJSONObject(key);JSONArray arr=data.getJSONArray("sections");ArrayList<ShowEngine.Section> loaded=new ArrayList<>();
                        for(int j=0;j<Math.min(16,arr.length());j++){JSONArray v=arr.getJSONArray(j);loaded.add(new ShowEngine.Section(ShowEngine.Stage.values()[StudioEngine.clamp(v.getInt(0),0,5)],v.getInt(1)));}
                        if(loaded.isEmpty())throw new IllegalArgumentException("Pusty pokaz");
                        sections.clear();sections.addAll(loaded);name.setText(key);bpm.setProgress(StudioEngine.clamp(data.getInt("bpm"),60,160)-60);level.setProgress(StudioEngine.clamp(data.getInt("level"),1,65)-1);palette.setSelection(StudioEngine.clamp(data.getInt("palette"),0,ShowEngine.COLORS.length-1));loop.setChecked(data.optBoolean("loop",true));refresh[0].run();
                    }catch(Exception e){fail(e);}
                }).show();
            }).setNegativeButton("Zamknij",null).show();
        });
        label(b,"Płynne pulsy i zmiany nasycenia; brak twardego stroboskopu. Nie używaj pulsującego światła przy nadwrażliwości na błyski. Pokaz zastąpi wybrane efekty.");
        AlertDialog d=new AlertDialog.Builder(a).setTitle("SHOW CREATOR").setView(scroll(b)).setPositiveButton("Start",null).setNegativeButton("Zamknij",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{ShowEngine.Config cfg=config.get();if(deck.start(cfg,mask)){d.dismiss();player(mask);}}catch(Exception e){fail(e);}});
    }
    private void edit(ShowEngine.Section s,java.util.function.Consumer<ShowEngine.Section> done){
        LinearLayout b=box();Spinner stage=pick(b,"Sekcja",new String[]{"INTRO","GROOVE","BUILD","DROP","BREAK","OUTRO"});stage.setSelection(s.stage.ordinal());
        SeekBar bars=slider(b,"Takty",1,32,s.bars);
        new AlertDialog.Builder(a).setTitle("Sekcja pokazu").setView(b).setPositiveButton("Zapisz",(d,w)->done.accept(new ShowEngine.Section(ShowEngine.Stage.values()[stage.getSelectedItemPosition()],bars.getProgress()+1))).setNegativeButton("Anuluj",null).show();
    }
}
