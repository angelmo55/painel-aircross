package br.com.garagemts7;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.location.Location;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.ContactsContract;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.WindowManager;
import android.widget.*;
import java.text.Normalizer;
import java.util.*;

final class DriveCenter {
    private static final int CONTACT=511, VOICE=512;
    private final MainActivity host;
    private final SharedPreferences store;
    final DriveAudio audio;
    final DriveMap map;
    final DriveProjection projection;
    private TextToSpeech speaker;
    private boolean speakingReady;
    private String smsRecipient;

    DriveCenter(MainActivity host,SharedPreferences store){
        this.host=host;this.store=store;
        audio=new DriveAudio(host,store);map=new DriveMap(host);projection=new DriveProjection(host);
    }

    void show(){
        host.driveMenu("Central Drive",
            new String[]{"Mapa integrado","Central multimídia","Telefone","Comandos de voz","Tela externa","Estado da central","Brilho"},
            ()->map.show(null),audio::show,this::phone,()->voice(null),projection::show,this::status,this::brightness);
    }

    void resume(){applyBrightness();projection.resume();}
    void pause(){projection.pause();}
    void tick(){map.tick();}
    void close(){audio.close();map.close();projection.close();if(speaker!=null)speaker.shutdown();}

    void speak(String text){
        if(!store.getBoolean("drive_voice_reply",true))return;
        if(speaker==null){
            speaker=new TextToSpeech(host,status->host.runOnUiThread(()->{
                if(status==TextToSpeech.SUCCESS&&speaker!=null&&!host.isDestroyed()){
                    speakingReady=speaker.setLanguage(Locale.forLanguageTag("pt-BR"))>=0;
                    if(speakingReady)speak(text);
                }
            }));
        } else if(speakingReady)speaker.speak(text,TextToSpeech.QUEUE_FLUSH,null,"garagem");
    }

    private void status(){
        Location fix=host.driveFix();
        BatteryManager battery=host.getSystemService(BatteryManager.class);
        int percent=battery==null?-1:battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        android.net.ConnectivityManager net=host.getSystemService(android.net.ConnectivityManager.class);
        android.net.Network network=net==null?null:net.getActiveNetwork();
        android.net.NetworkCapabilities caps=network==null?null:net.getNetworkCapabilities(network);
        String internet=caps==null?"Sem rede ativa":caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi"
                :caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)?"Rede móvel":"Rede conectada";
        String text="Rede: "+internet+"\nBateria da central: "+(percent<0||percent>100?"indisponível":percent+"%")
                +"\nGPS: "+(fix==null?"Sem posição válida":String.format(Locale.US,"%.5f, %.5f · ±%.0f m",
                fix.getLatitude(),fix.getLongitude(),fix.getAccuracy()));
        if(fix!=null&&fix.hasBearing()) {
            String[] compass={"N","NE","L","SE","S","SO","O","NO"};
            int dir=Math.round(fix.getBearing()/45f)%8;
            text+="\nRumo GPS: "+compass[dir]+" · "+Math.round(fix.getBearing())+"°";
        }
        host.driveMessage("Estado da central",text);
    }

    private void brightness(){
        LinearLayout layout=host.driveColumn();
        TextView value=host.driveLabel("");
        layout.addView(value);
        SeekBar slider=new SeekBar(host);
        slider.setMax(80);
        slider.setProgress(Math.max(0,store.getInt("drive_brightness",70)-20));
        slider.setContentDescription("Brilho da Garagem");
        layout.addView(slider);
        value.setText((slider.getProgress()+20)+"%");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user){
                int percent=progress+20;
                value.setText(percent+"%");
                store.edit().putInt("drive_brightness",percent).apply();applyBrightness();
            }
        });
        new AlertDialog.Builder(host).setTitle("Brilho da Garagem").setView(layout)
                .setNeutralButton("Usar sistema",(d,w)->{store.edit().remove("drive_brightness").apply();applyBrightness();})
                .setPositiveButton("Fechar",null).show();
    }

    private void applyBrightness(){
        WindowManager.LayoutParams lp=host.getWindow().getAttributes();
        int brightness=store.getInt("drive_brightness",-1);
        lp.screenBrightness=brightness<0?-1:brightness/100f;
        host.getWindow().setAttributes(lp);
    }

    private void phone(){
        host.driveMenu("Telefone",new String[]{"Abrir marcador Android","Escolher contato","Número favorito",
                "Discados na Garagem","Nova mensagem","Bluetooth da central"},
                ()->dial(""),()->host.driveForResult(new Intent(Intent.ACTION_PICK,ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),CONTACT),
                this::favorite,
                this::recent,()->askNumber("","Nova mensagem",this::messageOptions),host::driveBluetooth);
    }

    private interface NumberAction{void call(String number);}

    private void askNumber(String prefill,String title,NumberAction action){
        EditText input=new EditText(host);
        input.setInputType(android.text.InputType.TYPE_CLASS_PHONE);input.setSingleLine(true);
        input.setHint("Número");input.setText(prefill);
        new AlertDialog.Builder(host).setTitle(title).setView(input)
                .setPositiveButton("Continuar",(d,w)->{
                    String number=input.getText().toString().replaceAll("[^+0-9]","");
                    if(number.matches("\\+?[0-9]{3,20}"))action.call(number);
                    else host.driveMessage("Telefone","Informe um número válido.");
                }).setNegativeButton("Cancelar",null).show();
    }

    private void numberOptions(String raw){
        String number=raw.replaceAll("[^+0-9]","");
        if(!number.matches("\\+?[0-9]{3,20}"))return;
        host.driveMenu(number,new String[]{"Abrir chamadas","Criar mensagem","Salvar como favorito"},
            ()->dial(number),()->messageOptions(number),()->store.edit().putString("phone_favorite",number).apply());
    }

    private void favorite(){
        String number = store.getString("phone_favorite","");
        Runnable edit = ()->askNumber(number,"Salvar favorito",saved->store.edit().putString("phone_favorite",saved).apply());
        if(number.isEmpty())edit.run();
        else host.driveMenu("Favorito · "+number,new String[]{"Abrir marcador","Criar mensagem","Alterar número"},
                ()->dial(number),()->messageOptions(number),edit);
    }

    private void recent(){
        String[] numbers=store.getString("phone_dialed","").split("\\n");
        if(numbers[0].isEmpty()){
            String favorite=store.getString("phone_favorite","");
            if(favorite.isEmpty())host.driveMessage("Discados na Garagem","Ainda não há números.");
            else numberOptions(favorite);
        } else new AlertDialog.Builder(host).setTitle("Números enviados ao marcador")
                .setItems(numbers,(d,w)->numberOptions(numbers[w])).setNegativeButton("Voltar",null).show();
    }

    private void dial(String number){
        if(!host.driveOpen(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",number,null)))){
            host.driveMessage("Telefone","A central não oferece um marcador Android para este atalho.");return;
        }
        if(number.isEmpty())return;
        LinkedHashSet<String> items=new LinkedHashSet<>();
        items.add(number);items.addAll(Arrays.asList(store.getString("phone_dialed","").split("\\n")));
        items.remove("");
        StringBuilder out=new StringBuilder();
        int i=0;for(String item:items){if(i++>=12)break;if(out.length()>0)out.append('\n');out.append(item);}
        store.edit().putString("phone_dialed",out.toString()).apply();
    }

    private void messageOptions(String number){
        host.driveMenu("Mensagem para "+number,new String[]{"Abrir compositor de SMS","Ditar mensagem"},
            ()->compose(number,""),()->voice(number));
    }

    private void compose(String number,String text){
        Intent send=new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)).putExtra("sms_body",text);
        if(!host.driveOpen(send))host.driveMessage("Mensagens","A central não dispõe de um compositor de SMS.");
    }

    private void voice(String recipient){
        smsRecipient=recipient;
        Intent action=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"pt-BR")
                .putExtra(RecognizerIntent.EXTRA_PROMPT,recipient==null?"Ex.: posto perto, tocar música, pausar ou ligar favorito":"Dite a mensagem");
        host.driveForResult(action,VOICE);
    }

    boolean result(int request,int result,Intent data){
        if(request==DriveAudio.FILE_REQUEST){if(result==Activity.RESULT_OK)audio.imported(data);return true;}
        if(request==CONTACT){
            if(result==Activity.RESULT_OK&&data!=null&&data.getData()!=null){
                String field=ContactsContract.CommonDataKinds.Phone.NUMBER;
                try(Cursor row=host.getContentResolver().query(data.getData(),new String[]{field},null,null,null)){
                    if(row!=null&&row.moveToFirst())numberOptions(row.getString(0));
                }catch(RuntimeException e){host.driveMessage("Contatos","O seletor não disponibilizou o telefone.");}
            }
            return true;
        }
        if(request!=VOICE)return false;
        String recipient=smsRecipient;
        smsRecipient=null;
        if(result==Activity.RESULT_OK&&data!=null){
            ArrayList<String> matches=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(matches!=null&&!matches.isEmpty()){
                if(recipient!=null)compose(recipient,matches.get(0));
                else command(matches.get(0));
            }
        }
        return true;
    }

    private void command(String text){
        String normalized=Normalizer.normalize(text,Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").trim().toLowerCase(Locale.ROOT);
        if(normalized.startsWith("paus")){if(audio.hasSelection())audio.pause();else host.driveMedia(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);return;}
        if(normalized.startsWith("proxim")){if(audio.hasSelection())audio.shift(1);else host.driveMedia(android.view.KeyEvent.KEYCODE_MEDIA_NEXT);return;}
        if(normalized.startsWith("toc")||normalized.startsWith("reproduz")||normalized.startsWith("musica")){audio.play();return;}
        if(normalized.startsWith("lig")){String favorite=store.getString("phone_favorite","");if(favorite.isEmpty())phone();else dial(favorite);return;}
        if(normalized.equals("mapa")){map.show(null);return;}
        if(normalized.contains("posto")||normalized.contains("gasolina")){map.show("posto de combustível");return;}
        if(normalized.contains("estacionamento")){map.show("estacionamento");return;}
        if(normalized.contains("restaurante")){map.show("restaurante");return;}
        String query=text.replaceFirst("(?i)^(navegar para|navegue para|buscar|procure|ir para) +","");
        map.show(query);
    }
}
