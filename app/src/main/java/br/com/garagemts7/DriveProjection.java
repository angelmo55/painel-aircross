package br.com.garagemts7;

import android.app.AlertDialog;
import android.app.Presentation;
import android.hardware.display.DisplayManager;
import android.location.Location;
import android.net.Uri;
import android.os.*;
import android.view.Display;
import android.view.Gravity;
import android.webkit.*;
import android.widget.*;

final class DriveProjection {
    private final MainActivity host;
    private final DisplayManager displays;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Presentation presentation;
    private TextView dashboard;
    private WebView web;
    private VideoView video;
    private int mode;
    private final ParkingGate gate = new ParkingGate();
    private final Runnable monitor=new Runnable(){
        @Override public void run(){tick();main.postDelayed(this,400);}
    };

    DriveProjection(MainActivity host){this.host=host;displays=host.getSystemService(DisplayManager.class);}

    void resume(){main.removeCallbacks(monitor);monitor.run();}
    void pause(){main.removeCallbacks(monitor);gate.reset();if(mode!=0)stop();}

    void tick(){
        Location fix=host.driveFix();
        long now=SystemClock.elapsedRealtime();
        if(fix==null || !fix.hasSpeed())gate.reset();
        else gate.update(now,(SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos())/1_000_000L,
                fix.getAccuracy(),fix.getSpeed(),fix.hasSpeedAccuracy()?fix.getSpeedAccuracyMetersPerSecond():0);
        if(presentation==null)return;
        if(mode!=0&&!parked()){
            Display screen=presentation.getDisplay();
            stop();
            if(screen.isValid())start(screen,0,null);
            return;
        }
        if(dashboard!=null){
            String speed=fix!=null&&fix.hasSpeed()?Math.round(fix.getSpeed()*3.6f)+" km/h":"— km/h";
            dashboard.setText("Velocidade\n"+speed);
        }
    }

    boolean parked(){return gate.canShow(SystemClock.elapsedRealtime());}

    void show(){
        Display[] screens=displays==null?new Display[0]:displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if(screens.length==0){
            host.driveMessage("Tela externa","Conecte uma segunda tela reconhecida pelo Android. Para CarPlay ou Android Auto, use o atalho no painel inicial.");
            return;
        }
        String[] names=new String[screens.length];
        for(int i=0;i<screens.length;i++)names[i]=screens[i].getName();
        new AlertDialog.Builder(host).setTitle("Selecionar tela").setItems(names,(d,w)->options(screens[w]))
                .setNeutralButton("Encerrar projeção",(d,w)->stop()).setNegativeButton("Voltar",null).show();
    }

    private void options(Display screen){
        new AlertDialog.Builder(host).setTitle(screen.getName())
                .setItems(new String[]{"Painel de condução","Vídeo direto por HTTPS","Página web por HTTPS"},(d,w)->{
                    if(w==0){start(screen,0,null);return;}
                    if(!parked()){host.driveMessage("Projeção bloqueada","Pare o carro e aguarde uma leitura estável do GPS. Vídeo e web fecham se o GPS indicar movimento ou perder sinal.");return;}
                    EditText address=new EditText(host);
                    address.setSingleLine(true);
                    address.setHint(w==1?"https://…/video.mp4":"https://…");
                    new AlertDialog.Builder(host).setTitle("Endereço HTTPS · somente estacionado").setView(address)
                            .setPositiveButton("Projetar",(x,y)->{
                                Uri uri=Uri.parse(address.getText().toString().trim());
                                if(!"https".equals(uri.getScheme())||uri.getHost()==null){
                                    host.driveMessage("Endereço inválido","Informe uma URL HTTPS válida.");return;
                                }
                                if(!parked()){
                                    host.driveMessage("Projeção bloqueada","Aguarde o carro parado e uma leitura válida do GPS.");return;
                                }
                                start(screen,w,uri);
                            }).setNegativeButton("Cancelar",null).show();
                }).setNegativeButton("Voltar",null).show();
    }

    private void start(Display screen,int kind,Uri address){
        stop();
        mode=kind;
        try{
            Presentation next=new Presentation(host,screen);
            if(kind==0){
                LinearLayout layout=new LinearLayout(next.getContext());
                layout.setOrientation(LinearLayout.VERTICAL);
                layout.setGravity(Gravity.CENTER);
                layout.setBackgroundColor(0xff091827);
                dashboard=new TextView(next.getContext());
                dashboard.setTextSize(38);dashboard.setGravity(Gravity.CENTER);dashboard.setTextColor(0xffeff9ff);
                layout.addView(dashboard);
                TextClock clock=new TextClock(next.getContext());
                clock.setFormat24Hour("HH:mm");clock.setFormat12Hour("HH:mm");
                clock.setTextSize(22);clock.setTextColor(0xff45ceee);
                layout.addView(clock);
                next.setContentView(layout);
            }else if(kind==1){
                video=new VideoView(next.getContext());
                next.setContentView(video);
                video.setOnErrorListener((p,x,y)->{stop();host.driveMessage("Vídeo","A tela não conseguiu reproduzir esse endereço.");return true;});
                video.setVideoURI(address);
                video.start();
            }else{
                web=new WebView(next.getContext());
                web.getSettings().setJavaScriptEnabled(true);
                web.getSettings().setAllowFileAccess(false);
                web.getSettings().setAllowContentAccess(false);
                web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                web.setWebViewClient(new WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                        return !"https".equals(request.getUrl().getScheme());
                    }
                });
                next.setContentView(web);
                web.loadUrl(address.toString());
            }
            presentation=next;
            next.setOnDismissListener(d->{if(presentation==next)stop();});
            next.show();tick();
        }catch(RuntimeException failure){
            stop();
            Toast.makeText(host,"Tela externa indisponível.",Toast.LENGTH_SHORT).show();
        }
    }

    void stop(){
        Presentation current=presentation;
        presentation=null;
        dashboard=null;
        mode=0;
        if(video!=null){video.stopPlayback();video=null;}
        if(web!=null){
            web.stopLoading();
            if(web.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup)web.getParent()).removeView(web);
            web.destroy();web=null;
        }
        if(current!=null)current.dismiss();
    }

    void close(){pause();stop();}
}
