package com.oxide.overlay;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView status;
    private final int bg = 0xFF080D1B;
    @Override public void onCreate(Bundle state) { super.onCreate(state); render(); }

    private TextView text(String value, int size, int color) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        v.setGravity(Gravity.CENTER); v.setPadding(12, 12, 12, 12);
        return v;
    }
    private Button button(String value, Runnable action) {
        Button b = new Button(this); b.setText(value);
        b.setOnClickListener(v -> action.run()); return b;
    }
    private void render() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setGravity(Gravity.CENTER);
        root.setPadding(24, 28, 24, 28); root.setBackgroundColor(bg);
        root.addView(text("OXIDE OVERLAY", 28, 0xFFFFFFFF));
        root.addView(text("СИНЯЯ ВЕРСИЯ • ПЛАВАЮЩАЯ ПАНЕЛЬ", 12, 0xFF8CBDEB));
        status = text("", 14, 0xFFCAD8EA); root.addView(status);
        root.addView(button("РАЗРЕШИТЬ ОТОБРАЖЕНИЕ ПОВЕРХ ОКОН", () -> {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            } else status.setText("Разрешение уже выдано.");
        }));
        root.addView(button("ЗАПУСТИТЬ ПЛАВАЮЩЕЕ МЕНЮ", () -> {
            if (!Settings.canDrawOverlays(this)) {
                status.setText("Сначала разрешите отображение поверх окон."); return;
            }
            Intent i = new Intent(this, OverlayService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            status.setText("Меню запущено. Можно вернуться в Oxide.");
        }));
        root.addView(button("ОСТАНОВИТЬ МЕНЮ", () ->
            stopService(new Intent(this, OverlayService.class))));
        root.addView(text("Это отдельная панель инструментов. Она не изменяет файлы игры и не вмешивается в игровой процесс.", 12, 0xFF8796AA));
        setContentView(root); refreshStatus();
    }
    private void refreshStatus() {
        if (status != null) status.setText(Settings.canDrawOverlays(this) ?
            "Разрешение поверх окон: ВЫДАНО" : "Разрешение поверх окон: НЕ ВЫДАНО");
    }
    @Override protected void onResume() { super.onResume(); refreshStatus(); }
}