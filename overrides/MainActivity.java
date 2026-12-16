package com.afterdarkz.astrx;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import android.os.Build;
import android.provider.Settings;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class MainActivity extends Activity {
    static { System.loadLibrary("astryx"); }

    private static native int nativeModuleCount();
    private static native String nativeModuleName(int index);
    private static native String nativeModuleCategory(int index);
    private static native boolean nativeModuleEnabled(int index);
    private static native void nativeSetModuleEnabled(String name, boolean enabled);

    private static final int GOLD = Color.rgb(205, 164, 55);
    private static final int INK = Color.rgb(38, 42, 51);
    private static final int MUTED = Color.rgb(119, 125, 137);
    private static final int PAGE = Color.rgb(246, 247, 250);
    private static final Object ANIMATED_TAG = new Object();
    private static final int REQUEST_IMPORT_MINECRAFT_RESOURCE = 7401;
    private static final int REQUEST_EXPORT_CONFIG = 7402;
    private static final int REQUEST_IMPORT_CONFIG = 7403;

    private LinearLayout root;
    private LinearLayout content;
    private ScrollView scroll;
    private SharedPreferences prefs;
    private String currentPage = "Home";

    private GradientDrawable rounded(int color, int radius, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (strokeColor != Color.TRANSPARENT) d.setStroke(dp(1), strokeColor);
        return d;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("astryx_settings", MODE_PRIVATE);

        for (int i = 0; i < nativeModuleCount(); i++) {
            String name = nativeModuleName(i);
            if (prefs.contains("module:" + name)) {
                nativeSetModuleEnabled(name, prefs.getBoolean("module:" + name, false));
            }
        }

        getWindow().setStatusBarColor(PAGE);
        getWindow().setNavigationBarColor(PAGE);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );

        buildShell();
        showPage("Home");
        showWelcome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs != null && prefs.getBoolean("pending_hud_overlay", false)) {
            prefs.edit().putBoolean("pending_hud_overlay", false).apply();
            if (Settings.canDrawOverlays(this)) {
                startHudOverlay();
            } else {
                Toast.makeText(this, "Permiso de ventanas superpuestas no concedido.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void requestHudOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            prefs.edit().putBoolean("pending_hud_overlay", true).apply();
            Intent permission = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );
            try {
                startActivity(permission);
            } catch (RuntimeException error) {
                prefs.edit().putBoolean("pending_hud_overlay", false).apply();
                Toast.makeText(this, "No se pudo abrir el permiso de superposición.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        startHudOverlay();
    }

    private void startHudOverlay() {
        Intent service = new Intent(this, HudOverlayService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(service);
            } else {
                startService(service);
            }
            Toast.makeText(this, "ASTRYX HUD activado. Abre Minecraft cuando quieras.", Toast.LENGTH_LONG).show();
        } catch (RuntimeException error) {
            Toast.makeText(this, "Android no permitió iniciar el HUD. Revisa el permiso y vuelve a intentarlo.", Toast.LENGTH_LONG).show();
        }
    }

    private void stopHudOverlay() {
        stopService(new Intent(this, HudOverlayService.class));
        Toast.makeText(this, "ASTRYX HUD detenido.", Toast.LENGTH_SHORT).show();
    }

    private void showWelcome() {
        FrameLayout splash = new FrameLayout(this);
        splash.setBackgroundColor(PAGE);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(26), dp(34), dp(26), dp(30));
        panel.setBackground(rounded(Color.WHITE, 26, Color.rgb(232, 235, 241)));

        TextView emblem = label("✦", 38, GOLD, true);
        emblem.setGravity(Gravity.CENTER);

        TextView title = label("¡Bienvenido a ASTRYX!", 25, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(14), 0, dp(8));

        TextView subtitle = label(
            "Tu panel de personalización para Bedrock Android",
            13, MUTED, false
        );
        subtitle.setGravity(Gravity.CENTER);

        TextView enter = label("ENTRAR A ASTRYX   ›", 14, Color.WHITE, true);
        enter.setGravity(Gravity.CENTER);
        enter.setPadding(dp(24), dp(14), dp(24), dp(14));
        enter.setBackground(rounded(GOLD, 16, Color.TRANSPARENT));
        LinearLayout.LayoutParams enterParams = new LinearLayout.LayoutParams(-1, -2);
        enterParams.setMargins(0, dp(26), 0, 0);

        panel.addView(emblem);
        panel.addView(title);
        panel.addView(subtitle);
        panel.addView(enter, enterParams);

        FrameLayout.LayoutParams panelParams =
            new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        panelParams.leftMargin = dp(22);
        panelParams.rightMargin = dp(22);
        splash.addView(panel, panelParams);

        setContentView(splash);

        panel.setAlpha(0f);
        panel.setScaleX(0.94f);
        panel.setScaleY(0.94f);
        panel.setTranslationY(dp(18));
        panel.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(520)
            .setInterpolator(new DecelerateInterpolator())
            .start();

        emblem.setAlpha(0f);
        emblem.animate().alpha(1f).setStartDelay(180).setDuration(360).start();

        enter.setOnClickListener(v -> {
            enter.setEnabled(false);
            enter.animate()
                .scaleX(0.97f)
                .scaleY(0.97f)
                .setDuration(90)
                .withEndAction(() -> splash.animate()
                    .alpha(0f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(this::enterClient)
                    .start())
                .start();
        });
    }

    private void enterClient() {
        setContentView(root);
        root.setAlpha(0f);
        root.setTranslationY(dp(14));
        root.setScaleX(0.985f);
        root.setScaleY(0.985f);
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(380)
            .setInterpolator(new DecelerateInterpolator())
            .start();
        scroll.post(this::animateVisibleRows);
    }

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(12));
        root.setBackgroundColor(PAGE);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.VERTICAL);

        TextView logo = label("✦  ASTRYX", 27, INK, true);
        logo.setGravity(Gravity.CENTER);

        header.addView(logo);
        header.setPadding(0, dp(4), 0, dp(16));
        root.addView(header);

        scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        scroll.setOnScrollChangeListener(
            (View v, int x, int y, int oldX, int oldY) -> animateVisibleRows()
        );

        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(0, dp(8), 0, 0);

        String[] pages = {"Home", "HUD", "Visual", "Movement", "Apps", "Info"};
        for (String page : pages) {
            TextView b = label(page, 11, INK, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(7), dp(12), dp(7), dp(12));
            b.setOnClickListener(v -> showPage(page));
            nav.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }

        root.addView(nav);
    }

    private void showPage(String page) {
        if (page.equals(currentPage) && content.getChildCount() > 0) return;

        content.animate().cancel();
        long outDuration = content.getChildCount() == 0 ? 0 : 110;
        content.animate()
            .alpha(0f)
            .translationY(dp(7))
            .setDuration(outDuration)
            .withEndAction(() -> {
                currentPage = page;
                content.removeAllViews();
                renderPage(page);
                scroll.scrollTo(0, 0);

                content.setAlpha(0f);
                content.setTranslationY(dp(9));
                content.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(230)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

                scroll.post(this::animateVisibleRows);
            })
            .start();
    }

    private void renderPage(String page) {
        if (page.equals("Home")) {
            addNavCard("Minecraft Bedrock", "Comprobar instalación, abrir el juego e importar recursos", "Minecraft");
            addNavCard("HUD", "FPS, CPS, Armor HUD, Tab List, Zoom y más", "HUD");
            addNavCard("Visual", "Preferencias de apariencia y vista", "Visual");
            addNavCard("Movement & Controls", "Controles y ajustes de movimiento", "Movement");
            addNavCard("Applications", "Perfiles, servidores guardados y ajustes", "Apps");
            addNavCard("Info", "Versión, autor y enlaces", "Info");
            addNote("ASTRYX incluye un ClickGUI completo sobre Minecraft con pestañas HUD, Visual, Movement, Apps e Info. Los módulos que necesitan datos internos de Bedrock se muestran como próximos.");
        } else if (page.equals("Info")) {
            addHero("ASTRYX", "made Afterdarkz1");
            addRow("TikTok", "@afterdarkz11");
            addRow("Client version", "0.1.0 (prototype)");
            addRow("Minecraft", MinecraftBridge.isInstalled(this)
                ? "Instalado · " + MinecraftBridge.getVersionName(this)
                : "No detectado");
            addNote("ASTRYX puede mostrar su HUD visual encima del juego. No recopila datos internos de Minecraft ni modifica el proceso del juego.");
        } else if (page.equals("Minecraft")) {
            boolean installed = MinecraftBridge.isInstalled(this);
            addHero("Minecraft Bedrock", "Conexión inicial entre ASTRYX y el juego");
            addRow("Estado", installed ? "Minecraft está instalado" : "No se encontró Minecraft Bedrock");
            addRow("Versión", installed ? MinecraftBridge.getVersionName(this) : "No disponible");
            addRow("Permiso HUD", Settings.canDrawOverlays(this) ? "Concedido" : "Pendiente");

            addActionCard("ACTIVAR HUD SUPERPUESTO", "Mostrar ASTRYX encima del juego; puedes mover el botón flotante", this::requestHudOverlay);
            addActionCard("DETENER HUD SUPERPUESTO", "Quitar el ClickGUI y todos los widgets visuales", this::stopHudOverlay);

            addActionCard("ABRIR MINECRAFT", "Iniciar el juego desde ASTRYX", () -> {
                if (!MinecraftBridge.launch(this)) {
                    Toast.makeText(this, "No se pudo abrir Minecraft. Comprueba que esté instalado.", Toast.LENGTH_LONG).show();
                }
            });

            addActionCard("IMPORTAR RECURSO", "Abrir un archivo .mcpack, .mcaddon o .mcworld", () -> {
                if (!MinecraftBridge.isInstalled(this)) {
                    Toast.makeText(this, "Instala Minecraft Bedrock primero.", Toast.LENGTH_LONG).show();
                    return;
                }
                Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                picker.addCategory(Intent.CATEGORY_OPENABLE);
                picker.setType("*/*");
                picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivityForResult(picker, REQUEST_IMPORT_MINECRAFT_RESOURCE);
            });

            addNote("Selecciona un archivo de Minecraft. ASTRYX comprobará su extensión y lo enviará al juego. La importación final depende de que Minecraft acepte el archivo en tu versión de Android.");
        } else {
            String category = page.equals("Apps")
                ? "Applications"
                : page.equals("Movement")
                    ? "Movement & Controls"
                    : page;

            String heading = page.equals("Visual")
                ? "Visual"
                : page.equals("Movement")
                    ? "Movement & Controls"
                    : page.equals("Apps")
                        ? "Applications"
                        : "HUD";

            addHero(heading, "Módulos de " + heading);

            if (page.equals("Apps")) {
                addActionCard("EXPORTAR CONFIG", "Guardar los ajustes visuales de ASTRYX en un archivo JSON", this::exportConfigPicker);
                addActionCard("IMPORTAR CONFIG", "Restaurar los ajustes desde un archivo JSON", this::importConfigPicker);
            }

            if (page.equals("HUD")) {
                addHudOverlaySwitch("Session Timer", "Cronómetro de la sesión sobre Minecraft", "session_timer", false);
                addHudOverlaySwitch("Battery HUD", "Porcentaje de batería del teléfono", "battery_hud", false);
                addHudOverlaySwitch("Clock", "Hora local sobre Minecraft", "clock_hud", false);
                addHudOverlaySwitch("ASTRYX Tag", "Identificador visual del cliente", "astryx_tag", true);
                addActionCard("ACTIVAR HUD EN PANTALLA", "Mostrar el ClickGUI completo de ASTRYX encima de Minecraft", this::requestHudOverlay);
                addActionCard("DETENER HUD EN PANTALLA", "Desactivar el HUD superpuesto", this::stopHudOverlay);
                addNote("Al iniciar el HUD se abre el ClickGUI completo dentro del juego. Desde sus pestañas puedes cambiar widgets reales, apariencia y consultar los módulos que siguen pendientes de integración con Bedrock.");
            }

            int shown = 0;
            for (int i = 0; i < nativeModuleCount(); i++) {
                String moduleName = nativeModuleName(i);
                if ("Ping".equalsIgnoreCase(moduleName)) continue;
                if (category.equals(nativeModuleCategory(i))) {
                    addModuleRow(i);
                    shown++;
                }
            }

            if (shown == 0) {
                addNote("Todavía no hay módulos en esta sección.");
            }

            if (category.equals("Applications")) {
                addNote("Los perfiles y ajustes locales se administran desde ASTRYX. El acceso a cuentas o servidores de Minecraft no se realiza desde estos interruptores.");
            } else if (!page.equals("HUD")) {
                addNote("Estas opciones aún no están conectadas al motor de Minecraft. No se activan dentro del juego en esta versión.");
            } else {
                addNote("Los módulos de esta lista que aún no tienen acceso compatible a los datos del juego aparecen desactivados. El ClickGUI superpuesto tiene controles funcionales para temporizador, batería, reloj y etiqueta ASTRYX.");
            }
        }
    }

    private void animateVisibleRows() {
        if (scroll == null || content == null) return;

        int viewportTop = scroll.getScrollY();
        int viewportBottom = viewportTop + scroll.getHeight();

        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child.getTag() == ANIMATED_TAG) continue;

            if (child.getBottom() >= viewportTop && child.getTop() <= viewportBottom) {
                child.setTag(ANIMATED_TAG);
                child.setAlpha(0f);
                child.setTranslationY(dp(12));
                child.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(Math.min(35L * i, 140L))
                    .setDuration(250)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            }
        }
    }

    private void addHero(String title, String subtitle) {
        LinearLayout box = card();
        TextView h = label(title, 20, INK, true);
        TextView s = label(subtitle, 13, MUTED, false);
        s.setPadding(0, dp(5), 0, 0);
        box.addView(h);
        box.addView(s);
        content.addView(box, cardParams());
    }

    private void addNavCard(String title, String subtitle, String destination) {
        LinearLayout box = card();
        box.setOnClickListener(v -> showPage(destination));

        TextView h = label(title + "   ›", 16, INK, true);
        TextView s = label(subtitle, 12, MUTED, false);
        s.setPadding(0, dp(4), 0, 0);

        box.addView(h);
        box.addView(s);
        content.addView(box, cardParams());
    }

    private void addActionCard(String title, String subtitle, Runnable action) {
        LinearLayout box = card();
        box.setOnClickListener(v -> action.run());

        TextView h = label(title + "   ›", 15, INK, true);
        TextView s = label(subtitle, 12, MUTED, false);
        s.setPadding(0, dp(4), 0, 0);

        box.addView(h);
        box.addView(s);
        content.addView(box, cardParams());
    }

    private void exportConfigPicker() {
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.addCategory(Intent.CATEGORY_OPENABLE);
        save.setType("application/json");
        save.putExtra(Intent.EXTRA_TITLE, "ASTRYX-config.json");
        startActivityForResult(save, REQUEST_EXPORT_CONFIG);
    }

    private void importConfigPicker() {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        open.addCategory(Intent.CATEGORY_OPENABLE);
        open.setType("application/json");
        open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(open, REQUEST_IMPORT_CONFIG);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQUEST_EXPORT_CONFIG) {
            writeConfig(uri);
            return;
        }
        if (requestCode == REQUEST_IMPORT_CONFIG) {
            readConfig(uri);
            return;
        }
        if (requestCode != REQUEST_IMPORT_MINECRAFT_RESOURCE) return;

        if (!MinecraftBridge.isSupportedResource(this, uri)) {
            Toast.makeText(this, "Archivo no compatible. Selecciona .mcpack, .mcaddon o .mcworld.", Toast.LENGTH_LONG).show();
            return;
        }

        if (!MinecraftBridge.isInstalled(this)) {
            Toast.makeText(this, "Minecraft Bedrock no está instalado.", Toast.LENGTH_LONG).show();
            return;
        }

        if (MinecraftBridge.openResourceInMinecraft(this, uri)) {
            Toast.makeText(this, "Archivo enviado a Minecraft.", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "Android no encontró una forma de abrirlo con Minecraft. Intenta abrir el archivo desde Descargas y selecciona Minecraft.", Toast.LENGTH_LONG).show();
        }
    }

    private void writeConfig(Uri uri) {
        try {
            SharedPreferences hud = getSharedPreferences("astryx_hud", MODE_PRIVATE);
            JSONObject rootConfig = new JSONObject();
            rootConfig.put("format", "ASTRYX_CONFIG");
            rootConfig.put("version", 1);

            JSONObject hudConfig = new JSONObject();
            hudConfig.put("session_timer", hud.getBoolean("session_timer", false));
            hudConfig.put("battery_hud", hud.getBoolean("battery_hud", false));
            hudConfig.put("clock_hud", hud.getBoolean("clock_hud", false));
            hudConfig.put("astryx_tag", hud.getBoolean("astryx_tag", true));
            hudConfig.put("compact_layout", hud.getBoolean("compact_layout", true));
            hudConfig.put("panel_opacity", hud.getInt("panel_opacity", 94));
            rootConfig.put("hud", hudConfig);

            try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                if (output == null) throw new IllegalStateException("No se pudo abrir el archivo de destino.");
                output.write(rootConfig.toString(2).getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
            Toast.makeText(this, "Configuración exportada.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "No se pudo exportar la configuración: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void readConfig(Uri uri) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("No se pudo abrir el archivo.");
                byte[] chunk = new byte[4096];
                int count;
                int total = 0;
                while ((count = input.read(chunk)) != -1) {
                    total += count;
                    if (total > 1024 * 1024) throw new IllegalArgumentException("El archivo es demasiado grande.");
                    buffer.write(chunk, 0, count);
                }
            }

            JSONObject rootConfig = new JSONObject(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
            if (!"ASTRYX_CONFIG".equals(rootConfig.optString("format"))
                || rootConfig.optInt("version", -1) != 1) {
                throw new IllegalArgumentException("Este archivo no es una configuración compatible de ASTRYX.");
            }

            JSONObject hudConfig = rootConfig.optJSONObject("hud");
            if (hudConfig == null) throw new IllegalArgumentException("Falta la sección HUD.");

            SharedPreferences.Editor editor = getSharedPreferences("astryx_hud", MODE_PRIVATE).edit();
            editor.putBoolean("session_timer", hudConfig.optBoolean("session_timer", false));
            editor.putBoolean("battery_hud", hudConfig.optBoolean("battery_hud", false));
            editor.putBoolean("clock_hud", hudConfig.optBoolean("clock_hud", false));
            editor.putBoolean("astryx_tag", hudConfig.optBoolean("astryx_tag", true));
            editor.putBoolean("compact_layout", hudConfig.optBoolean("compact_layout", true));
            int opacity = hudConfig.optInt("panel_opacity", 94);
            editor.putInt("panel_opacity", Math.max(80, Math.min(99, opacity)));
            editor.apply();

            HudOverlayService.setSetting(this, "session_timer", hudConfig.optBoolean("session_timer", false));
            HudOverlayService.setSetting(this, "battery_hud", hudConfig.optBoolean("battery_hud", false));
            HudOverlayService.setSetting(this, "clock_hud", hudConfig.optBoolean("clock_hud", false));
            HudOverlayService.setSetting(this, "astryx_tag", hudConfig.optBoolean("astryx_tag", true));
            Toast.makeText(this, "Configuración importada.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "No se pudo importar la configuración: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void addHudOverlaySwitch(String title, String subtitle, String key, boolean defaultValue) {
        LinearLayout row = card();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(label(title, 15, INK, true));
        texts.addView(label(subtitle, 11, MUTED, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

        SharedPreferences hudPrefs = getSharedPreferences("astryx_hud", MODE_PRIVATE);
        Switch toggle = new Switch(this);
        toggle.setChecked(hudPrefs.getBoolean(key, defaultValue));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            HudOverlayService.setSetting(this, key, checked);
            if (checked && !Settings.canDrawOverlays(this)) {
                requestHudOverlay();
            }
        });
        row.addView(toggle);
        content.addView(row, cardParams());
    }

    private void addModuleRow(int index) {
        String name = nativeModuleName(index);

        LinearLayout row = card();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        texts.addView(label(name, 15, INK, true));
        texts.addView(label(moduleDescription(name), 11, MUTED, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

        Switch toggle = new Switch(this);
        boolean initial = prefs.getBoolean("module:" + name, nativeModuleEnabled(index));
        toggle.setChecked(initial);
        nativeSetModuleEnabled(name, initial);
        toggle.setEnabled(true);
        toggle.setAlpha(1f);
        toggle.setContentDescription("Guardar preferencia de " + name + ". La función dentro de Bedrock todavía requiere integración nativa.");

        toggle.setOnCheckedChangeListener((button, checked) -> {
            nativeSetModuleEnabled(name, checked);
            prefs.edit().putBoolean("module:" + name, checked).apply();
            Toast.makeText(
                this,
                name + (checked ? " guardado como activado" : " guardado como desactivado") + " · la función dentro de Bedrock aún no está integrada",
                Toast.LENGTH_SHORT
            ).show();
        });

        row.addView(toggle);
        content.addView(row, cardParams());
    }

    private String moduleDescription(String name) {
        switch (name) {
            case "FPS": return "Contador de cuadros por segundo";
            case "CPS": return "Contador de clics por segundo";
            case "Ping": return "Indicador de latencia";
            case "Armor HUD": return "Estado de la armadura equipada";
            case "Keystrokes": return "Visualización de teclas";
            case "Item Counter": return "Conteo de objetos";
            case "CPS Limiter": return "Preferencia de límite de clics";
            case "Tab List": return "Lista de jugadores";
            case "Zoom": return "Ajuste de acercamiento visual";
            case "View Model": return "Ajuste de vista de objetos";
            case "Fullbright": return "Preferencia de brillo";
            case "Motion Blur": return "Preferencia de desenfoque";
            case "Block Outline": return "Contorno visual de bloques";
            case "Low Health Warning": return "Aviso de salud baja";
            case "Freelook": return "Preferencia de cámara libre";
            case "Time Changer": return "Preferencia de hora visual";
            case "Third Person Nametag": return "Etiqueta en tercera persona";
            case "Glint Editor": return "Personalización del brillo";
            case "Auto Sprint": return "Preferencia de movimiento";
            case "Replay": return "Acceso a herramientas de repetición";
            case "Auto GG": return "Preferencia de mensaje de cortesía";
            case "Login": return "Acceso local a la sección de cuentas";
            case "Saved Servers": return "Lista local de servidores";
            case "Transparency": return "Transparencia de la interfaz";
            case "Profile Manager": return "Administración de perfiles locales";
            default: return "Preferencia de ASTRYX";
        }
    }

    private void addRow(String title, String value) {
        LinearLayout box = card();
        box.addView(label(title, 12, MUTED, false));

        TextView v = label(value, 15, INK, true);
        v.setPadding(0, dp(4), 0, 0);
        box.addView(v);
        content.addView(box, cardParams());
    }

    private void addNote(String value) {
        TextView note = label(value, 12, MUTED, false);
        note.setPadding(dp(6), dp(12), dp(6), dp(12));
        content.addView(note);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.setBackground(rounded(Color.WHITE, 18, Color.rgb(235, 237, 242)));
        return box;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(5));
        return lp;
    }
}
