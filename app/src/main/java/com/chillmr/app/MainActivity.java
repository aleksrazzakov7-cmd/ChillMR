package com.chillmr.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class MainActivity extends Activity implements SensorEventListener {
    private static final int CAMERA_REQUEST = 41;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private ChillView screen;
    private boolean vrMode = false;
    private boolean circularMask = false;
    private boolean cameraGranted = false;
    private float yaw, pitch, smoothYaw, smoothPitch;
    private float sensitivity = 1.0f;
    private boolean sensorAvailable;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        sensorAvailable = rotationSensor != null;
        cameraGranted = Build.VERSION.SDK_INT < 23 ||
                checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        screen = new ChillView();
        setContentView(screen);
    }

    @Override protected void onResume() {
        super.onResume();
        if (vrMode && rotationSensor != null)
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    private void enterVr() {
        vrMode = true;
        if (rotationSensor != null)
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
        else
            Toast.makeText(this, "В телефоне не найден датчик ориентации", Toast.LENGTH_LONG).show();
        screen.invalidate();
    }

    private void exitVr() {
        vrMode = false;
        sensorManager.unregisterListener(this);
        screen.invalidate();
    }

    private void askCamera() {
        if (Build.VERSION.SDK_INT < 23) {
            cameraGranted = true;
            return;
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraGranted = true;
            Toast.makeText(this, "Доступ к камере уже разрешён", Toast.LENGTH_SHORT).show();
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_REQUEST);
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == CAMERA_REQUEST) {
            cameraGranted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, cameraGranted ? "Разрешение камеры получено" :
                    "Доступ к камере не разрешён", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        float[] matrix = new float[9];
        float[] remapped = new float[9];
        float[] orientation = new float[3];
        SensorManager.getRotationMatrixFromVector(matrix, event.values);
        // Activity is locked to landscape; remap portrait sensor axes to the landscape display.
        SensorManager.remapCoordinateSystem(matrix, SensorManager.AXIS_Y,
                SensorManager.AXIS_MINUS_X, remapped);
        SensorManager.getOrientation(remapped, orientation);
        yaw = orientation[0] * sensitivity;
        pitch = orientation[1] * sensitivity;
        smoothYaw += (yaw - smoothYaw) * 0.22f;
        smoothPitch += (pitch - smoothPitch) * 0.22f;
        if (screen != null) screen.invalidate();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void showSettings() {
        String[] choices = {"Форма изображения: " + (circularMask ? "круг" : "две половины"),
                "Чувствительность гироскопа", "Проверить разрешение камеры"};
        new AlertDialog.Builder(this).setTitle("Настройки ChillMR")
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        circularMask = !circularMask;
                        screen.invalidate();
                    } else if (which == 1) {
                        String[] levels = {"Низкая", "Обычная", "Высокая"};
                        new AlertDialog.Builder(this).setTitle("Чувствительность")
                                .setSingleChoiceItems(levels, sensitivity == 0.7f ? 0 : sensitivity == 1.4f ? 2 : 1,
                                        (dialog, selected) -> {
                                            sensitivity = selected == 0 ? 0.7f : selected == 2 ? 1.4f : 1.0f;
                                            dialog.dismiss();
                                        }).setNegativeButton("Назад", null).show();
                    } else askCamera();
                }).setNegativeButton("Закрыть", null).show();
    }

    private class ChillView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String[] appNames = {"BROWSER", "YOUTUBE", "GORILLA", "CHILLCRAFT"};
        private final int[] appColors = {0xFF70DCC0, 0xFFFF5D68, 0xFFB59BFF, 0xFF72CFFF};
        private final RectF enterRect = new RectF();
        private final RectF settingsRect = new RectF();
        private final RectF exitRect = new RectF();
        private final RectF cameraRect = new RectF();

        ChillView() { super(MainActivity.this); setFocusable(true); }

        private void fill(Canvas c, int color, float l, float t, float r, float b, float radius) {
            p.setColor(color); p.setStyle(Paint.Style.FILL);
            c.drawRoundRect(l, t, r, b, radius, radius, p);
        }

        private void text(Canvas c, String value, float x, float y, float size, int color, Paint.Align align) {
            p.setColor(color); p.setTextSize(size); p.setTextAlign(align);
            p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); c.drawText(value, x, y, p);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            c.drawColor(0xFF070B10);
            if (vrMode) drawVr(c); else drawHome(c);
        }

        private void drawHome(Canvas c) {
            float w = getWidth(), h = getHeight();
            text(c, "ChillMR", 42, 58, 31, Color.WHITE, Paint.Align.LEFT);
            text(c, "ТВОЁ ПРОСТРАНСТВО В VR", 44, 84, 11, 0xFF91A2AF, Paint.Align.LEFT);
            fill(c, 0xFF111B25, 35, 112, w - 35, h - 35, 24);
            text(c, "Добро пожаловать", 62, 157, 23, Color.WHITE, Paint.Align.LEFT);
            text(c, "Надень VR Box после входа в режим VR.", 62, 184, 13, 0xFF9EADB8, Paint.Align.LEFT);
            float bw = Math.min(260, w * 0.36f);
            enterRect.set(62, 218, 62 + bw, 274);
            fill(c, 0xFF76E6C5, enterRect.left, enterRect.top, enterRect.right, enterRect.bottom, 16);
            text(c, "ВОЙТИ В VR", enterRect.centerX(), 252, 16, 0xFF06110F, Paint.Align.CENTER);
            settingsRect.set(62 + bw + 14, 218, 62 + bw + 174, 274);
            fill(c, 0xFF263441, settingsRect.left, settingsRect.top, settingsRect.right, settingsRect.bottom, 16);
            text(c, "НАСТРОЙКИ", settingsRect.centerX(), 252, 13, Color.WHITE, Paint.Align.CENTER);
            cameraRect.set(62, 291, 62 + bw + 174, 333);
            fill(c, 0xFF1B2934, cameraRect.left, cameraRect.top, cameraRect.right, cameraRect.bottom, 13);
            text(c, cameraGranted ? "КАМЕРА: РАЗРЕШЕНА" : "РАЗРЕШИТЬ ДОСТУП К КАМЕРЕ",
                    cameraRect.centerX(), 317, 12, cameraGranted ? 0xFF76E6C5 : Color.WHITE, Paint.Align.CENTER);
            text(c, sensorAvailable ? "Гироскоп / датчик ориентации: найден" :
                    "Гироскоп / датчик ориентации: не найден", 62, h - 58, 11,
                    sensorAvailable ? 0xFF76E6C5 : 0xFFFF8B8B, Paint.Align.LEFT);
        }

        private void drawVr(Canvas c) {
            float w = getWidth(), h = getHeight(), half = w / 2f;
            c.drawColor(Color.BLACK);
            drawEye(c, 0, half, h, -1);
            drawEye(c, half, w, h, 1);
            p.setColor(0xFF52616D); p.setStrokeWidth(1);
            c.drawLine(half, 0, half, h, p);
            text(c, "НАКЛОНИ ГОЛОВУ • BACK/ТАП ДЛЯ ВЫХОДА", w / 2, 18, 9, 0xFFB5C1C9, Paint.Align.CENTER);
        }

        private void drawEye(Canvas c, float l, float r, float h, int eye) {
            float w = r - l, cx = (l + r) / 2f;
            c.save();
            c.clipRect(l, 0, r, h);
            if (circularMask) {
                Path mask = new Path();
                mask.addCircle(cx, h / 2f, Math.min(w, h) * 0.47f, Path.Direction.CW);
                c.clipPath(mask);
            }
            c.drawColor(0xFF070D14);
            float dx = (float)Math.sin(smoothYaw) * w * 0.20f;
            float dy = (float)Math.sin(smoothPitch) * h * 0.16f;
            float eyeParallax = eye * 5.5f;
            // A simple 3D-like room is drawn independently for each eye.
            p.setColor(0xFF142330);
            Path ceiling = new Path();
            ceiling.moveTo(l, 0); ceiling.lineTo(r, 0);
            ceiling.lineTo(cx + dx + eyeParallax, h * 0.48f + dy);
            ceiling.lineTo(cx + dx + eyeParallax, h * 0.48f + dy);
            ceiling.close(); c.drawPath(ceiling, p);
            p.setColor(0xFF0C151D);
            c.drawRect(l, h * 0.48f + dy, r, h, p);
            p.setColor(0xFF355064); p.setStrokeWidth(1.2f);
            for (int i = -3; i <= 3; i++) {
                c.drawLine(cx + dx + eyeParallax, h * 0.48f + dy,
                        cx + i * w * 0.22f + dx * 0.25f, h, p);
            }
            for (int i = 1; i <= 5; i++) {
                float yy = h * 0.48f + dy + (h * 0.52f) * i / 6f;
                c.drawLine(l, yy, r, yy, p);
            }
            float cardW = w * 0.64f, cardH = h * 0.27f;
            float cardCx = cx + dx * 0.65f + eyeParallax;
            fill(c, 0xE51B2935, cardCx - cardW/2, h*0.30f + dy,
                    cardCx + cardW/2, h*0.30f + dy + cardH, 15);
            text(c, "ChillMR", cardCx, h*0.30f + dy + cardH*0.43f, 22, Color.WHITE, Paint.Align.CENTER);
            text(c, sensorAvailable ? "HEAD TRACKING ACTIVE" : "SENSOR NOT FOUND",
                    cardCx, h*0.30f + dy + cardH*0.70f, 8,
                    sensorAvailable ? 0xFF76E6C5 : 0xFFFF8B8B, Paint.Align.CENTER);
            c.restore();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                float x = e.getX(), y = e.getY();
                if (vrMode) { exitVr(); return true; }
                if (enterRect.contains(x, y)) { enterVr(); return true; }
                if (settingsRect.contains(x, y)) { showSettings(); return true; }
                if (cameraRect.contains(x, y)) { askCamera(); return true; }
            }
            return true;
        }
    }
}
