package br.com.garagemts7;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Interface experimental de leitura Android. Não acessa CAN diretamente. */
public final class CanPanelActivity extends Activity {
    private final Handler handler = new Handler();
    private final StringBuilder history = new StringBuilder();
    private TextView status, log, mode; private LinearLayout body;
    private int theme; private boolean running; private String previous="";
    private int accent(){return theme==0?0xffff3548:0xff16baf2;}
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));d.setStroke(dp(1),accent());return d;}
    private TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private void log(String s){String line=new SimpleDateFormat("HH:mm:ss.SSS",Locale.US).format(new Date())+" | "+s;history.append(line).append('\n');if(log!=null)log.setText(history.toString());}
    private String snapshot(){int brightness=-1;try{brightness=Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS);}catch(Exception ignored){} android.app.UiModeManager um=(android.app.UiModeManager)getSystemService(UI_MODE_SERVICE);PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);return "brilho="+brightness+"; modoNoturno="+um.getNightMode()+"; telaAtiva="+pm.isInteractive();}
    private final Runnable poll=new Runnable(){@Override public void run(){if(!running)return;String now=snapshot();if(!now.equals(previous)){log("MUDANÇA ANDROID: "+now);previous=now;if(status!=null)status.setText("Estado Android alterado · "+now);}handler.postDelayed(this,700);}};
    private void addButton(LinearLayout l,String label,Runnable action){TextView b=text(label,14,Color.WHITE);b.setGravity(Gravity.CENTER);b.setTypeface(null,Typeface.BOLD);b.setBackground(shape(0xff193044));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(49),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));l.addView(b,p);b.setOnClickListener(v->action.run());}
    private void mark(String name){log("MARCADOR MANUAL: "+name+" | "+snapshot());}
    @Override public void onCreate(Bundle state){super.onCreate(state);theme=getPreferences(0).getInt("can_theme",0);render();}
    private void render(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(14),dp(8),dp(14),dp(8));body.setBackgroundColor(0xff08121e);scroll.addView(body);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);body.addView(top);
        TextView title=text(theme==0?"MONITOR ANDROID  •  VERMELHO":"MONITOR ANDROID  •  AZUL",22,Color.WHITE);title.setTypeface(null,Typeface.BOLD);top.addView(title,new LinearLayout.LayoutParams(0,dp(45),1));
        TextView swap=text("TROCAR TEMA",13,accent());top.addView(swap);swap.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Painéis adicionais").setItems(new String[]{"Vermelho esportivo","Azul elétrico"},(d,i)->{theme=i;getPreferences(0).edit().putInt("can_theme",i).apply();render();}).show());
        LinearLayout center=new LinearLayout(this);center.setGravity(Gravity.CENTER_VERTICAL);body.addView(center,new LinearLayout.LayoutParams(-1,0,1));
        ImageView car=new ImageView(this);car.setImageResource(R.drawable.aircross_recorte);car.setScaleType(ImageView.ScaleType.FIT_CENTER);center.addView(car,new LinearLayout.LayoutParams(0,-1,1.35f));
        LinearLayout indicators=new LinearLayout(this);indicators.setOrientation(LinearLayout.VERTICAL);center.addView(indicators,new LinearLayout.LayoutParams(0,-1,1));
        TextView name=text("CITROËN AIRCROSS",19,Color.WHITE);name.setTypeface(null,Typeface.BOLD);indicators.addView(name);
        mode=text("CANBUS: NÃO VERIFICADO\nFaróis: NÃO DISPONÍVEL\nPortas: NÃO DISPONÍVEL\nSetas: NÃO DISPONÍVEL\nRé: NÃO DISPONÍVEL\nRPM/combustível: NÃO DISPONÍVEL",15,0xffd1dfed);mode.setPadding(dp(12),dp(8),dp(8),dp(8));mode.setBackground(shape(0xff132537));indicators.addView(mode,new LinearLayout.LayoutParams(-1,0,1));
        status=text("Leitura exploratória de estados Android; sem comunicação CAN confirmada.",13,0xffa8c3d5);body.addView(status);
        LinearLayout actions=new LinearLayout(this);body.addView(actions);addButton(actions,"INICIAR",()->{if(!running){running=true;previous="";log("Monitoramento iniciado; "+Build.MODEL+" / Android "+Build.VERSION.RELEASE);handler.post(poll);}});addButton(actions,"PARAR",()->{running=false;handler.removeCallbacks(poll);log("Monitoramento parado");});addButton(actions,"RELATÓRIO",()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,history.toString());startActivity(Intent.createChooser(i,"Compartilhar diagnóstico"));});
        LinearLayout markers=new LinearLayout(this);body.addView(markers);addButton(markers,"FAROL LIGADO",()->mark("farol ligado"));addButton(markers,"FAROL DESLIGADO",()->mark("farol desligado"));addButton(markers,"PORTA ABERTA",()->mark("porta aberta"));addButton(markers,"PORTA FECHADA",()->mark("porta fechada"));
        log=text("",11,0xffc3d8ea);log.setTextIsSelectable(true);log.setPadding(dp(10),dp(8),dp(10),dp(8));log.setBackground(shape(0xff101e2e));body.addView(log,new LinearLayout.LayoutParams(-1,dp(90)));log.setText(history.toString());
        TextView note=text("Somente leitura Android • Marcadores manuais não comprovam sinais CAN • Teste com carro parado",11,0xff9aafc4);body.addView(note);setContentView(scroll);
    }
    @Override protected void onDestroy(){running=false;handler.removeCallbacks(poll);super.onDestroy();}
}
