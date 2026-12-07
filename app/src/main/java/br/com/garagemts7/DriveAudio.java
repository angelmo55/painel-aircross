package br.com.garagemts7;

import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Xml;
import android.widget.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class DriveAudio {
    static final int FILE_REQUEST=510;
    private static final String DEFAULT_FEED="https://feeds.npr.org/510289/podcast.xml";
    private static final String[][] RADIO={
        {"Groove Salad","groovesalad"},{"Drone Zone","dronezone"},{"Lush","lush"},
        {"Indie Pop Rocks!","indiepop"},{"Beat Blender","beatblender"},{"Secret Agent","secretagent"}
    };

    private static final class Track {
        final String name;
        final Uri uri;
        Track(String name,Uri uri){this.name=name;this.uri=uri;}
    }

    private final MainActivity host;
    private final SharedPreferences prefs;
    private final AudioManager manager;
    private final AudioFocusRequest focus;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<Track> local=new ArrayList<>();
    private List<Track> queue=Collections.emptyList();
    private MediaPlayer player;
    private AlertDialog dialog;
    private TextView info;
    private SeekBar progress;
    private boolean prepared, dragging, focused;
    private int current;
    private float volume=.8f;
    private String state="";
    private final Runnable pulse=new Runnable(){
        @Override public void run(){if(dialog!=null){render();main.postDelayed(this,700);}}
    };

    DriveAudio(MainActivity host,SharedPreferences prefs){
        this.host=host;this.prefs=prefs;
        manager=host.getSystemService(AudioManager.class);
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(change->{if(change<0&&prepared&&player!=null&&player.isPlaying())pause();},main).build();
        try {
            JSONArray input=new JSONArray(prefs.getString("drive_audio","[]"));
            for(int i=0;i<input.length();i++){
                JSONObject track=input.getJSONObject(i);
                local.add(new Track(track.getString("title"),Uri.parse(track.getString("uri"))));
            }
        } catch(JSONException ignored){}
    }

    void show(){
        if(dialog!=null)return;
        LinearLayout view=host.driveColumn();
        info=host.driveLabel("");
        view.addView(info);
        view.addView(row(host.driveButton("Anterior",()->shift(-1)),
                host.driveButton("Tocar / pausar",this::toggle),host.driveButton("Próxima",()->shift(1))));
        view.addView(row(host.driveButton("Arquivos",this::files),host.driveButton("Rádio",this::radio),
                host.driveButton("Podcasts",this::podcast)));
        progress=new SeekBar(host);
        progress.setContentDescription("Posição da faixa");
        progress.setMax(1000);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){dragging=true;}
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){}
            @Override public void onStopTrackingTouch(SeekBar bar){
                dragging=false;
                if(prepared&&player!=null&&player.getDuration()>0)
                    player.seekTo((int)((long)player.getDuration()*bar.getProgress()/1000));
            }
        });
        view.addView(progress);
        TextView vol=host.driveLabel("Volume do player");
        view.addView(vol);
        SeekBar level=new SeekBar(host);
        level.setContentDescription("Volume do player interno");
        level.setMax(100);level.setProgress(Math.round(volume*100));
        level.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){
                volume=value/100f;if(player!=null)player.setVolume(volume,volume);
            }
        });
        view.addView(level);
        dialog=new AlertDialog.Builder(host).setTitle("Central multimídia").setView(view)
                .setNegativeButton("Fechar",null).setNeutralButton("Player externo",(d,w)->host.driveExternalMusic())
                .setPositiveButton("Parar",(d,w)->stop()).create();
        dialog.setOnDismissListener(d->{dialog=null;main.removeCallbacks(pulse);});
        dialog.show();pulse.run();
    }

    private LinearLayout row(Button... buttons){
        LinearLayout bar=new LinearLayout(host);
        for(Button b:buttons)bar.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        return bar;
    }

    private void files(){
        String[] names=new String[local.size()+1];
        names[0]="Adicionar arquivos de áudio";
        for(int i=0;i<local.size();i++)names[i+1]=local.get(i).name;
        new AlertDialog.Builder(host).setTitle("Biblioteca local").setItems(names,(d,i)->{
            if(i==0){
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                host.driveForResult(pick,FILE_REQUEST);
            } else select(new ArrayList<>(local),i-1);
        }).setNegativeButton("Voltar",null).show();
    }

    void imported(Intent data){
        if(data==null)return;
        ClipData items=data.getClipData();
        if(items==null)add(data.getData());
        else for(int i=0;i<items.getItemCount();i++)add(items.getItemAt(i).getUri());
        JSONArray saved=new JSONArray();
        try{
            for(Track track:local)saved.put(new JSONObject().put("title",track.name).put("uri",track.uri.toString()));
            prefs.edit().putString("drive_audio",saved.toString()).apply();
        }catch(JSONException ignored){}
        files();
    }

    private void add(Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return;
        for(Track track:local)if(track.uri.equals(uri))return;
        try{host.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException ignored){}
        String name=uri.getLastPathSegment();
        try(Cursor row=host.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(row!=null&&row.moveToFirst())name=row.getString(0);
        }catch(RuntimeException ignored){}
        local.add(new Track(name==null?"Áudio":name,uri));
    }

    private void radio(){
        List<Track> stations=new ArrayList<>();
        for(String[] r:RADIO)stations.add(new Track(r[0],Uri.parse("https://ice1.somafm.com/"+r[1]+"-128-mp3")));
        choose("Rádios · SomaFM",stations);
    }

    private void podcast(){
        EditText input=new EditText(host);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(prefs.getString("drive_podcast",DEFAULT_FEED));
        new AlertDialog.Builder(host).setTitle("Feed de podcast RSS").setView(input)
                .setMessage("Cole um endereço HTTPS ou use o feed de exemplo.")
                .setPositiveButton("Carregar",(d,w)->{
                    String address=input.getText().toString().trim();
                    if(!"https".equals(Uri.parse(address).getScheme())){
                        host.driveMessage("Podcasts","Informe uma URL HTTPS válida.");return;
                    }
                    prefs.edit().putString("drive_podcast",address).apply();
                    state="Carregando podcast…";render();
                    worker.execute(()->{
                        List<Track> found;
                        try{found=episodes(address);}catch(Exception e){found=Collections.emptyList();}
                        List<Track> result=found;
                        main.post(()->{if(dialog==null)return;
                            state="";render();
                            if(result.isEmpty())host.driveMessage("Podcasts","Feed indisponível ou sem episódios HTTPS.");
                            else choose("Episódios",result);
                        });
                    });
                }).setNegativeButton("Voltar",null).show();
    }

    private List<Track> episodes(String address)throws Exception{
        String xml=DriveNet.text(address,2*1024*1024);
        XmlPullParser parser=Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        parser.setInput(new StringReader(xml));
        List<Track> out=new ArrayList<>();
        String title=null,url=null;
        int item=0;
        for(int token=parser.getEventType();token!=XmlPullParser.END_DOCUMENT&&out.size()<80;token=parser.next()){
            String name=parser.getName();
            if(token==XmlPullParser.START_TAG&&"item".equals(name)){item=parser.getDepth();title=null;url=null;}
            else if(token==XmlPullParser.START_TAG&&item>0&&parser.getDepth()==item+1){
                if("title".equals(name))title=parser.nextText();
                if("enclosure".equals(name))url=parser.getAttributeValue(null,"url");
            }else if(token==XmlPullParser.END_TAG&&item>0&&parser.getDepth()==item&&"item".equals(name)){
                if(url!=null&&"https".equals(Uri.parse(url).getScheme()))
                    out.add(new Track(title==null?"Episódio":title,Uri.parse(url)));
                item=0;
            }
        }
        return out;
    }

    private void choose(String title,List<Track> tracks){
        String[] names=new String[tracks.size()];
        for(int i=0;i<names.length;i++)names[i]=tracks.get(i).name;
        new AlertDialog.Builder(host).setTitle(title).setItems(names,(d,i)->select(tracks,i))
                .setNegativeButton("Voltar",null).show();
    }

    private void select(List<Track> tracks,int at){queue=tracks;current=at;start();}
    boolean hasSelection(){return !queue.isEmpty();}
    void shift(int delta){
        if(queue.isEmpty())return;
        int next=current+delta;
        if(next>=0&&next<queue.size()){current=next;start();}
    }
    void play(){
        if(player==null){if(hasSelection())start();else show();return;}
        if(prepared&&requestFocus()){player.start();state="";render();}
    }
    void toggle(){if(prepared&&player!=null&&player.isPlaying())pause();else play();}
    void pause(){
        if(prepared&&player!=null&&player.isPlaying())player.pause();
        abandonFocus();
        render();
    }

    private boolean requestFocus(){
        if(manager==null)return true;
        focused=manager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if(!focused){state="Áudio ocupado.";render();}
        return focused;
    }
    private void abandonFocus(){if(focused&&manager!=null)manager.abandonAudioFocusRequest(focus);focused=false;}

    private void start(){
        release();
        if(!requestFocus())return;
        Track track=queue.get(current);
        MediaPlayer audio=new MediaPlayer();
        player=audio;
        state="Carregando…";
        try{
            audio.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            audio.setVolume(volume,volume);
            audio.setOnPreparedListener(p->{if(p!=player)return;prepared=true;state="";
                if(focused||manager==null)p.start();render();});
            audio.setOnErrorListener((p,what,extra)->{if(p==player)failed();return true;});
            audio.setOnCompletionListener(p->{if(p==player){if(current+1<queue.size())shift(1);else stop();}});
            audio.setDataSource(host,track.uri);
            audio.prepareAsync();
        }catch(IOException|RuntimeException error){failed();}
        render();
    }

    private void failed(){release();state="Falha ao reproduzir. Verifique o arquivo ou a conexão.";render();}
    private void release(){
        prepared=false;
        if(player!=null){player.release();player=null;}
        abandonFocus();
    }
    private void stop(){release();state="";render();}
    private void render(){
        if(dialog==null)return;
        String name=queue.isEmpty()?"Escolha uma fonte de áudio":queue.get(current).name;
        int duration=0,position=0;
        if(prepared&&player!=null){duration=player.getDuration();position=player.getCurrentPosition();}
        info.setText(name+(state.isEmpty()?"":"  ·  "+state)
                +(duration>0?"  ·  "+time(position)+" / "+time(duration):""));
        progress.setEnabled(duration>0);
        if(!dragging)progress.setProgress(duration>0?(int)(position*1000L/duration):0);
    }
    private String time(int ms){return String.format(Locale.ROOT,"%d:%02d",ms/60000,(ms/1000)%60);}
    void close(){if(dialog!=null)dialog.dismiss();worker.shutdownNow();release();}
}
