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
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class OverlayService extends Service {
    private WindowManager wm;
    private View bubble, panel;
    private TextView clock, session;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean timerRunning = false;
    private long timerStart;
    private final int blue = Color.rgb(22,139,255);
    private final int navy = Color.rgb(8,13,27);
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (panel == null) return;
            if (clock != null) clock.setText("LOCAL TIME   " +
                new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
            if (session != null) {
                if (!timerRunning) session.setText("SESSION TIMER   STOPPED");
                else {
                    long sec = Math.max(0, (System.currentTimeMillis()-timerStart)/1000);
                    session.setText(String.format(Locale.getDefault(),
                        "SESSION TIMER   %02d:%02d", sec/60, sec%60));
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager)getSystemService(WINDOW_SERVICE);
        createChannel();
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ?
            new Notification.Builder(this, "oxide_overlay") : new Notification.Builder(this);
        Notification n = nb.setContentTitle("OXIDE OVERLAY")
            .setContentText("Floating menu is active")
            .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(12, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(12, n);
        showBubble();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                "oxide_overlay", "OXIDE OVERLAY", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }

    private int dp(float v) { return (int)(v*getResources().getDisplayMetrics().density+0.5f); }

    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private WindowManager.LayoutParams lp(int w, int h) {
        int type = Build.VERSION.SDK_INT >= 26 ?
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
            WindowManager.LayoutParams.TYPE_PHONE;
        return new WindowManager.LayoutParams(w, h, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    }

    private TextView txt(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(color); t.setPadding(dp(10),dp(7),dp(10),dp(7));
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private void showBubble() {
        if (bubble != null) return;
        TextView b = txt("O", 20, Color.WHITE, true);
        b.setGravity(Gravity.CENTER); b.setBackground(shape(blue, 40, Color.WHITE));
        b.setElevation(dp(8));
        WindowManager.LayoutParams p = lp(dp(54), dp(54));
        p.gravity = Gravity.TOP | Gravity.START; p.x = dp(14); p.y = dp(180);
        final float[] down = new float[2]; final int[] origin = new int[2];
        final boolean[] moved = new boolean[1];
        b.setOnTouchListener((v,e) -> {
            if (e.getAction()==MotionEvent.ACTION_DOWN) {
                down[0]=e.getRawX(); down[1]=e.getRawY();
                origin[0]=p.x; origin[1]=p.y; moved[0]=false; return true;
            }
            if (e.getAction()==MotionEvent.ACTION_MOVE) {
                int dx=(int)(e.getRawX()-down[0]), dy=(int)(e.getRawY()-down[1]);
                if (Math.abs(dx)+Math.abs(dy)>dp(5)) moved[0]=true;
                p.x=origin[0]+dx; p.y=origin[1]+dy;
                wm.updateViewLayout(b,p); return true;
            }
            if (e.getAction()==MotionEvent.ACTION_UP) {
                if (!moved[0]) togglePanel(); return true;
            }
            return true;
        });
        bubble=b; wm.addView(bubble,p);
    }

    private void togglePanel() { if (panel == null) showPanel(); else hidePanel(); }

    private void addLine(LinearLayout parent, String title, String detail, Runnable action) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL); item.setPadding(dp(4),dp(3),dp(4),dp(3));
        item.setBackground(shape(0xFF101C30, 13, 0));
        item.addView(txt(title, 12, blue, true));
        item.addView(txt(detail, 10, 0xFFB8C7D9, false));
        item.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(7); parent.addView(item,params);
    }

    private void showPanel() {
        if (panel != null) return;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(13),dp(11),dp(13),dp(11));
        root.setBackground(shape(navy,20,blue)); root.setElevation(dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=txt("OXIDE OVERLAY",16,Color.WHITE,true);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=txt("✕",18,blue,true); close.setOnClickListener(v -> hidePanel());
        head.addView(close); root.addView(head);
        root.addView(txt("BLUE EDITION  •  FLOATING UTILITIES",9,0xFF8CBDEB,true));
        clock=txt("LOCAL TIME   --:--:--",13,Color.WHITE,true); root.addView(clock);
        session=txt("SESSION TIMER   STOPPED",12,0xFFB8C7D9,true); root.addView(session);
        addLine(root,"START / STOP SESSION TIMER","Tracks elapsed time locally",() -> {
            if (!timerRunning) { timerRunning=true; timerStart=System.currentTimeMillis(); }
            else timerRunning=false;
        });
        addLine(root,"QUICK REMINDER","Tap to display a break reminder",() -> {
            if (clock != null) clock.setText("REMINDER   Take a short break");
        });
        addLine(root,"VISUAL SETTINGS","Blue theme • compact panel",() -> {
            if (clock != null) clock.setText("THEME   BLUE EDITION");
        });
        addLine(root,"HIDE PANEL","The floating O button stays available",this::hidePanel);
        root.addView(txt("Standalone utility only • no game access",9,0xFF71839B,false));
        WindowManager.LayoutParams p=lp(dp(280),-2);
        p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL; p.y=dp(95);
        panel=root; wm.addView(panel,p); handler.removeCallbacks(ticker); handler.post(ticker);
    }

    private void hidePanel() {
        handler.removeCallbacks(ticker);
        if (panel != null) { try { wm.removeView(panel); } catch(Exception ignored) {} }
        panel=null; clock=null; session=null;
    }

    @Override public void onDestroy() {
        hidePanel();
        if (bubble != null) { try { wm.removeView(bubble); } catch(Exception ignored) {} }
        bubble=null; handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
