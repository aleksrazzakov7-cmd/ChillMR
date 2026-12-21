package com.chillmr.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class MainActivity extends Activity implements SensorEventListener {
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private ChillView chillView;
    private float yaw = 0f;
    private float pitch = 0f;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        chillView = new ChillView();
        setContentView(chillView);
    }

    @Override protected void onResume() {
        super.onResume();
        if (rotationSensor != null)
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] matrix = new float[9];
            float[] orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(matrix, event.values);
            SensorManager.getOrientation(matrix, orientation);
            yaw = orientation[0];
            pitch = orientation[1];
            if (chillView != null) chillView.invalidate();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void showSettings() {
        String[] items = {"Калибровка линз", "Яркость и масштаб", "Прозрачность интерфейса", "Чувствительность гироскопа"};
        new AlertDialog.Builder(this)
                .setTitle("Настройки ChillMR")
                .setItems(items, (dialog, which) ->
                        Toast.makeText(this, "Настройка появится в следующей версии", Toast.LENGTH_SHORT).show())
                .setPositiveButton("Закрыть", null)
                .show();
    }

    private class ChillView extends View {
        private final Paint p = new Paint(3);
        private final String[] apps = {"BROWSER", "YOUTUBE", "GORILLA", "CHILLCRAFT", "SETTINGS"};
        private final int[] colors = {0xFF76E6C5, 0xFFFF5555, 0xFFB69CFF, 0xFF8EDBFF, 0xFFAAAAAA};
        private final RectF[] hit = new RectF[5];

        ChillView() {
            super(MainActivity.this);
            for (int i = 0; i < hit.length; i++) hit[i] = new RectF();
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawColor(Color.rgb(5, 7, 10));
            float w = getWidth(), h = getHeight(), half = w / 2f;
            drawEye(canvas, 0, half, h, -0.5f);
            drawEye(canvas, half, w, h, 0.5f);
            p.setColor(0xFF657078);
            p.setTextSize(11);
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("CHILLMR  /  VR HOME", w / 2f, 24, p);
        }

        private void drawEye(Canvas c, float left, float right, float h, float eyeShift) {
            float width = right - left;
            c.save();
            c.clipRect(left, 0, right, h);
            float driftX = (float)Math.sin(yaw) * width * 0.035f * eyeShift;
            float driftY = (float)Math.sin(pitch) * h * 0.025f;
            p.setColor(0xFF101820);
            c.drawRoundRect(new RectF(left + 18, 38, right - 18, h - 110), 22, 22, p);
            p.setColor(0xFF9AAAB5);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(10);
            c.drawText("WELCOME BACK", left + 36 + driftX, 76 + driftY, p);
            p.setColor(Color.WHITE);
            p.setTextSize(25);
            p.setFakeBoldText(true);
            c.drawText("ChillMR", left + 36 + driftX, 110 + driftY, p);
            p.setFakeBoldText(false);
            p.setColor(0xFF84939D);
            p.setTextSize(11);
            c.drawText("Your space. Your world.", left + 36 + driftX, 132 + driftY, p);

            float dockLeft = left + 24;
            float dockRight = right - 24;
            float dockTop = h - 91;
            p.setColor(0xDD151D25);
            c.drawRoundRect(new RectF(dockLeft, dockTop, dockRight, h - 18), 25, 25, p);
            float slot = (dockRight - dockLeft) / apps.length;
            for (int i = 0; i < apps.length; i++) {
                float cx = dockLeft + slot * (i + 0.5f);
                p.setColor(colors[i]);
                c.drawCircle(cx, dockTop + 23, 8, p);
                p.setColor(Color.WHITE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(7.5f);
                c.drawText(apps[i], cx, dockTop + 48, p);
                if (eyeShift < 0) hit[i].set(cx - slot / 2, dockTop, cx + slot / 2, h - 18);
            }
            c.restore();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                float x = e.getX(), y = e.getY();
                for (int i = 0; i < hit.length; i++) {
                    if (hit[i].contains(x, y)) {
                        if (i == 4) showSettings();
                        else Toast.makeText(MainActivity.this, apps[i] + " — подключим позже", Toast.LENGTH_SHORT).show();
                        return true;
                    }
                }
            }
            return true;
        }
    }
}
