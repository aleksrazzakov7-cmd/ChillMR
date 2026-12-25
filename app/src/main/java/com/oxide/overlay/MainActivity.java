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
    private final int blue = 0xFF168BFF;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        render();
    }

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
        root.setPadding(28, 28, 28, 28); root.setBackgroundColor(bg);
        root.addView(text("OXIDE OVERLAY", 28, 0xFFFFFFFF));
        root.addView(text("BLUE EDITION  •  FLOATING ANDROID MENU", 12, 0xFF8CBDEB));
        status = text("", 14, 0xFFCAD8EA); root.addView(status);
        root.addView(button("GRANT OVERLAY PERMISSION", () -> {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            } else status.setText("Overlay permission is already granted.");
        }));
        root.addView(button("START FLOATING MENU", () -> {
            if (!Settings.canDrawOverlays(this)) {
                status.setText("Grant overlay permission first.");
                return;
            }
            Intent i = new Intent(this, OverlayService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            status.setText("Menu started. Switch back to Oxide.");
        }));
        root.addView(button("STOP FLOATING MENU", () ->
            stopService(new Intent(this, OverlayService.class))));
        root.addView(text("A separate utility overlay. It does not alter the game.", 12, 0xFF8796AA));
        setContentView(root);
        status.setText(Settings.canDrawOverlays(this) ?
            "Overlay permission: granted" : "Overlay permission: not granted");
    }

    @Override protected void onResume() {
        super.onResume();
        if (status != null) status.setText(Settings.canDrawOverlays(this) ?
            "Overlay permission: granted" : "Overlay permission: not granted");
    }
}
