package com.bongobrygada.yn360control;

import android.bluetooth.*;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Arrays;
import java.util.ArrayDeque;
import java.util.UUID;

public class BleLightController {
    public static final UUID SERVICE_UUID = UUID.fromString("f000aa60-0451-4000-b000-000000000000");
    public static final UUID SEND_UUID = UUID.fromString("f000aa61-0451-4000-b000-000000000000");
    public static final UUID NOTIFY_UUID=UUID.fromString("f000aa63-0451-4000-b000-000000000000");
    private static final UUID CCC_UUID=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Context context;
    private boolean adaptivePacing=false;
    private int paceMs=145, stableWrites=0, droppedFrames=0, responseTimeouts=0;
    private long lastAcceptedAt=0,writeStartedAt=0,firstAcceptedAt=0;
    private int measuredAccepted=0,measuredErrors=0,ackSamples=0;
    private double meanAckMs=0;
    private int notificationCount=0;
    private String notificationLog="Brak powiadomień";
    private boolean notificationReady=false;
    private Yn360Status observedStatus;
    private long observedAt=0;
    private boolean querySent=false;
    private byte[] lastSceneFrame;
    private Yn360RgbFeedback.Channels rgbObserved,lastRgbTx;
    private long rgbObservedAt,rgbTxAt;
    private final Yn360RgbFeedback.Capture rgbCapture=new Yn360RgbFeedback.Capture();
    private final Yn360RgbProfile.Monitor rgbMonitor=new Yn360RgbProfile.Monitor();
    public synchronized String rgbMonitorReport(){
        return (ready?"Połączona":"Rozłączona")+" • "+(notificationReady?"AA63 aktywne":"brak AA63")+"\n"+rgbObservationLine()+"\n"+rgbMonitor.report(SystemClock.elapsedRealtime());
    }
    public synchronized void beginRgbProbe(String profile,int steps){rgbCapture.begin(SystemClock.elapsedRealtime(),profile,steps);}
    public synchronized void endRgbProbe(boolean completed){rgbCapture.finish(SystemClock.elapsedRealtime(),completed);}
    public synchronized String rgbProbeReport(){return rgbCapture.report(SystemClock.elapsedRealtime());}
    private void clearRgbObservation(){endRgbProbe(false);rgbObserved=null;lastRgbTx=null;rgbObservedAt=rgbTxAt=0;rgbMonitor.clear();}
    private String rgbObservationLine(){
        long now=SystemClock.elapsedRealtime();
        String rx=rgbObserved==null?"F0 A1: brak rozpoznanego odczytu":
            "F0 A1 (mapa RBG → RGB): "+rgbObserved.values()+" • "+rgbObserved.dominant()+" • raw "+rgbObserved.rawOrder()+" • "+Math.max(0,(now-rgbObservedAt)/1000)+" s temu";
        String tx=lastRgbTx==null?"Ostatni TX RGB: brak":
            "Ostatni TX RGB (przyjęty przez Android): "+lastRgbTx.values()+" • "+Math.max(0,(now-rgbTxAt)/1000)+" s temu";
        return rx+"\n"+tx;
    }
    public synchronized void setAdaptivePacing(boolean enabled){
        if(adaptivePacing!=enabled){adaptivePacing=enabled;paceMs=145;stableWrites=0;lastSceneFrame=null;}
    }
    public synchronized void resetPerformance(){
        firstAcceptedAt=0;measuredAccepted=0;measuredErrors=0;
        droppedFrames=0;responseTimeouts=0;ackSamples=0;meanAckMs=0;
        paceMs=145;stableWrites=0;lastSceneFrame=null;lastAcceptedAt=0;
    }
    public synchronized long lastAcceptedTimestamp(){return lastAcceptedAt;}
    /** Query only on explicit request; does not alter the user's power gate or lamp settings. */
    public synchronized boolean requestDeviceStatus(){
        if(!ready||!notificationReady||send==null)return false;
        querySent=true;observedStatus=null;observedAt=0;
        writeMode(Yn360Status.query());return true;
    }
    private String observedStatusLine(){
        if(observedStatus==null)return querySent?"Stan bieli: brak poprawnej odpowiedzi na zapytanie":"Stan bieli: naciśnij Odczytaj stan";
        return "Stan bieli zgłoszony przez lampę: "+(observedStatus.whiteOn?"ON":"OFF")+" • CH "+observedStatus.channel+
            " • zimna "+observedStatus.cool+"/99 • ciepła "+observedStatus.warm+"/99 • "+Math.max(0,(SystemClock.elapsedRealtime()-observedAt)/1000)+" s temu";
    }
    public synchronized String performanceReport(){
        long span=lastAcceptedAt-firstAcceptedAt;
        double hz=measuredAccepted>1&&span>0?(measuredAccepted-1)*1000d/span:0;
        return String.format(java.util.Locale.US,
            "Tryb: %s • odstęp: %d ms\nPrzyjęte przez Android: %d • %.1f ramek/s (z przerwami)\nBłędy: %d • timeout ACK: %d • pominięte stare ramki: %d\nŚredni czas ACK: %s\nAA63: %s • %d powiadomień\n%s",
            adaptivePacing?"adaptacyjny":"standardowy",paceMs,measuredAccepted,hz,measuredErrors,responseTimeouts,droppedFrames,
            ackSamples==0?"brak prób":String.format(java.util.Locale.US,"%.1f ms (%d prób)",meanAckMs,ackSamples),
            notificationReady?"subskrypcja aktywna":"brak subskrypcji",notificationCount,notificationLog+"\n"+observedStatusLine()+"\n"+rgbObservationLine()+"\n"+rgbMonitor.report(SystemClock.elapsedRealtime()));
    }
    private void congestion(){measuredErrors++;stableWrites=0;paceMs=Math.min(300,paceMs+25);}
    private void acceptedFrame(byte[] data){
        long now=SystemClock.elapsedRealtime();lastAcceptedAt=now;
        if(measuredAccepted++==0)firstAcceptedAt=now;
        Yn360RgbFeedback.Channels rgb=Yn360RgbFeedback.command(data);
        if(rgb!=null){lastRgbTx=rgb;rgbTxAt=now;rgbCapture.transmit(rgb,now);}
        // AE33 is read-only. Other accepted writes invalidate previous RGB comparisons.
        if(!Arrays.equals(data,Yn360Status.query())){
            rgbMonitor.controlWrite(rgb,now);
            if(rgb==null){lastRgbTx=null;rgbTxAt=0;}
        }
    }
    private void recordNotification(byte[] value){
        if(value==null)return;
        notificationCount++;
        Yn360Status decoded=Yn360Status.parse(value);
        if(decoded!=null){observedStatus=decoded;observedAt=SystemClock.elapsedRealtime();}
        Yn360RgbFeedback.Channels rgb=Yn360RgbFeedback.parse(value);
        if(rgb!=null){rgbObserved=rgb;rgbObservedAt=SystemClock.elapsedRealtime();rgbCapture.receive(rgb,rgbObservedAt);rgbMonitor.receive(rgb,rgbObservedAt);}
        StringBuilder line=new StringBuilder();
        for(int i=0;i<Math.min(value.length,24);i++)line.append(String.format(java.util.Locale.US,"%02X ",value[i]&255));
        String[] old=notificationLog.split("\n");
        notificationLog=notificationCount+" • "+line.toString().trim();
        for(int i=0;i<Math.min(3,old.length);i++)if(!old[i].equals("Brak powiadomień"))notificationLog+="\n"+old[i];
    }

    private volatile BluetoothGatt gatt;
    private BluetoothGattCharacteristic send;
    private volatile boolean ready = false;
    // App-session safety gate: only explicit power ON enables colour/mode commands.
    private volatile boolean userEnabled=false;
    private volatile boolean turboStrobe=false;
    private volatile int acceptedWrites=0;
    private volatile int ackWrites=0;
    private volatile int callbackWrites=0;
    private volatile int noResponseWrites=0;
    private volatile int responseWrites=0;
    private volatile int characteristicProps=0;
    private volatile int lastWriteType=0; // 1=no response, 2=response
    private volatile int lastRequestCode=-1;
    private volatile String lastPacket="—";
    private volatile boolean preferResponse=false;
    private volatile int whiteChannel=1;
    private volatile int failedWrites=0;
    private volatile int lastGattStatus=-1;
    private volatile String lastCommand="—";
    private volatile String lastConnection="Rozłączona";
    private final Listener listener;
    private final Handler io = new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    private boolean writing = false;
    private int inFlightId = 0;
    private boolean inFlightNoResponse = false;
    private boolean inFlightFailed=false;
    private int retryFailures = 0;
    private final ArrayDeque<byte[]> priorityQueue = new ArrayDeque<>();
    private long generation = 0;
    private volatile String deviceAddress;
    public synchronized String connectionAddress(){return gatt==null?null:deviceAddress;}
    private byte[] lastLitPacket = new byte[]{(byte)0xAE,(byte)0xAA,0x01,50,45,0x56};

    public interface Listener { void onState(String state); }
    public BleLightController(Context c, Listener l) { context = c; listener = l; }
    public boolean isReady(){ return ready; }
    public boolean isUserEnabled(){return userEnabled;}
    public void setUserEnabled(boolean enabled){userEnabled=enabled;}
    /** Faster pacing is only used with no-response writes while turbo is active. */
    public synchronized void setTurboStrobe(boolean enabled){turboStrobe=enabled; if(enabled)queue.clear();}
    public void setWhiteChannel(int channel){ if(channel>=1 && channel<=8)whiteChannel=channel; }
    public int getWhiteChannel(){return whiteChannel;}
    public synchronized void setPreferResponse(boolean prefer){preferResponse=prefer;}
    public boolean canUseResponse(){return (characteristicProps&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0;}
    public boolean canUseNoResponse(){return (characteristicProps&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0;}
    private String availableWriteTypes(){
        if(!ready)return "brak";
        String response=canUseResponse()?"WRITE":"";
        String nr=canUseNoResponse()?"WRITE_NO_RESPONSE":"";
        return response+(response.length()>0&&nr.length()>0?" + ":"")+nr;
    }
    /**
     * Passive capability survey for the owner's own lamp. It reads the GATT
     * service table already discovered by Android; no writes, reads, or
     * undocumented opcodes are sent to the device.
     * A writable GATT characteristic does NOT prove per-LED addressing.
     */
    public synchronized String gattCapabilityReport(){
        if(gatt==null || !ready)return "Niepołączona • połącz lampę i spróbuj ponownie";
        StringBuilder report=new StringBuilder("Usługi Bluetooth (bez wysyłania komend):\n");
        int serviceCount=0,characteristicCount=0,extraWritable=0;
        try{
            for(BluetoothGattService service:gatt.getServices()){
                if(++serviceCount>24){report.append("... więcej usług pominięto\n");break;}
                report.append("• Usługa ").append(service.getUuid()).append("\n");
                for(BluetoothGattCharacteristic characteristic:service.getCharacteristics()){
                    if(++characteristicCount>80){report.append("... więcej charakterystyk pominięto\n");break;}
                    int props=characteristic.getProperties();
                    boolean write=(props&(BluetoothGattCharacteristic.PROPERTY_WRITE|
                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))!=0;
                    boolean read=(props&BluetoothGattCharacteristic.PROPERTY_READ)!=0;
                    boolean notify=(props&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|
                        BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0;
                    if(write && !characteristic.getUuid().equals(SEND_UUID))extraWritable++;
                    report.append("   ").append(characteristic.getUuid()).append(" [")
                        .append(write?"W ":"").append(read?"R ":"")
                        .append(notify?"N":"").append("]\n");
                }
            }
        }catch(Exception e){
            report.append("Odczyt listy nieudany: ").append(e.getClass().getSimpleName()).append("\n");
        }
        report.append("Dodatkowe kanały zapisu: ").append(extraWritable).append("\n");
        report.append("UWAGA: same UUID nie potwierdzają sterowania pojedynczym LED. ")
            .append("Nie wykonano żadnych nieznanych poleceń.");
        return report.toString();
    }

    public String debugSnapshot(){
        String address=deviceAddress==null?"nieprzypisana":deviceAddress.substring(Math.max(0,deviceAddress.length()-8));
        String writeMode=lastWriteType==1?"BEZ POTWIERDZENIA":lastWriteType==2?"Z POTWIERDZENIEM":"brak zapisu";
        return (ready?"GOTOWA":"NIEPOŁĄCZONA")+" • "+address+" • CCT CH"+whiteChannel+"\n"
            +"Cechy GATT: 0x"+Integer.toHexString(characteristicProps).toUpperCase(java.util.Locale.US)
            +" ("+availableWriteTypes()+")\n"
            +"Tryb ostatniego zapisu: "+writeMode+" • wymuszaj ACK: "+(preferResponse?"TAK":"NIE")+"\n"
            +"Przyjęte żądania: "+acceptedWrites+"  zapis z ACK: "+responseWrites+"  bez ACK: "+noResponseWrites+"\n"
            +"Callbacki: "+callbackWrites+"  ACK w trybie WRITE: "+ackWrites+"  błędy: "+failedWrites+"\n"
            +"Ostatnia ramka: "+lastPacket+" • zwrot Android: "+lastRequestCode+" • GATT: "+lastGattStatus+"\n"
            +lastConnection;
    }

    @SuppressWarnings("MissingPermission")
    public synchronized void connect(BluetoothDevice device) {
        disconnect();
        deviceAddress=device.getAddress();
        lastLitPacket=new byte[]{(byte)0xAE,(byte)0xAA,0x01,50,45,0x56};
        String stored=context.getSharedPreferences("yn360",Context.MODE_PRIVATE)
            .getString("last_lit_"+deviceAddress,null);
        if(stored!=null && stored.length()==12){
            try{
                byte[] previous=new byte[6];
                for(int i=0;i<6;i++) previous[i]=(byte)Integer.parseInt(stored.substring(i*2,i*2+2),16);
                if((previous[0]&0xFF)==0xAE && (previous[5]&0xFF)==0x56 &&
                   ((previous[1]&0xFF)==0xA1||(previous[1]&0xFF)==0xAA)) lastLitPacket=previous;
            }catch(Exception ignored){}
        }
        lastConnection="Łączenie";
        listener.onState("Łączenie: " + safeName(device));
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE);
    }

    @SuppressWarnings("MissingPermission")
    public synchronized void disconnect(){
        generation++;
        adaptivePacing=false;notificationReady=false;lastSceneFrame=null;observedStatus=null;querySent=false;clearRgbObservation();
        deviceAddress=null;
        ready = false;userEnabled=false;turboStrobe=false; send = null; characteristicProps=0; queue.clear(); priorityQueue.clear(); writing=false; inFlightId++;
        lastConnection="Rozłączona";
        if(gatt != null){ try{gatt.disconnect();}catch(Exception ignored){} try{gatt.close();}catch(Exception ignored){} gatt = null; }
    }

    public synchronized void cancelPending(){
        generation++;
        queue.clear();
        priorityQueue.clear();
        lastSceneFrame=null;
    }

    private String safeName(BluetoothDevice d){
        try { String n=d.getName(); return (n==null?d.getAddress():n+" • "+d.getAddress()); } catch(Exception e){ return d.getAddress(); }
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            if(g!=gatt)return;
            lastGattStatus=status;
            if(status==BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                lastConnection="Połączona, szukam kanału sterowania";
                listener.onState("Połączono, wykrywam usługę…");
                g.discoverServices();
            } else if(newState==BluetoothProfile.STATE_DISCONNECTED || status!=BluetoothGatt.GATT_SUCCESS){
                synchronized(BleLightController.this){
                    if(g!=gatt)return;
                    notificationReady=false;adaptivePacing=false;lastSceneFrame=null;observedStatus=null;querySent=false;clearRgbObservation();
                    ready=false;userEnabled=false;turboStrobe=false;send=null;characteristicProps=0;queue.clear();priorityQueue.clear();writing=false;inFlightId++;generation++;
                }
                synchronized(BleLightController.this){if(g==gatt){gatt=null;deviceAddress=null;try{g.close();}catch(Exception ignored){}}}
                lastConnection="Rozłączona (GATT "+status+")";
                listener.onState(lastConnection);
            }
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int status){
            if(g!=gatt || status!=BluetoothGatt.GATT_SUCCESS){listener.onState("Błąd wykrywania usług");return;}
            BluetoothGattService s=g.getService(SERVICE_UUID);
            if(s==null){ disconnect();listener.onState("To nie jest kompatybilna lampa YN360"); return; }
            send=s.getCharacteristic(SEND_UUID);
            if(send==null){ disconnect();listener.onState("Brak kanału sterowania YN360"); return; }
            characteristicProps=send.getProperties();
            // Standard GATT notification subscription only. No undocumented lamp opcodes.
            synchronized(BleLightController.this){
                BluetoothGattCharacteristic n=s.getCharacteristic(NOTIFY_UUID);
                BluetoothGattDescriptor d=n==null?null:n.getDescriptor(CCC_UUID);
                notificationCount=0;notificationLog="Brak powiadomień";observedStatus=null;querySent=false;clearRgbObservation();observedAt=0;
                resetPerformance();
                try{
                    if(d!=null && (n.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0 && g.setCharacteristicNotification(n,true)){
                        boolean ok;
                        if(Build.VERSION.SDK_INT>=33)ok=g.writeDescriptor(d,BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)==BluetoothStatusCodes.SUCCESS;
                        else{d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);ok=g.writeDescriptor(d);}
                        if(ok){io.postDelayed(()->completeDiscovery(g,false),1600);return;}
                    }
                }catch(Exception ignored){}
                completeDiscovery(g,false);
            }
        }
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){
            if(g==gatt&&d.getUuid().equals(CCC_UUID))completeDiscovery(g,status==BluetoothGatt.GATT_SUCCESS);
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
            synchronized(BleLightController.this){if(g==gatt&&c.getUuid().equals(NOTIFY_UUID))recordNotification(c.getValue());}
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){
            synchronized(BleLightController.this){if(g==gatt&&c.getUuid().equals(NOTIFY_UUID))recordNotification(value);}
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status){
            final int ticket;
            final boolean waitResponse;
            synchronized(BleLightController.this){
                if(g!=gatt)return;
                callbackWrites++;
                lastGattStatus=status;
                waitResponse=writing && !inFlightNoResponse;
                ticket=inFlightId;
                if(status==BluetoothGatt.GATT_SUCCESS){
                    if(waitResponse){ackWrites++;long latency=Math.max(0,SystemClock.elapsedRealtime()-writeStartedAt);
                        meanAckMs=(meanAckMs*ackSamples+latency)/(++ackSamples);
                    }
                }else{
                    failedWrites++;inFlightFailed=true;congestion();
                    lastConnection="Błąd zapisu GATT "+status;
                    listener.onState(lastConnection);
                }
            }
            if(waitResponse)io.postDelayed(()->finishWrite(ticket,false),adaptivePacing?Math.max(30,paceMs-(int)Math.min(paceMs,meanAckMs)):60);
        }
    };

    private synchronized void completeDiscovery(BluetoothGatt g,boolean notified){
        if(g!=gatt||ready||send==null)return;
        notificationReady=notified;ready=true;
        lastConnection="Gotowa, kanał GATT znaleziony";
        listener.onState("Gotowa ✓");
    }
    private synchronized void writeScene(byte[] data){
        if(!ready||!userEnabled)return;
        if(!adaptivePacing){write(data);return;}
        if(Arrays.equals(lastSceneFrame,data))return;
        lastSceneFrame=data.clone();
        droppedFrames+=queue.size();queue.clear();queue.offerLast(data.clone());drain();
    }
    public synchronized void write(byte[] data){
        if(!ready || gatt==null || send==null) return;
        // A fast strobe must not build a long FIFO of obsolete ON/OFF frames.
        if(turboStrobe && canUseNoResponse() && !preferResponse)queue.clear();
        else while(queue.size()>4)queue.pollFirst();
        queue.offerLast(data.clone());
        drain();
    }

    /** Direct mode change: clear obsolete color frames and prioritize newest CCT/RGB. */
    public synchronized void writeMode(byte[] data){
        if(!ready || gatt==null || send==null)return;
        queue.clear();
        priorityQueue.clear();
        priorityQueue.offerLast(data.clone());
        lastSceneFrame=null;
        drain();
    }

    private synchronized void finishWrite(int ticket,boolean timedOut){
        if(!writing || ticket!=inFlightId) return;
        writing=false;
        if(timedOut&&!inFlightNoResponse){responseTimeouts++;congestion();}
        else if(adaptivePacing&&!inFlightFailed&&++stableWrites>=10){paceMs=Math.max(85,paceMs-5);stableWrites=0;}
        retryFailures=0;
        drain();
    }

    @SuppressWarnings("MissingPermission")
    private synchronized void drain(){
        if(writing || !ready || gatt==null || send==null || (queue.isEmpty() && priorityQueue.isEmpty())) return;
        boolean prioritized=!priorityQueue.isEmpty();
        byte[] data=prioritized?priorityQueue.pollFirst():queue.pollFirst();
        lastCommand=String.format(java.util.Locale.US,"%02X",data[1]&255);
        int props=send.getProperties();
        boolean supportsResponse=(props&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0;
        boolean supportsNoResponse=(props&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0;
        if(!supportsResponse && !supportsNoResponse){
            failedWrites++;
            lastConnection="Brak możliwości zapisu GATT";
            listener.onState(lastConnection);
            return;
        }
        // Prefer response only when explicitly enabled AND supported.
        boolean noResponse=supportsNoResponse && !(preferResponse && supportsResponse);
        int type=noResponse?BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        lastWriteType=type;
        lastPacket=String.format(java.util.Locale.US,"%02X %02X %02X %02X %02X %02X",
            data[0]&255,data[1]&255,data[2]&255,data[3]&255,data[4]&255,data[5]&255);
        int ticket=++inFlightId;
        writing=true;
        inFlightFailed=false;
        writeStartedAt=SystemClock.elapsedRealtime();
        inFlightNoResponse=noResponse;
        boolean accepted=false;
        lastRequestCode=-1;
        try{
            if(Build.VERSION.SDK_INT>=33) {
                lastRequestCode=gatt.writeCharacteristic(send,data,type);
                accepted=lastRequestCode==BluetoothStatusCodes.SUCCESS;
            }else{
                send.setWriteType(type);
                send.setValue(data);
                accepted=gatt.writeCharacteristic(send);
                lastRequestCode=accepted?0:-1;
            }
        }catch(Exception ignored){lastRequestCode=-2;}
        if(!accepted){
            failedWrites++;congestion();
            lastConnection="Android odmówił zapisu";
            writing=false;
            if(adaptivePacing&&!prioritized){lastSceneFrame=null;droppedFrames++;}
            else if(retryFailures++<5)priorityQueue.offerFirst(data);
            io.postDelayed(this::drain,180);
            return;
        }
        acceptedWrites++;acceptedFrame(data);
        if(noResponse)noResponseWrites++;else responseWrites++;
        if(noResponse){
            // No-response writes have no guaranteed completion callback.
            io.postDelayed(()->finishWrite(ticket,false),adaptivePacing?paceMs:(turboStrobe?60:145));
        }else{
            // Recover from a missing BLE callback rather than permanently freezing this lamp.
            io.postDelayed(()->finishWrite(ticket,true),1100);
        }
    }

    // YN360 protocol: 0xA3 is the actual OFF instruction (NOT 0xEE).
    // Bluetooth stays alive while the LEDs are switched off.
    public void off(){ userEnabled=false;writeMode(new byte[]{(byte)0xAE,(byte)0xA3,0,0,0,0x56}); }
    public void turnOn(){userEnabled=true;writeMode(lastLitPacket.clone()); }

    private void remember(byte[] packet){
        lastLitPacket=packet.clone();
        if(deviceAddress==null)return;
        StringBuilder hex=new StringBuilder(12);
        for(byte b:packet) hex.append(String.format(java.util.Locale.US,"%02X",b&255));
        context.getSharedPreferences("yn360",Context.MODE_PRIVATE).edit()
            .putString("last_lit_"+deviceAddress,hex.toString()).apply();
    }

    /** Animated RGB frame: do not persist dozens of frames per second to SharedPreferences. */
    public void sceneRgb(int r,int g,int b){
        if(!userEnabled)return;
        byte[] packet=new byte[]{(byte)0xAE,(byte)0xA1,
            (byte)clamp255(r),(byte)clamp255(g),(byte)clamp255(b),0x56};
        writeScene(packet);
    }

    /** Frame animation of the two white LED populations; never persisted. */
    public void sceneWhite(int cool,int warm){
        if(!userEnabled)return;
        byte[] packet=new byte[]{(byte)0xAE,(byte)0xAA,(byte)whiteChannel,
            (byte)clamp99(cool),(byte)clamp99(warm),0x56};
        writeScene(packet);
    }

    /** Respect the owner’s established CCT workaround for Lamp 2 in adaptive scenes. */
    public void sceneAdaptiveWhite(int cool,int warm,boolean isLamp2){
        if(isLamp2&&context.getSharedPreferences("yn360",Context.MODE_PRIVATE).getBoolean("cct_rgb_fallback_2",false)){
            float total=Math.min(99,cool+warm),fraction=total<=0?0:cool/(float)(cool+warm),level=total/99f;
            sceneRgb(Math.round((255-28*fraction)*level),Math.round((149+90*fraction)*level),Math.round((80+175*fraction)*level));
        }else sceneWhite(cool,warm);
    }

    public void rgb(int r,int g,int b){
        if(!userEnabled)return;
        int rr=clamp255(r),gg=clamp255(g),bb=clamp255(b);
        byte[] packet=new byte[]{(byte)0xAE,(byte)0xA1,(byte)rr,(byte)gg,(byte)bb,0x56};
        if(rr+gg+bb>0 && !turboStrobe) remember(packet); // Do not replace remembered colour with strobe flashes.
        write(packet);
    }
    public void white(int cool,int warm){
        if(!userEnabled)return;
        int c=clamp99(cool),w=clamp99(warm);
        byte[] packet=new byte[]{(byte)0xAE,(byte)0xAA,(byte)whiteChannel,(byte)c,(byte)w,0x56};
        if(c+w>0)remember(packet);
        write(packet);
    }
    public void setModeRgb(int r,int g,int b){
        if(!userEnabled)return;
        int rr=clamp255(r),gg=clamp255(g),bb=clamp255(b);
        byte[] packet=new byte[]{(byte)0xAE,(byte)0xA1,(byte)rr,(byte)gg,(byte)bb,0x56};
        if(rr+gg+bb>0)remember(packet);
        writeMode(packet);
    }
    public void setModeWhite(int cool,int warm){
        if(!userEnabled)return;
        int c=clamp99(cool),w=clamp99(warm);
        byte[] packet=new byte[]{(byte)0xAE,(byte)0xAA,(byte)whiteChannel,(byte)c,(byte)w,0x56};
        if(c+w>0)remember(packet);
        writeMode(packet);
    }
    private int clamp255(int v){ return Math.max(0,Math.min(255,v)); }
    private int clamp99(int v){ return Math.max(0,Math.min(99,v)); }
}
