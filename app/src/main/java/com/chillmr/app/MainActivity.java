package com.chillmr.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;
import android.app.ProgressDialog;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class MainActivity extends Activity implements SensorEventListener {
    private static final int CAMERA_REQUEST = 41;
    private static final int GORILLA_PICK_REQUEST = 42;
    private static final String[] HEADSETS = {
            "VR Box 1.0", "VR Box 2.0", "VR Box 3.0", "VR Box 4.0",
            "Google Cardboard", "Универсальный профиль"
    };

    private SensorManager sensors;
    private Sensor rotationSensor, gyroSensor, accelSensor, magnetSensor;
    private ChillView ui;
    private final Handler handler = new Handler();
    private ZipFile gorillaZip;
    private WebView gorillaWeb;
    private boolean pendingGorillaLaunch;
    private String page = "boot";
    private String headset = "VR Box 2.0";
    private boolean cameraGranted;
    private boolean cameraAvailable;
    private boolean sensorAvailable;
    private boolean physicalGyro;
    private boolean circularLens = true;
    private float sensitivity = 1f;
    private float smoothing = .18f;
    private float targetYaw, targetPitch, yaw, pitch;
    private long lastGyroTime;
    private float gyroYaw, gyroPitch;
    private int bootStep;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        rotationSensor = sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        if (rotationSensor == null) rotationSensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        gyroSensor = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        accelSensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetSensor = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        physicalGyro = gyroSensor != null;
        sensorAvailable = rotationSensor != null || physicalGyro;
        cameraAvailable = getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
        cameraGranted = Build.VERSION.SDK_INT < 23 ||
                checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        android.content.SharedPreferences saved = getSharedPreferences("chillmr_settings", MODE_PRIVATE);
        headset = saved.getString("headset", headset);
        sensitivity = saved.getFloat("sensitivity", sensitivity);
        smoothing = saved.getFloat("smoothing", smoothing);
        circularLens = saved.getBoolean("circularLens", circularLens);
        ui = new ChillView();
        setContentView(ui);
        restoreGorillaArchive();
        runBootCheck();
    }

    private void runBootCheck() {
        page = "boot";
        bootStep = 0;
        ui.invalidate();
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                bootStep++;
                if (bootStep < 5) {
                    ui.invalidate();
                    handler.postDelayed(this, 420);
                } else {
                    page = "home";
                    ui.invalidate();
                }
            }
        }, 420);
    }

    @Override protected void onResume() {
        super.onResume();
        if ("vr".equals(page)) registerHeadSensors();
        if ("gorilla".equals(page) && gorillaWeb != null) gorillaWeb.onResume();
    }

    @Override protected void onPause() {
        super.onPause();
        sensors.unregisterListener(this);
        if (gorillaWeb != null) gorillaWeb.onPause();
    }

    @Override protected void onDestroy() {
        if (gorillaWeb != null) {
            gorillaWeb.loadUrl("about:blank");
            gorillaWeb.destroy();
            gorillaWeb = null;
        }
        if (gorillaZip != null) {
            try { gorillaZip.close(); } catch (Exception ignored) { }
            gorillaZip = null;
        }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if ("gorilla".equals(page)) {
            returnFromGorilla();
        } else if ("vr".equals(page)) {
            exitVr();
        } else if ("profiles".equals(page)) {
            page = "settings";
            ui.invalidate();
        } else if ("settings".equals(page)) {
            page = "home";
            ui.invalidate();
        } else {
            super.onBackPressed();
        }
    }

    private void restoreGorillaArchive() {
        File archive = new File(getFilesDir(), "gorilla_world_import.apk");
        if (!archive.isFile()) return;
        try {
            ZipFile candidate = new ZipFile(archive);
            if (candidate.getEntry("assets/www/index.html") != null &&
                    candidate.getEntry("assets/www/game.js") != null) {
                gorillaZip = candidate;
            } else {
                candidate.close();
                archive.delete();
            }
        } catch (Exception ignored) {
            archive.delete();
        }
    }

    private void openGorilla() {
        if (gorillaZip == null) {
            chooseGorillaApk();
            return;
        }
        if (!cameraGranted) {
            pendingGorillaLaunch = true;
            requestCamera();
            return;
        }
        showGorillaWeb();
    }

    private void chooseGorillaApk() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/vnd.android.package-archive", "application/octet-stream"
        });
        pick.putExtra(Intent.EXTRA_TITLE, "Выбери Gorilla World_1_17.apk");
        try {
            startActivityForResult(pick, GORILLA_PICK_REQUEST);
        } catch (Exception e) {
            toast("Не удалось открыть выбор APK-файла.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != GORILLA_PICK_REQUEST || resultCode != RESULT_OK ||
                data == null || data.getData() == null) return;
        Uri uri = data.getData();
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("Импортирую Gorilla World…");
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {
            File temp = new File(getCacheDir(), "gorilla_world_import.tmp");
            File destination = new File(getFilesDir(), "gorilla_world_import.apk");
            String error = null;
            ZipFile imported = null;
            try {
                InputStream input = getContentResolver().openInputStream(uri);
                if (input == null) throw new Exception("Файл не удалось открыть");
                try (InputStream in = input; FileOutputStream out = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[65536];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                }
                ZipFile check = new ZipFile(temp);
                boolean valid = check.getEntry("assets/www/index.html") != null &&
                        check.getEntry("assets/www/game.js") != null &&
                        check.getEntry("assets/www/style.css") != null;
                check.close();
                if (!valid) throw new Exception("В APK не найдены файлы Gorilla World");
                if (destination.exists() && !destination.delete())
                    throw new Exception("Не удалось заменить старый импорт");
                if (!temp.renameTo(destination)) throw new Exception("Не удалось сохранить APK");
                imported = new ZipFile(destination);
            } catch (Exception e) {
                error = e.getMessage() == null ? "Ошибка чтения APK" : e.getMessage();
                temp.delete();
            }
            final ZipFile ready = imported;
            final String failure = error;
            runOnUiThread(() -> {
                progress.dismiss();
                if (failure != null || ready == null) {
                    toast("Импорт не удался: " + (failure == null ? "неизвестная ошибка" : failure));
                    return;
                }
                if (gorillaZip != null) {
                    try { gorillaZip.close(); } catch (Exception ignored) { }
                }
                gorillaZip = ready;
                toast("Gorilla World импортирована. Открываю игру.");
                if (!cameraGranted) {
                    pendingGorillaLaunch = true;
                    requestCamera();
                } else {
                    showGorillaWeb();
                }
            });
        }).start();
    }

    private void showGorillaWeb() {
        if (gorillaZip == null) {
            toast("Сначала выбери APK Gorilla World.");
            chooseGorillaApk();
            return;
        }
        if (gorillaWeb == null) {
            gorillaWeb = new WebView(this);
            WebSettings settings = gorillaWeb.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setDatabaseEnabled(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setSupportZoom(false);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            gorillaWeb.setBackgroundColor(Color.BLACK);
            gorillaWeb.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            gorillaWeb.setWebChromeClient(new WebChromeClient() {
                @Override public void onPermissionRequest(PermissionRequest request) {
                    runOnUiThread(() -> {
                        boolean video = false;
                        for (String resource : request.getResources()) {
                            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) video = true;
                        }
                        if (video && cameraGranted) {
                            request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
                        } else {
                            request.deny();
                            if (video && !cameraGranted) requestCamera();
                        }
                    });
                }
            });
            gorillaWeb.setWebViewClient(new WebViewClient() {
                @Override public WebResourceResponse shouldInterceptRequest(
                        WebView view, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    if ("gorilla.local".equals(uri.getHost())) return readGorillaAsset(uri.getPath());
                    return super.shouldInterceptRequest(view, request);
                }
            });
        }
        page = "gorilla";
        setContentView(gorillaWeb);
        gorillaWeb.onResume();
        gorillaWeb.loadUrl("https://gorilla.local/index.html");
    }

    private WebResourceResponse readGorillaAsset(String requestedPath) {
        try {
            String path = requestedPath == null ? "index.html" : requestedPath;
            while (path.startsWith("/")) path = path.substring(1);
            if (path.length() == 0) path = "index.html";
            if (path.contains("..")) return missingAsset();
            ZipEntry entry = gorillaZip.getEntry("assets/www/" + path);
            if (entry == null || entry.isDirectory()) return missingAsset();
            String lower = path.toLowerCase(java.util.Locale.US);
            String mime = "application/octet-stream";
            if (lower.endsWith(".html")) mime = "text/html";
            else if (lower.endsWith(".js")) mime = "application/javascript";
            else if (lower.endsWith(".css")) mime = "text/css";
            else if (lower.endsWith(".json")) mime = "application/json";
            else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) mime = "image/jpeg";
            else if (lower.endsWith(".png")) mime = "image/png";
            else if (lower.endsWith(".ttf")) mime = "font/ttf";
            else if (lower.endsWith(".wasm")) mime = "application/wasm";
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-store");
            return new WebResourceResponse(mime, "UTF-8", 200, "OK", headers,
                    gorillaZip.getInputStream(entry));
        } catch (Exception e) {
            return missingAsset();
        }
    }

    private WebResourceResponse missingAsset() {
        Map<String, String> headers = new HashMap<>();
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", headers,
                new ByteArrayInputStream("Asset not found".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private void returnFromGorilla() {
        if (gorillaWeb != null) gorillaWeb.loadUrl("about:blank");
        page = "home";
        setContentView(ui);
        ui.invalidate();
    }

    private void registerHeadSensors() {
        sensors.unregisterListener(this);
        if (rotationSensor != null) {
            sensors.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
        } else if (gyroSensor != null) {
            sensors.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    private void enterVr() {
        page = "vr";
        targetYaw = targetPitch = yaw = pitch = 0;
        lastGyroTime = 0;
        registerHeadSensors();
        ui.invalidate();
        if (!sensorAvailable) toast("Датчик ориентации не найден. VR откроется без поворота головы.");
    }

    private void exitVr() {
        sensors.unregisterListener(this);
        page = "home";
        ui.invalidate();
    }

    private void requestCamera() {
        if (!cameraAvailable) {
            toast("Камера на устройстве не найдена.");
            return;
        }
        if (Build.VERSION.SDK_INT < 23 ||
                checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraGranted = true;
            toast("Доступ к камере уже разрешён.");
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_REQUEST);
        }
        ui.invalidate();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == CAMERA_REQUEST) {
            cameraGranted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            toast(cameraGranted ? "Камера разрешена." : "Доступ к камере не разрешён.");
            if (pendingGorillaLaunch) {
                pendingGorillaLaunch = false;
                if (cameraGranted) showGorillaWeb();
            }
            ui.invalidate();
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR ||
                event.sensor.getType() == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            float[] matrix = new float[9];
            float[] remapped = new float[9];
            float[] orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(matrix, event.values);
            SensorManager.remapCoordinateSystem(matrix, SensorManager.AXIS_Y,
                    SensorManager.AXIS_MINUS_X, remapped);
            SensorManager.getOrientation(remapped, orientation);
            targetYaw = orientation[0] * sensitivity;
            targetPitch = orientation[1] * sensitivity;
        } else if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            long now = event.timestamp;
            if (lastGyroTime != 0) {
                float dt = Math.min((now - lastGyroTime) / 1000000000f, .05f);
                gyroYaw += event.values[1] * dt;
                gyroPitch += event.values[0] * dt;
                targetYaw = gyroYaw * sensitivity;
                targetPitch = gyroPitch * sensitivity;
            }
            lastGyroTime = now;
        }
        float follow = Math.max(.04f, Math.min(.85f, 1f - smoothing));
        yaw += (targetYaw - yaw) * follow;
        pitch += (targetPitch - pitch) * follow;
        if (ui != null) ui.invalidate();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private class ChillView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF enter = new RectF(), settings = new RectF(), camera = new RectF();
        private final RectF browser = new RectF(), youtube = new RectF(), gorilla = new RectF();
        private final RectF craft = new RectF(), store = new RectF(), back = new RectF();
        private final RectF profile = new RectF(), cameraSetting = new RectF();
        private final RectF sensTrack = new RectF(), smoothTrack = new RectF();
        private final RectF[] profileCards = new RectF[HEADSETS.length];

        ChillView() {
            super(MainActivity.this);
            setFocusable(true);
            for (int i = 0; i < profileCards.length; i++) profileCards[i] = new RectF();
        }

        private void rounded(Canvas c, int color, float l, float t, float r, float b, float radius) {
            p.setColor(color); p.setStyle(Paint.Style.FILL);
            c.drawRoundRect(l, t, r, b, radius, radius, p);
        }

        private void outline(Canvas c, int color, float l, float t, float r, float b, float radius, float width) {
            p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width);
            c.drawRoundRect(l, t, r, b, radius, radius, p);
            p.setStyle(Paint.Style.FILL);
        }

        private void label(Canvas c, String value, float x, float y, float size, int color, Paint.Align align, boolean bold) {
            p.setColor(color); p.setTextSize(size); p.setTextAlign(align);
            p.setTypeface(android.graphics.Typeface.create("sans-serif", bold ?
                    android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
            c.drawText(value, x, y, p);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float scale = Math.min(getWidth() / 900f, getHeight() / 420f);
            canvas.save();
            canvas.translate((getWidth() - 900f * scale) / 2f, (getHeight() - 420f * scale) / 2f);
            canvas.scale(scale, scale);
            if ("boot".equals(page)) drawBoot(canvas);
            else if ("home".equals(page)) drawHome(canvas);
            else if ("settings".equals(page)) drawSettings(canvas);
            else if ("profiles".equals(page)) drawProfiles(canvas);
            else drawVr(canvas);
            canvas.restore();
        }

        private void drawBoot(Canvas c) {
            c.drawColor(0xFFF7F8FA);
            p.setShader(new android.graphics.RadialGradient(450, 205, 310,
                    new int[]{0xFFFFFFFF, 0xFFE9EDF2}, null, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 900, 420, p); p.setShader(null);
            label(c, "ChillMR", 450, 158, 48, 0xFF101820, Paint.Align.CENTER, true);
            label(c, "ПОДГОТОВКА VR", 450, 188, 13, 0xFF6D7782, Paint.Align.CENTER, true);
            rounded(c, 0xFFE0E4E9, 330, 225, 570, 232, 4);
            rounded(c, 0xFF161D25, 330, 225, 330 + 240 * bootStep / 5f, 232, 4);
            String[] checks = {"Проверка датчиков", "Проверка гироскопа", "Проверка камеры",
                    "Загрузка профиля очков", "Подготовка VR-экрана"};
            label(c, checks[Math.min(bootStep, 4)], 450, 265, 15, 0xFF202832, Paint.Align.CENTER, true);
            label(c, "Проверка доступности, не запуск камеры", 450, 292, 11, 0xFF7C8792, Paint.Align.CENTER, false);
        }

        private void drawHome(Canvas c) {
            c.drawColor(0xFFF4F6F8);
            p.setShader(new android.graphics.LinearGradient(0, 0, 900, 420,
                    new int[]{0xFFFFFFFF, 0xFFF1F4F7, 0xFFE8EDF2}, null, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 900, 420, p); p.setShader(null);
            label(c, "ChillMR", 44, 54, 31, 0xFF101820, Paint.Align.LEFT, true);
            label(c, "ТВОЁ ПРОСТРАНСТВО В VR", 46, 76, 10, 0xFF68737E, Paint.Align.LEFT, true);
            rounded(c, 0xBFFFFFFF, 28, 94, 872, 392, 28);
            outline(c, 0xFFDCE2E8, 28, 94, 872, 392, 28, 1.2f);
            label(c, "Добро пожаловать", 54, 135, 23, 0xFF17212B, Paint.Align.LEFT, true);
            label(c, headset + "  ·  " + (sensorAvailable ? "датчики доступны" : "датчик не найден"),
                    55, 157, 11, 0xFF68737E, Paint.Align.LEFT, false);

            enter.set(54, 183, 495, 252);
            rounded(c, 0xDFFFFFFF, enter.left, enter.top, enter.right, enter.bottom, 34);
            outline(c, 0xFF9BA7B2, enter.left, enter.top, enter.right, enter.bottom, 34, 1.4f);
            label(c, "ВОЙТИ В VR", enter.centerX(), 225, 20, 0xFF111820, Paint.Align.CENTER, true);
            settings.set(54, 266, 495, 326);
            rounded(c, 0xAFFFFFFF, settings.left, settings.top, settings.right, settings.bottom, 30);
            outline(c, 0xFFB7C0C9, settings.left, settings.top, settings.right, settings.bottom, 30, 1.2f);
            label(c, "НАСТРОЙКИ И КАЛИБРОВКА", settings.centerX(), 303, 15, 0xFF1B2530, Paint.Align.CENTER, true);

            label(c, "ПРИЛОЖЕНИЯ", 535, 135, 13, 0xFF303A44, Paint.Align.LEFT, true);
            browser.set(535, 151, 690, 213); youtube.set(703, 151, 858, 213);
            gorilla.set(535, 224, 690, 286); craft.set(703, 224, 858, 286);
            appCard(c, browser, "BROWSER", "WEB", 0xFFEDF1F5);
            appCard(c, youtube, "YOUTUBE", "VIDEO", 0xFFEDF1F5);
            appCard(c, gorilla, "GORILLA", "WORLD", 0xFFEDF1F5);
            appCard(c, craft, "CHILLCRAFT", "GAME", 0xFFEDF1F5);
            store.set(535, 300, 858, 348);
            rounded(c, 0xFF202832, store.left, store.top, store.right, store.bottom, 16);
            label(c, "МАГАЗИН ИГР", store.centerX(), 330, 13, Color.WHITE, Paint.Align.CENTER, true);
            label(c, cameraGranted ? "КАМЕРА: РАЗРЕШЕНА" :
                    (cameraAvailable ? "КАМЕРА: ДОСТУП НЕ ЗАПРАШИВАЛИ" : "КАМЕРА НЕ НАЙДЕНА"),
                    55, 365, 10, cameraGranted ? 0xFF287B55 : 0xFF6C7782, Paint.Align.LEFT, false);
        }

        private void appCard(Canvas c, RectF r, String name, String sub, int color) {
            rounded(c, color, r.left, r.top, r.right, r.bottom, 15);
            outline(c, 0xFFD7DEE5, r.left, r.top, r.right, r.bottom, 15, 1);
            label(c, name, r.centerX(), r.centerY() - 1, 12, 0xFF18212B, Paint.Align.CENTER, true);
            label(c, sub, r.centerX(), r.centerY() + 15, 8, 0xFF77828D, Paint.Align.CENTER, true);
        }

        private void drawSettings(Canvas c) {
            c.drawColor(0xFF10151C);
            rounded(c, 0xFF1B222B, 22, 18, 878, 402, 25);
            label(c, "НАСТРОЙКИ CHILLMR", 52, 60, 23, Color.WHITE, Paint.Align.LEFT, true);
            label(c, "VR-очки, датчики и управление", 54, 82, 11, 0xFF9CA8B5, Paint.Align.LEFT, false);
            back.set(755, 34, 844, 70);
            rounded(c, 0xFF303A46, back.left, back.top, back.right, back.bottom, 18);
            label(c, "НАЗАД", back.centerX(), 57, 11, Color.WHITE, Paint.Align.CENTER, true);

            profile.set(50, 105, 850, 158);
            settingCard(c, profile, "МОДЕЛЬ VR-ОЧКОВ", headset + "  ·  профили линз");
            cameraSetting.set(50, 169, 850, 219);
            settingCard(c, cameraSetting, "КАМЕРА ДЛЯ ОТСЛЕЖИВАНИЯ РУК",
                    cameraGranted ? "Разрешение получено" : "Нажми, чтобы проверить разрешение");

            label(c, "ЧУВСТВИТЕЛЬНОСТЬ ГИРОСКОПА", 54, 251, 11, 0xFFDCE3EA, Paint.Align.LEFT, true);
            sensTrack.set(54, 264, 845, 274);
            slider(c, sensTrack, sensitivity, .3f, 2.5f);
            label(c, String.format(java.util.Locale.US, "%.1fx", sensitivity), 845, 255, 11, 0xFFFFFFFF, Paint.Align.RIGHT, true);

            label(c, "ПЛАВНОСТЬ ПОВОРОТА", 54, 307, 11, 0xFFDCE3EA, Paint.Align.LEFT, true);
            smoothTrack.set(54, 320, 845, 330);
            slider(c, smoothTrack, smoothing, .05f, .85f);
            label(c, String.format(java.util.Locale.US, "%.2f", smoothing), 845, 311, 11, 0xFFFFFFFF, Paint.Align.RIGHT, true);

            label(c, (physicalGyro ? "Физический гироскоп найден" :
                    "Физический гироскоп не найден") + "  ·  " +
                    (rotationSensor != null ? "датчик ориентации найден" : "датчик ориентации не найден"),
                    54, 365, 10, physicalGyro ? 0xFF72D7A5 : 0xFFFFB36B, Paint.Align.LEFT, false);
            label(c, "Автонастройка датчиков запускается при входе в VR", 54, 380, 9, 0xFF8793A0, Paint.Align.LEFT, false);
            label(c, "Точная коррекция линз и IPD будет добавлена после калибровки.", 54, 393, 8, 0xFF8793A0, Paint.Align.LEFT, false);
        }

        private void settingCard(Canvas c, RectF r, String title, String value) {
            rounded(c, 0xFF252E39, r.left, r.top, r.right, r.bottom, 14);
            label(c, title, r.left + 18, r.top + 20, 10, 0xFF9EABB8, Paint.Align.LEFT, true);
            label(c, value, r.left + 18, r.top + 40, 14, Color.WHITE, Paint.Align.LEFT, true);
            label(c, "›", r.right - 24, r.centerY() + 7, 25, 0xFFB9C4CE, Paint.Align.CENTER, false);
        }

        private void slider(Canvas c, RectF r, float value, float min, float max) {
            rounded(c, 0xFF3A4551, r.left, r.top, r.right, r.bottom, 5);
            float x = r.left + (r.right - r.left) * ((value - min) / (max - min));
            rounded(c, 0xFF8DA0B2, r.left, r.top, x, r.bottom, 5);
            p.setColor(Color.WHITE); c.drawCircle(x, r.centerY(), 8, p);
        }

        private void drawProfiles(Canvas c) {
            c.drawColor(0xFF10151C);
            label(c, "ВЫБЕРИ СВОИ VR-ОЧКИ", 50, 52, 22, Color.WHITE, Paint.Align.LEFT, true);
            label(c, "Профиль можно будет изменить позже", 52, 75, 11, 0xFF9CA8B5, Paint.Align.LEFT, false);
            back.set(755, 30, 844, 66);
            rounded(c, 0xFF303A46, back.left, back.top, back.right, back.bottom, 18);
            label(c, "НАЗАД", back.centerX(), 53, 11, Color.WHITE, Paint.Align.CENTER, true);
            for (int i = 0; i < HEADSETS.length; i++) {
                int col = i % 3, row = i / 3;
                float l = 50 + col * 270, t = 105 + row * 125;
                RectF r = profileCards[i];
                r.set(l, t, l + 245, t + 98);
                boolean selected = HEADSETS[i].equals(headset);
                rounded(c, selected ? 0xFF354454 : 0xFF222B35, r.left, r.top, r.right, r.bottom, 17);
                outline(c, selected ? 0xFFB7D4EC : 0xFF3D4956, r.left, r.top, r.right, r.bottom, 17, selected ? 2 : 1);
                label(c, HEADSETS[i], r.centerX(), r.centerY() - 4, 15, Color.WHITE, Paint.Align.CENTER, true);
                label(c, selected ? "ВЫБРАНО" : "ВЫБРАТЬ ПРОФИЛЬ",
                        r.centerX(), r.centerY() + 21, 9, selected ? 0xFF9DD4FF : 0xFFABB7C3, Paint.Align.CENTER, true);
            }
            label(c, "Параметры линз профиля можно будет подстроить вручную.", 50, 370, 10, 0xFF9CA8B5, Paint.Align.LEFT, false);
        }

        private void drawVr(Canvas c) {
            c.drawColor(Color.BLACK);
            float[][] centers = {{225, 205}, {675, 205}};
            float radius = 174;
            for (int eye = 0; eye < 2; eye++) {
                c.save();
                Path lens = new Path();
                lens.addCircle(centers[eye][0], centers[eye][1], radius, Path.Direction.CW);
                if (circularLens) c.clipPath(lens);
                else c.clipRect(eye == 0 ? 0 : 450, 0, eye == 0 ? 450 : 900, 420);
                float cx = centers[eye][0], cy = centers[eye][1];
                c.drawColor(0xFF101820);
                float dx = (float)Math.sin(yaw) * 55;
                float dy = (float)Math.sin(pitch) * 34;
                p.setColor(0xFF1E3445);
                Path sky = new Path();
                sky.moveTo(eye == 0 ? 0 : 450, 0); sky.lineTo(eye == 0 ? 450 : 900, 0);
                sky.lineTo(cx + dx, cy + dy); sky.close(); c.drawPath(sky, p);
                p.setColor(0xFF263B32);
                c.drawRect(eye == 0 ? 0 : 450, cy + dy, eye == 0 ? 450 : 900, 420, p);
                p.setColor(0xFF6F8B77); p.setStrokeWidth(1.3f);
                for (int i = -3; i <= 3; i++) {
                    c.drawLine(cx + dx, cy + dy, cx + i * 65, 420, p);
                }
                for (int i = 1; i <= 4; i++) {
                    float y = cy + dy + (420 - cy - dy) * i / 5f;
                    c.drawLine(eye == 0 ? 0 : 450, y, eye == 0 ? 450 : 900, y, p);
                }
                rounded(c, 0xC9222B35, cx - 120 + dx * .2f, cy - 40 + dy * .2f,
                        cx + 120 + dx * .2f, cy + 40 + dy * .2f, 18);
                label(c, "ChillMR", cx + dx * .2f, cy + 2 + dy * .2f, 20, Color.WHITE, Paint.Align.CENTER, true);
                c.restore();
            }
            label(c, "VR BOX  ·  НАЖМИ, ЧТОБЫ ВЫЙТИ", 450, 24, 10, 0xFFDCE5ED, Paint.Align.CENTER, true);
            label(c, sensorAvailable ? "ДАТЧИКИ АКТИВНЫ" : "ДАТЧИКИ НЕ НАЙДЕНЫ",
                    450, 405, 9, sensorAvailable ? 0xFF8CE2B5 : 0xFFFFA06F, Paint.Align.CENTER, true);
            postInvalidateDelayed(16);
        }

        private boolean hit(RectF r, float x, float y) { return r.contains(x, y); }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_UP) return true;
            float scale = Math.min(getWidth() / 900f, getHeight() / 420f);
            float ox = (getWidth() - 900f * scale) / 2f;
            float oy = (getHeight() - 420f * scale) / 2f;
            float x = (event.getX() - ox) / scale;
            float y = (event.getY() - oy) / scale;
            if ("boot".equals(page)) return true;
            if ("home".equals(page)) {
                if (hit(enter, x, y)) enterVr();
                else if (hit(settings, x, y)) { page = "settings"; invalidate(); }
                else if (hit(browser, x, y)) toast("Браузер подключим следующим этапом.");
                else if (hit(youtube, x, y)) toast("YouTube подключим следующим этапом.");
                else if (hit(gorilla, x, y)) openGorilla();
                else if (hit(craft, x, y)) toast("ChillCraft будет отдельным игровым разделом.");
                else if (hit(store, x, y)) toast("Магазин игр появится в следующем этапе.");
                return true;
            }
            if ("settings".equals(page)) {
                if (hit(back, x, y)) { page = "home"; invalidate(); }
                else if (hit(profile, x, y)) { page = "profiles"; invalidate(); }
                else if (hit(cameraSetting, x, y)) requestCamera();
                else if (y >= sensTrack.top - 18 && y <= sensTrack.bottom + 18) {
                    sensitivity = .3f + Math.max(0, Math.min(1, (x - sensTrack.left) / sensTrack.width())) * 2.2f;
                    getSharedPreferences("chillmr_settings", MODE_PRIVATE).edit().putFloat("sensitivity", sensitivity).apply();
                    invalidate();
                } else if (y >= smoothTrack.top - 18 && y <= smoothTrack.bottom + 18) {
                    smoothing = .05f + Math.max(0, Math.min(1, (x - smoothTrack.left) / smoothTrack.width())) * .8f;
                    getSharedPreferences("chillmr_settings", MODE_PRIVATE).edit().putFloat("smoothing", smoothing).apply();
                    invalidate();
                }
                return true;
            }
            if ("profiles".equals(page)) {
                if (hit(back, x, y)) { page = "settings"; invalidate(); return true; }
                for (int i = 0; i < profileCards.length; i++) {
                    if (hit(profileCards[i], x, y)) {
                        headset = HEADSETS[i];
                        circularLens = !headset.contains("Универсальный");
                        getSharedPreferences("chillmr_settings", MODE_PRIVATE).edit()
                                .putString("headset", headset).putBoolean("circularLens", circularLens).apply();
                        page = "settings";
                        invalidate();
                        toast("Выбран профиль: " + headset);
                        return true;
                    }
                }
                return true;
            }
            if ("vr".equals(page)) { exitVr(); return true; }
            return true;
        }
    }
}