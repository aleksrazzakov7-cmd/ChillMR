package com.oxide.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

public class OverlayService extends Service {
    private WindowManager wm;
    private View bubble, panel;
    private LinearLayout content, tabs;
    private TextView clock, timerLabel, statusLabel;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean timerRunning=false, training=false;
    private long timerStart, trainingEnd;
    private int score=0, bubbleSize=54;
    private String currentTab="Главная";
    private final int blue=Color.rgb(22,139,255), navy=Color.rgb(8,13,27);
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (panel==null) return;
            if (clock!=null) clock.setText("ВРЕМЯ  "+new SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new Date()));
            if (timerLabel!=null) {
                if(timerRunning) {
                    long s=(System.currentTimeMillis()-timerStart)/1000;
                    timerLabel.setText("СЕССИЯ  "+String.format(Locale.getDefault(),"%02d:%02d",s/60,s%60));
                } else timerLabel.setText("СЕССИЯ  ОСТАНОВЛЕНА");
            }
            if(training && System.currentTimeMillis()>=trainingEnd) {
                training=false; renderTab("Тренировка");
            }
            handler.postDelayed(this,500);
        }
    };
    @Override public void onCreate() {
        super.onCreate(); wm=(WindowManager)getSystemService(WINDOW_SERVICE); createChannel();
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"oxide_overlay"):new Notification.Builder(this);
        Notification n=b.setContentTitle("OXIDE OVERLAY").setContentText("Плавающее меню активно")
            .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=34) startForeground(12,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(12,n);
        showBubble();
    }
    private void createChannel(){ if(Build.VERSION.SDK_INT>=26){
        NotificationChannel c=new NotificationChannel("oxide_overlay","OXIDE OVERLAY",NotificationManager.IMPORTANCE_LOW);
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c); } }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private WindowManager.LayoutParams lp(int w,int h){
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
        return new WindowManager.LayoutParams(w,h,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
    }
    private TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(9),dp(7),dp(9),dp(7));if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private void showBubble(){
        if(bubble!=null)return;
        TextView b=txt("O",20,Color.WHITE,true);b.setGravity(Gravity.CENTER);b.setBackground(shape(blue,50,Color.WHITE));b.setElevation(dp(8));
        WindowManager.LayoutParams p=lp(dp(bubbleSize),dp(bubbleSize));p.gravity=Gravity.TOP|Gravity.START;p.x=dp(12);p.y=dp(180);
        float[] down=new float[2];int[] origin=new int[2];boolean[] moved={false};
        b.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_DOWN){down[0]=e.getRawX();down[1]=e.getRawY();origin[0]=p.x;origin[1]=p.y;moved[0]=false;return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){int dx=(int)(e.getRawX()-down[0]),dy=(int)(e.getRawY()-down[1]);if(Math.abs(dx)+Math.abs(dy)>dp(5))moved[0]=true;p.x=origin[0]+dx;p.y=origin[1]+dy;wm.updateViewLayout(b,p);return true;}
            if(e.getAction()==MotionEvent.ACTION_UP){if(!moved[0])togglePanel();return true;}return true;
        });
        bubble=b;wm.addView(bubble,p);
    }
    private void togglePanel(){if(panel==null)showPanel();else hidePanel();}
    private Button tabButton(String name){
        Button b=new Button(this);b.setText(name);b.setTextSize(10);b.setAllCaps(false);
        b.setTextColor(name.equals(currentTab)?Color.WHITE:0xFF9EB2CA);
        b.setBackground(shape(name.equals(currentTab)?0xFF155CA0:0xFF101C30,12,0));
        b.setOnClickListener(v->{currentTab=name;renderTab(name);});return b;
    }
    private void showPanel(){
        if(panel!=null)return;
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12),dp(10),dp(12),dp(10));root.setBackground(shape(navy,20,blue));root.setElevation(dp(14));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(txt("OXIDE OVERLAY",16,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView close=txt("✕",18,blue,true);close.setOnClickListener(v->hidePanel());head.addView(close);root.addView(head);
        root.addView(txt("СИНЯЯ ВЕРСИЯ  •  ИНСТРУМЕНТЫ",9,0xFF8CBDEB,true));
        clock=txt("ВРЕМЯ  --:--:--",12,Color.WHITE,true);root.addView(clock);
        timerLabel=txt("СЕССИЯ  ОСТАНОВЛЕНА",12,0xFFB8C7D9,true);root.addView(timerLabel);
        tabs=new LinearLayout(this);tabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] names={"Главная","Тренировка","Инструменты","Настройки"};
        for(String n:names){Button b=tabButton(n);tabs.addView(b,new LinearLayout.LayoutParams(0,dp(42),1));}
        root.addView(tabs);
        ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0,dp(8),0,0);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(330)));
        root.addView(txt("Панель не читает и не изменяет данные Oxide.",9,0xFF71839B,false));
        WindowManager.LayoutParams p=lp(dp(310),-2);p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;p.y=dp(70);
        panel=root;wm.addView(panel,p);renderTab(currentTab);handler.removeCallbacks(ticker);handler.post(ticker);
    }
    private void card(String title,String detail,Runnable action){
        LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setPadding(dp(7),dp(5),dp(7),dp(5));item.setBackground(shape(0xFF101C30,13,0));
        item.addView(txt(title,12,blue,true));item.addView(txt(detail,10,0xFFB8C7D9,false));
        item.setOnClickListener(v->action.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(7);content.addView(item,p);
    }
    private void renderTab(String tab){
        if(content==null)return;content.removeAllViews();
        if(tab.equals("Главная")){
            card("ТАЙМЕР СЕССИИ",timerRunning?"Нажми, чтобы остановить":"Нажми, чтобы начать",()->{if(timerRunning)timerRunning=false;else{timerRunning=true;timerStart=System.currentTimeMillis();}renderTab("Главная");});
            card("ЧАСЫ","Текущее локальное время отображается сверху",()->{});
            card("БЫСТРАЯ ЗАМЕТКА","Показать напоминание о перерыве",()->{if(statusLabel!=null)statusLabel.setText("Напоминание: сделай перерыв");});
            card("СТАТУС ПАНЕЛИ","Плавающая кнопка активна",()->{});
        } else if(tab.equals("Тренировка")){
            content.addView(txt("ТРЕНИРОВКА РЕАКЦИИ",16,Color.WHITE,true));
            content.addView(txt("Локальная мини-игра: нажимай на цель как можно быстрее. Результат не влияет на Oxide.",11,0xFFB8C7D9,false));
            content.addView(txt("СЧЁТ: "+score,18,blue,true));
            if(!training) card("НАЧАТЬ ТРЕНИРОВКУ • 30 СЕКУНД","Запустить тест реакции",()->{training=true;score=0;trainingEnd=System.currentTimeMillis()+30000;renderTab("Тренировка");});
            else card("ПОПАДАНИЕ!","Нажми, чтобы засчитать попадание",()->{score++;renderTab("Тренировка");});
            card("СБРОСИТЬ РЕЗУЛЬТАТ","Обнулить счёт",()->{training=false;score=0;renderTab("Тренировка");});
            if(training)content.addView(txt("ТРЕНИРОВКА ИДЁТ — осталось "+Math.max(0,(trainingEnd-System.currentTimeMillis())/1000)+" сек.",12,0xFF70C5FF,true));
        } else if(tab.equals("Инструменты")){
            card("БЫСТРАЯ ЗАМЕТКА","Напоминание: проверь настройки управления",()->{});
            card("СЕКУНДОМЕР","Используй таймер сессии на главной вкладке",()->{currentTab="Главная";renderTab("Главная");});
            card("ПЕРЕЗАПУСК ПАНЕЛИ","Закрыть и снова открыть меню",()->{hidePanel();showPanel();});
            card("СКРЫТЬ КРУЖОК","Остановить плавающую панель",()->stopSelf());
        } else {
            card("РАЗМЕР КРУЖКА: "+bubbleSize+" dp","Нажми, чтобы переключить размер",()->{bubbleSize=bubbleSize==54?64:(bubbleSize==64?44:54);resizeBubble();renderTab("Настройки");});
            card("СИНИЙ ЦВЕТ","Тема интерфейса OXIDE OVERLAY",()->{});
            card("СБРОС НАСТРОЕК","Вернуть исходный размер кнопки",()->{bubbleSize=54;resizeBubble();renderTab("Настройки");});
        }
    }
    private void resizeBubble(){
        if(bubble!=null){WindowManager.LayoutParams p=(WindowManager.LayoutParams)bubble.getLayoutParams();p.width=dp(bubbleSize);p.height=dp(bubbleSize);wm.updateViewLayout(bubble,p);}
    }
    private void hidePanel(){handler.removeCallbacks(ticker);if(panel!=null){try{wm.removeView(panel);}catch(Exception ignored){}}panel=null;content=null;tabs=null;clock=null;timerLabel=null;}
    @Override public void onDestroy(){hidePanel();if(bubble!=null){try{wm.removeView(bubble);}catch(Exception ignored){}}bubble=null;handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}