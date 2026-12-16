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
import android.widget.Toast;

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

        TextView creator = label("Afterdarkz1 💧", 15, INK, true);
        creator.setGravity(Gravity.CENTER);
        creator.setPadding(0, dp(22), 0, dp(3));

        TextView credit = label("by Afterdarkz1  •  @afterdarkz11", 12, MUTED, false);
        credit.setGravity(Gravity.CENTER);

        TextView enter = label("ENTRAR A ASTRYX   ›", 14, Color.WHITE, true);
        enter.setGravity(Gravity.CENTER);
        enter.setPadding(dp(24), dp(14), dp(24), dp(14));
        enter.setBackground(rounded(GOLD, 16, Color.TRANSPARENT));
        LinearLayout.LayoutParams enterParams = new LinearLayout.LayoutParams(-1, -2);
        enterParams.setMargins(0, dp(26), 0, 0);

        panel.addView(emblem);
        panel.addView(title);
        panel.addView(subtitle);
        panel.addView(creator);
        panel.addView(credit);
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

        TextView credit = label("Afterdarkz1 💧   •   by Afterdarkz1", 12, MUTED, false);
        credit.setGravity(Gravity.CENTER);

        header.addView(logo);
        header.addView(credit);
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
            addHero("Panel principal", "Selecciona una sección para configurar ASTRYX.");
            addNavCard("HUD", "FPS, CPS, Ping, Armor HUD, Tab List y más", "HUD");
            addNavCard("Visual", "Preferencias de apariencia y vista", "Visual");
            addNavCard("Movement & Controls", "Controles y ajustes de movimiento", "Movement");
            addNavCard("Applications", "Perfiles, servidores guardados y ajustes", "Apps");
            addNavCard("Info", "Versión, autor y enlaces", "Info");
            addNote("Los interruptores guardan tus preferencias. Las funciones que necesitan datos del juego requieren una integración con Minecraft Bedrock.");
        } else if (page.equals("Info")) {
            addHero("ASTRYX", "Afterdarkz1 💧");
            addRow("Creator", "by Afterdarkz1");
            addRow("TikTok", "@afterdarkz11");
            addRow("Client version", "0.1.0 (prototype)");
            addRow("Minecraft", "Integración pendiente");
            addNote("La aplicación y sus ajustes locales funcionan. Los módulos que necesitan leer o modificar el estado de Minecraft todavía requieren un puente compatible con el juego.");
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

            int shown = 0;
            for (int i = 0; i < nativeModuleCount(); i++) {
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
            } else {
                addNote("Cada módulo muestra su propio nombre y descripción. El interruptor guarda el ajuste en ASTRYX; no activa por sí solo una función dentro de Minecraft.");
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

    private void addModuleRow(int index) {
        String name = nativeModuleName(index);

        LinearLayout row = card();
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

        toggle.setOnCheckedChangeListener((button, checked) -> {
            nativeSetModuleEnabled(name, checked);
            prefs.edit().putBoolean("module:" + name, checked).apply();
            Toast.makeText(
                this,
                name + (checked ? " activado" : " desactivado"),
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
