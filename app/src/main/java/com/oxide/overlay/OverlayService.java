package com.oxide.overlay;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class OverlayService extends Service {
    private WindowManager wm;
    private View bubble, panel;
    private LinearLayout content, tabs;
    private TextView clock, timerLabel;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean timerRunning = false, training = false;
    private long timerStart, trainingEnd;
    private int score = 0, bubbleSize = 54;
    private String currentTab = "Главная";
    private final int blue = Color.rgb(22,139,255), navy = Color.rgb(8,13,27);
    private android.content.SharedPreferences prefs;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (panel == null) return;
            if (clock != null) clock.setText("ВРЕМЯ  " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
            if (timerLabel != null) {
                if (timerRunning) {
                    long s = (System.currentTimeMillis() - timerStart) / 1000;
                    timerLabel.setText("СЕССИЯ  " + String.format(Locale.getDefault(), "%02d:%02d", s/60, s%60));
                } else timerLabel.setText("СЕССИЯ  ОСТАНОВЛЕНА");
            }
            if (training && System.currentTimeMillis() >= trainingEnd) {
                training = false;
                renderTab("Тренировка");
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("oxide_tools", MODE_PRIVATE);
        wm = (WindowManager)getSystemService(WINDOW_SERVICE);
        createChannel();
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "oxide_overlay") : new Notification.Builder(this);
        Notification n = b.setContentTitle("OXIDE OVERLAY").setContentText("Плавающая панель активна")
            .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(12, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(12, n);
        showBubble();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel("oxide_overlay", "OXIDE OVERLAY", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }
    private WindowManager.LayoutParams lp(int w, int h) {
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        return new WindowManager.LayoutParams(w, h, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    }
    private TextView txt(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(dp(9), dp(7), dp(9), dp(7));
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private void showBubble() {
        if (bubble != null) return;
        TextView b = txt("O", 20, Color.WHITE, true);
        b.setGravity(Gravity.CENTER); b.setBackground(shape(blue, 50, Color.WHITE)); b.setElevation(dp(8));
        WindowManager.LayoutParams p = lp(dp(bubbleSize), dp(bubbleSize));
        p.gravity = Gravity.TOP | Gravity.START; p.x = dp(12); p.y = dp(180);
        float[] down = new float[2]; int[] origin = new int[2]; boolean[] moved = {false};
        b.setOnTouchListener((v,e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                down[0]=e.getRawX(); down[1]=e.getRawY(); origin[0]=p.x; origin[1]=p.y; moved[0]=false; return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                int dx=(int)(e.getRawX()-down[0]), dy=(int)(e.getRawY()-down[1]);
                if (Math.abs(dx)+Math.abs(dy)>dp(5)) moved[0]=true;
                p.x=origin[0]+dx; p.y=origin[1]+dy; wm.updateViewLayout(b,p); return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP) { if (!moved[0]) togglePanel(); return true; }
            return true;
        });
        bubble=b; wm.addView(bubble,p);
    }
    private void togglePanel() { if (panel == null) showPanel(); else hidePanel(); }
    private Button tabButton(String name) {
        Button b = new Button(this); b.setText(name); b.setTextSize(9); b.setAllCaps(false);
        b.setMinWidth(0); b.setPadding(dp(3),0,dp(3),0);
        b.setTextColor(name.equals(currentTab) ? Color.WHITE : 0xFF9EB2CA);
        b.setBackground(shape(name.equals(currentTab) ? 0xFF155CA0 : 0xFF101C30, 10, 0));
        b.setOnClickListener(v -> { currentTab=name; renderTab(name); });
        return b;
    }
    private void showPanel() {
        if (panel != null) return;
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10),dp(9),dp(10),dp(9)); root.setBackground(shape(navy,20,blue)); root.setElevation(dp(14));
        LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(txt("OXIDE OVERLAY",15,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView close=txt("✕",18,blue,true); close.setOnClickListener(v->hidePanel()); head.addView(close); root.addView(head);
        root.addView(txt("СИНИЙ ОВЕРЛЕЙ • ЛОКАЛЬНЫЕ ИНСТРУМЕНТЫ",8,0xFF8CBDEB,true));
        clock=txt("ВРЕМЯ  --:--:--",11,Color.WHITE,true); root.addView(clock);
        timerLabel=txt("СЕССИЯ  ОСТАНОВЛЕНА",11,0xFFB8C7D9,true); root.addView(timerLabel);
        ScrollView tabScroll = new ScrollView(this); tabScroll.setHorizontalScrollBarEnabled(false);
        tabs = new LinearLayout(this); tabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] names={"Главная","Лут","Крафт","Оружие","Метки","План","Тренировка"};
        for (String n:names) tabs.addView(tabButton(n),new LinearLayout.LayoutParams(-2,dp(40)));
        tabScroll.addView(tabs); root.addView(tabScroll);
        ScrollView scroll=new ScrollView(this); content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0,dp(8),0,0); scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(350)));
        root.addView(txt("Не подключается к памяти или сетевому трафику Oxide.",8,0xFF71839B,false));
        WindowManager.LayoutParams p=lp(dp(320),-2); p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL; p.y=dp(58);
        panel=root; wm.addView(panel,p); renderTab(currentTab);
        handler.removeCallbacks(ticker); handler.post(ticker);
    }
    private void card(String title,String detail,Runnable action) {
        LinearLayout item=new LinearLayout(this); item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(7),dp(5),dp(7),dp(5)); item.setBackground(shape(0xFF101C30,13,0));
        item.addView(txt(title,11,blue,true)); item.addView(txt(detail,10,0xFFB8C7D9,false));
        if(action!=null) item.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(6); content.addView(item,p);
    }
    private void actionButton(String label, Runnable action) {
        Button b=new Button(this); b.setText(label); b.setTextSize(10); b.setAllCaps(false); b.setOnClickListener(v->action.run());
        content.addView(b,new LinearLayout.LayoutParams(-1,-2));
    }
    private void heading(String s) { content.addView(txt(s,14,Color.WHITE,true)); }
    private interface TextResult { void accept(String value); }
    private void inputDialog(String title, String hint, String initial, TextResult done) {
        EditText input=new EditText(this); input.setSingleLine(false); input.setTextSize(14); input.setHint(hint);
        input.setText(initial==null?"":initial); input.setTextColor(Color.WHITE); input.setHintTextColor(0xFF8092AA);
        input.setPadding(dp(10),dp(8),dp(10),dp(8)); input.setBackground(shape(0xFF15243A,10,blue));
        LinearLayout box=new LinearLayout(this); box.setPadding(dp(16),dp(8),dp(16),0); box.addView(input);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(box)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->done.accept(input.getText().toString().trim())).create();
        dialog.getWindow();
        dialog.setOnShowListener(v->{ dialog.getWindow().setType(Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE); });
        dialog.show();
    }
    private JSONArray readArray(String key) {
        try { return new JSONArray(prefs.getString(key,"[]")); } catch(Exception e) { return new JSONArray(); }
    }
    private void saveArray(String key, JSONArray a) { prefs.edit().putString(key,a.toString()).apply(); }

    private void renderTab(String tab) {
        if(content==null) return;
        content.removeAllViews();
        if(tab.equals("Главная")) {
            heading("ПАНЕЛЬ ИГРОКА");
            card("ТАЙМЕР СЕССИИ",timerRunning?"Нажми, чтобы остановить":"Нажми, чтобы начать",()->{
                if(timerRunning) timerRunning=false; else {timerRunning=true;timerStart=System.currentTimeMillis();}
                renderTab("Главная");
            });
            card("ЗАМЕТКА",prefs.getString("quick_note","Нажми, чтобы записать заметку"),()->inputDialog("Быстрая заметка","Текст заметки",prefs.getString("quick_note",""),s->{
                prefs.edit().putString("quick_note",s).apply(); renderTab("Главная");
            }));
            card("КАК ЭТО РАБОТАЕТ","Все пять инструментов хранят данные только на телефоне. Игра не изменяется.",null);
            card("БЫСТРЫЙ ПЕРЕХОД","Открой вкладки «Лут», «Крафт», «Оружие», «Метки» и «План».",null);
        } else if(tab.equals("Лут")) {
            heading("КАТАЛОГ ПРЕДМЕТОВ");
            content.addView(txt("Список названий, найденных в ресурсах/конфигурациях. Это справочник, не сканер мира.",9,0xFF9EB2CA,false));
            String[][] items={
                {"wooden.spiked.club","Деревянная шипастая дубина"},
                {"ammo.rifle_50","Винтовочные патроны (ID: ammo.rifle_50)"},
                {"metal.fragment_x25","Фрагменты металла (ID: metal.fragment_x25)"},
                {"thompson","Томпсон"},
                {"assault.rifle","Штурмовая винтовка"},
                {"dvl","DVL"},
                {"crossbow","Арбалет"},
                {"shotgun","Дробовик"},
                {"rocket.launcher","Ракетница"},
                {"pickaxe","Кирка"},
                {"building.hammer","Строительный молот"}
            };
            for(String[] it:items) card(it[1],it[0],()->new AlertDialog.Builder(this).setTitle(it[1]).setMessage("Внутренний идентификатор: "+it[0]+"\n\nПодробные игровые характеристики не подтверждены этим каталогом.").setPositiveButton("ОК",null).show());
        } else if(tab.equals("Крафт")) {
            heading("КАЛЬКУЛЯТОР РЕЦЕПТОВ");
            content.addView(txt("Добавляй свои проверенные рецепты. Игра не предоставляет этому калькулятору актуальные цены автоматически.",9,0xFF9EB2CA,false));
            JSONArray recipes=readArray("recipes");
            for(int i=0;i<recipes.length();i++) {
                JSONObject o=recipes.optJSONObject(i); if(o==null) continue;
                final int index=i;
                card(o.optString("name","Рецепт"),o.optString("materials","Материалы не указаны"),()->new AlertDialog.Builder(this)
                    .setTitle(o.optString("name","Рецепт")).setMessage(o.optString("materials",""))
                    .setNegativeButton("Закрыть",null).setPositiveButton("Удалить",(d,w)->{JSONArray a=readArray("recipes");a.remove(index);saveArray("recipes",a);renderTab("Крафт");}).show());
            }
            actionButton("＋ ДОБАВИТЬ СВОЙ РЕЦЕПТ",()->inputDialog("Название предмета","Например: деревянная дверь","",name->{
                if(name.isEmpty()) return;
                inputDialog("Материалы рецепта","Например: 300 дерева + 50 фрагментов","",materials->{
                    JSONArray a=readArray("recipes");JSONObject o=new JSONObject();
                    try{o.put("name",name);o.put("materials",materials);a.put(o);}catch(Exception ignored){}
                    saveArray("recipes",a);renderTab("Крафт");
                });
            }));
        } else if(tab.equals("Оружие")) {
            heading("СПРАВОЧНИК ОРУЖИЯ");
            content.addView(txt("Названия подтверждены по конфигурациям/ресурсам. Урон, отдача и дальность здесь не выдумываются.",9,0xFF9EB2CA,false));
            String[] weapons={"AK / Assault Rifle","Thompson","DVL","FN FAL","Revolver","Desert Eagle","Crossbow","Shotgun","Double Barrel","Rocket Launcher"};
            for(String w:weapons) card(w,"Характеристики: не подтверждены в извлечённых данных",()->inputDialog(w,"Добавить личную заметку (не игровые данные)","",note->{
                prefs.edit().putString("weapon_"+w,note).apply();renderTab("Оружие");
            }));
            for(String w:weapons){String note=prefs.getString("weapon_"+w,"");if(!note.isEmpty())card("ЗАМЕТКА: "+w,note,null);}
        } else if(tab.equals("Метки")) {
            heading("ЛИЧНЫЕ МЕТКИ КАРТЫ");
            content.addView(txt("Сохраняет названия и координаты/описания, которые ты вводишь сам. Карта игры не считывается.",9,0xFF9EB2CA,false));
            JSONArray marks=readArray("marks");
            for(int i=0;i<marks.length();i++){
                JSONObject o=marks.optJSONObject(i);if(o==null)continue;final int index=i;
                card(o.optString("name","Метка"),o.optString("where","Место не указано"),()->new AlertDialog.Builder(this)
                    .setTitle(o.optString("name","Метка")).setMessage(o.optString("where",""))
                    .setNegativeButton("Закрыть",null).setPositiveButton("Удалить",(d,w)->{JSONArray a=readArray("marks");a.remove(index);saveArray("marks",a);renderTab("Метки");}).show());
            }
            actionButton("＋ ДОБАВИТЬ МЕТКУ",()->inputDialog("Название метки","Например: база / место ресурсов","",name->{
                if(name.isEmpty())return;
                inputDialog("Описание или координаты","Введи координаты или описание места","",where->{
                    JSONArray a=readArray("marks");JSONObject o=new JSONObject();
                    try{o.put("name",name);o.put("where",where);a.put(o);}catch(Exception ignored){}
                    saveArray("marks",a);renderTab("Метки");
                });
            }));
        } else if(tab.equals("План")) {
            heading("ПЛАНИРОВЩИК ИНВЕНТАРЯ");
            content.addView(txt("Веди список нужных предметов и своего количества. Остаток считается автоматически.",9,0xFF9EB2CA,false));
            JSONArray plan=readArray("plan");
            for(int i=0;i<plan.length();i++){
                JSONObject o=plan.optJSONObject(i);if(o==null)continue;final int index=i;
                int need=o.optInt("need",0),have=o.optInt("have",0),left=Math.max(0,need-have);
                card(o.optString("name","Предмет"),"Нужно: "+need+" • Есть: "+have+" • Осталось: "+left,()->new AlertDialog.Builder(this)
                    .setTitle(o.optString("name","Предмет")).setItems(new String[]{"Изменить количество","Удалить"},(d,which)->{
                        if(which==0)editPlan(index);else{JSONArray a=readArray("plan");a.remove(index);saveArray("plan",a);renderTab("План");}
                    }).show());
            }
            actionButton("＋ ДОБАВИТЬ ПРЕДМЕТ",()->inputDialog("Предмет","Название предмета","",name->{
                if(name.isEmpty())return;
                inputDialog("Сколько нужно?","Целое число","1",needText->{
                    int need=parseNumber(needText,1);
                    inputDialog("Сколько уже есть?","Целое число","0",haveText->{
                        JSONArray a=readArray("plan");JSONObject o=new JSONObject();
                        try{o.put("name",name);o.put("need",need);o.put("have",parseNumber(haveText,0));a.put(o);}catch(Exception ignored){}
                        saveArray("plan",a);renderTab("План");
                    });
                });
            }));
        } else if(tab.equals("Тренировка")) {
            heading("ТРЕНИРОВКА РЕАКЦИИ");
            content.addView(txt("Локальная мини-игра. Результат не влияет на Oxide.",10,0xFFB8C7D9,false));
            content.addView(txt("СЧЁТ: "+score,18,blue,true));
            if(!training) card("НАЧАТЬ • 30 СЕКУНД","Запустить тест реакции",()->{training=true;score=0;trainingEnd=System.currentTimeMillis()+30000;renderTab("Тренировка");});
            else card("ПОПАДАНИЕ!","Нажми, чтобы засчитать клик",()->{score++;renderTab("Тренировка");});
            card("СБРОСИТЬ","Обнулить результат",()->{training=false;score=0;renderTab("Тренировка");});
            if(training)content.addView(txt("ОСТАЛОСЬ: "+Math.max(0,(trainingEnd-System.currentTimeMillis())/1000)+" сек.",12,0xFF70C5FF,true));
        }
    }
    private int parseNumber(String s,int fallback){try{return Math.max(0,Integer.parseInt(s.trim()));}catch(Exception e){return fallback;}}
    private void editPlan(int index) {
        JSONArray a=readArray("plan");JSONObject o=a.optJSONObject(index);if(o==null)return;
        inputDialog("Сколько нужно?","Число",String.valueOf(o.optInt("need",0)),needText->{
            inputDialog("Сколько уже есть?","Число",String.valueOf(o.optInt("have",0)),haveText->{
                try{o.put("need",parseNumber(needText,0));o.put("have",parseNumber(haveText,0));}catch(Exception ignored){}
                saveArray("plan",a);renderTab("План");
            });
        });
    }
    private void resizeBubble() {
        if(bubble!=null){WindowManager.LayoutParams p=(WindowManager.LayoutParams)bubble.getLayoutParams();p.width=dp(bubbleSize);p.height=dp(bubbleSize);wm.updateViewLayout(bubble,p);}
    }
    private void hidePanel() {
        handler.removeCallbacks(ticker);
        if(panel!=null){try{wm.removeView(panel);}catch(Exception ignored){}}
        panel=null;content=null;tabs=null;clock=null;timerLabel=null;
    }
    @Override public void onDestroy() {
        hidePanel();
        if(bubble!=null){try{wm.removeView(bubble);}catch(Exception ignored){}}
        bubble=null;handler.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}