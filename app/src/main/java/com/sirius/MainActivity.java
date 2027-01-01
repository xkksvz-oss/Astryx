package com.sirius;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.sirius.module.Module;
import com.sirius.module.ModuleCategory;
import com.sirius.settings.BooleanSetting;
import com.sirius.settings.ColorSetting;
import com.sirius.settings.EnumSetting;
import com.sirius.settings.NumberSetting;
import com.sirius.settings.Setting;
import com.sirius.settings.StringSetting;
import com.sirius.ui.HudEditorView;
import com.sirius.ui.SiriusOverlayService;

import java.text.DecimalFormat;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(248, 248, 246);
    private static final int CARD = Color.WHITE;
    private static final int TEXT = Color.rgb(28, 29, 31);
    private static final int MUTED = Color.rgb(119, 120, 124);
    private static final int GOLD = Color.rgb(212, 175, 55);
    private static final int GOLD_LIGHT = Color.rgb(242, 208, 107);
    private static final int BORDER = Color.rgb(232, 225, 204);

    private LinearLayout page;
    private LinearLayout content;
    private ModuleCategory selectedCategory = ModuleCategory.RENDER;
    private boolean hudTab;
    private HudEditorView hudEditor;
    private TextView overlayToggle;
    private static final int REQUEST_OVERLAY_PERMISSION = 4107;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        page.setPadding(dp(18), dp(14), dp(18), dp(12));

        page.addView(buildHeader(), matchWrap());
        page.addView(space(14));
        page.addView(buildStatusCard(), matchWrap());
        page.addView(space(14));
        page.addView(buildTabs(), matchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(12), 0, dp(8));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(page);
        renderContent();
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        AstroideView mark = new AstroideView(this);
        header.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(11), 0, 0, 0);
        TextView name = text("SIRIUS", 22, TEXT, true);
        TextView subtitle = text("BEDROCK  /  ANDROID COMPANION", 9, MUTED, true);
        titles.addView(name);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView version = text("0.1.0", 10, GOLD, true);
        version.setPadding(dp(10), dp(7), dp(10), dp(7));
        version.setBackground(pill(BG, BORDER, 1));
        header.addView(version);
        return header;
    }

    private View buildStatusCard() {
        LinearLayout card = card();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setColor(Color.rgb(82, 157, 113));
        dotBg.setShape(GradientDrawable.OVAL);
        dot.setBackground(dotBg);
        row.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        TextView running = text("CORE READY", 11, TEXT, true);
        running.setPadding(dp(8), 0, 0, 0);
        row.addView(running);
        TextView nativeVersion = text(Sirius.nativeVersion(), 10, MUTED, false);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        right.gravity = Gravity.RIGHT;
        right.leftMargin = dp(8);
        row.addView(nativeVersion, right);
        card.addView(row);

        TextView note = text("Companion mode · Bedrock live data is not connected", 11, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        card.addView(note);

        overlayToggle = text("ENABLE FLOATING ORB", 10, TEXT, true);
        overlayToggle.setGravity(Gravity.CENTER);
        overlayToggle.setPadding(dp(12), dp(11), dp(12), dp(11));
        overlayToggle.setBackground(pill(Color.rgb(255, 252, 243), GOLD, 1));
        LinearLayout.LayoutParams overlayParams = matchWrap();
        overlayParams.topMargin = dp(12);
        card.addView(overlayToggle, overlayParams);
        overlayToggle.setOnClickListener(v -> toggleOverlay());
        updateOverlayButton();
        return card;
    }

    private View buildTabs() {
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(pill(Color.rgb(239, 238, 233), Color.TRANSPARENT, 0));
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabs.addView(tabButton("MODULES", false), new LinearLayout.LayoutParams(0, dp(40), 1f));
        tabs.addView(tabButton("HUD EDITOR", true), new LinearLayout.LayoutParams(0, dp(40), 1f));
        return tabs;
    }

    private View tabButton(String label, boolean isHud) {
        boolean selected = hudTab == isHud;
        TextView button = text(label, 11, selected ? TEXT : MUTED, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(pill(selected ? CARD : Color.TRANSPARENT,
                selected ? BORDER : Color.TRANSPARENT, selected ? 1 : 0));
        button.setOnClickListener(v -> {
            hudTab = isHud;
            // Rebuild the tab strip so the selected state remains visible.
            int tabIndex = 4;
            page.removeViewAt(tabIndex);
            page.addView(buildTabs(), tabIndex, matchWrap());
            renderContent();
        });
        return button;
    }

    private void renderContent() {
        content.removeAllViews();
        hudEditor = null;
        if (hudTab) {
            renderHudEditor();
        } else {
            renderModules();
        }
    }

    private void renderModules() {
        TextView heading = text("MODULE LIBRARY", 13, TEXT, true);
        content.addView(heading);
        TextView helper = text("Browse the modules registered by an installed SIRIUS adapter.", 11, MUTED, false);
        helper.setPadding(0, dp(4), 0, dp(12));
        content.addView(helper);

        ScrollView categoriesScroll = new ScrollView(this);
        categoriesScroll.setHorizontalScrollBarEnabled(false);
        categoriesScroll.setVerticalScrollBarEnabled(false);
        categoriesScroll.setFillViewport(false);
        LinearLayout categories = new LinearLayout(this);
        categories.setOrientation(LinearLayout.HORIZONTAL);
        for (ModuleCategory category : ModuleCategory.values()) {
            TextView chip = text(category.name().replace('_', ' '), 10,
                    category == selectedCategory ? TEXT : MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(13), dp(9), dp(13), dp(9));
            chip.setBackground(pill(category == selectedCategory ? GOLD_LIGHT : CARD,
                    category == selectedCategory ? GOLD : BORDER, 1));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            params.rightMargin = dp(7);
            categories.addView(chip, params);
            chip.setOnClickListener(v -> {
                selectedCategory = category;
                renderContent();
            });
        }
        categoriesScroll.addView(categories);
        content.addView(categoriesScroll, matchWrap());
        content.addView(space(12));

        List<Module> modules = ((Sirius) getApplication()).getCore()
                .getModuleManager().getByCategory(selectedCategory);
        if (modules.isEmpty()) {
            LinearLayout empty = card();
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(30), dp(20), dp(30));
            AstroideView icon = new AstroideView(this);
            empty.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView title = text("No modules registered yet", 15, TEXT, true);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, dp(12), 0, dp(6));
            empty.addView(title);
            TextView message = text(
                    "The core is ready. Modules will appear here when a supported Bedrock adapter registers them.",
                    11, MUTED, false);
            message.setGravity(Gravity.CENTER);
            empty.addView(message);
            content.addView(empty);
            return;
        }

        for (Module module : modules) {
            content.addView(buildModuleCard(module), matchWrap());
            content.addView(space(9));
        }
    }

    private View buildModuleCard(Module module) {
        LinearLayout outer = card();
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(module.getName(), 13, TEXT, true);
        TextView description = text(module.getDescription(), 10, MUTED, false);
        description.setPadding(0, dp(3), 0, 0);
        titles.addView(name);
        if (!module.getDescription().isEmpty()) titles.addView(description);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(this);
        tintSwitch(toggle);
        toggle.setChecked(module.isEnabled());
        toggle.setOnCheckedChangeListener((button, checked) -> {
            try {
                module.setEnabled(checked);
                Toast.makeText(this, module.getName() + (checked ? " enabled" : " disabled"),
                        Toast.LENGTH_SHORT).show();
            } catch (RuntimeException exception) {
                button.setChecked(!checked);
                Toast.makeText(this, "Could not change " + module.getName(),
                        Toast.LENGTH_SHORT).show();
            }
        });
        header.addView(toggle);
        outer.addView(header);

        if (!module.getSettings().isEmpty()) {
            View divider = new View(this);
            divider.setBackgroundColor(BORDER);
            LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            dividerParams.topMargin = dp(10);
            dividerParams.bottomMargin = dp(8);
            outer.addView(divider, dividerParams);
            for (Setting<?> setting : module.getSettings()) {
                outer.addView(buildSettingEditor(setting), matchWrap());
            }
        }
        return outer;
    }

    private View buildSettingEditor(Setting<?> setting) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(0, dp(5), 0, dp(7));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(setting.getDisplayName(), 11, TEXT, false);
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (setting instanceof BooleanSetting) {
            BooleanSetting bool = (BooleanSetting) setting;
            Switch control = new Switch(this);
            tintSwitch(control);
            control.setChecked(bool.getValue());
            control.setOnCheckedChangeListener((v, checked) -> bool.setValue(checked));
            row.addView(control);
        } else if (setting instanceof NumberSetting) {
            NumberSetting number = (NumberSetting) setting;
            TextView value = text(format(number.getValue()), 10, GOLD, true);
            row.addView(value);
            wrapper.addView(row);
            SeekBar bar = new SeekBar(this);
            bar.setProgressTintList(ColorStateList.valueOf(GOLD));
            bar.setThumbTintList(ColorStateList.valueOf(GOLD));
            double range = number.getMax() - number.getMin();
            int steps = (int) Math.max(1, Math.min(1000,
                    Math.ceil(range / number.getStep())));
            bar.setMax(steps);
            bar.setProgress((int) Math.round((number.getValue() - number.getMin())
                    / number.getStep()));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    number.setValue(Math.min(number.getMax(),
                            number.getMin() + progress * number.getStep()));
                    value.setText(format(number.getValue()));
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                @Override public void onStopTrackingTouch(SeekBar seekBar) { }
            });
            wrapper.addView(bar);
            return wrapper;
        } else if (setting instanceof EnumSetting<?>) {
            EnumSetting<?> enumeration = (EnumSetting<?>) setting;
            TextView value = text(enumeration.getValue().name(), 10, GOLD, true);
            value.setPadding(dp(9), dp(6), dp(9), dp(6));
            value.setBackground(pill(BG, BORDER, 1));
            value.setOnClickListener(v -> {
                enumeration.selectNext();
                value.setText(enumeration.getValue().name());
            });
            row.addView(value);
        } else if (setting instanceof ColorSetting) {
            ColorSetting color = (ColorSetting) setting;
            TextView value = text("  ", 10, TEXT, true);
            value.setBackground(pill(color.getValue(), BORDER, 1));
            value.setPadding(dp(13), dp(7), dp(13), dp(7));
            value.setOnClickListener(v -> {
                int[] palette = {GOLD, GOLD_LIGHT, Color.WHITE, Color.rgb(80, 91, 125)};
                int next = 0;
                for (int i = 0; i < palette.length; i++) {
                    if (palette[i] == color.getValue()) next = (i + 1) % palette.length;
                }
                color.setValue(palette[next]);
                value.setBackground(pill(color.getValue(), BORDER, 1));
            });
            row.addView(value);
        } else if (setting instanceof StringSetting) {
            StringSetting string = (StringSetting) setting;
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setTextSize(11);
            input.setTextColor(TEXT);
            input.setPadding(dp(8), dp(4), dp(8), dp(4));
            input.setBackground(pill(BG, BORDER, 1));
            input.setText(string.getValue());
            input.setFilters(new android.text.InputFilter[] {
                    new android.text.InputFilter.LengthFilter(string.getMaxLength())
            });
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    string.setValue(s.toString());
                }
                @Override public void afterTextChanged(Editable s) { }
            });
            row.addView(input, new LinearLayout.LayoutParams(dp(138), dp(40)));
        } else {
            row.addView(text("UNSUPPORTED", 9, MUTED, true));
        }
        wrapper.addView(row);
        return wrapper;
    }

    private void renderHudEditor() {
        content.addView(text("HUD EDITOR", 13, TEXT, true));
        TextView description = text(
                "Arrange the companion preview. FPS and CPS are placeholders until a Bedrock data bridge exists.",
                11, MUTED, false);
        description.setPadding(0, dp(4), 0, dp(12));
        content.addView(description);

        LinearLayout previewCard = card();
        LinearLayout previewHeader = new LinearLayout(this);
        previewHeader.setGravity(Gravity.CENTER_VERTICAL);
        previewHeader.addView(text("CANVAS PREVIEW", 10, TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        previewHeader.addView(text("DRAG TO MOVE", 9, GOLD, true));
        previewCard.addView(previewHeader);

        hudEditor = new HudEditorView(this, getSharedPreferences(
                HudEditorView.PREFERENCES, MODE_PRIVATE));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(pill(Color.rgb(249, 248, 244), BORDER, 1));
        frame.addView(hudEditor, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams frameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(280));
        frameParams.topMargin = dp(12);
        previewCard.addView(frame, frameParams);

        TextView disclaimer = text("PREVIEW ONLY  ·  NO LIVE BEDROCK DATA", 9, MUTED, true);
        disclaimer.setGravity(Gravity.CENTER);
        disclaimer.setPadding(0, dp(10), 0, 0);
        previewCard.addView(disclaimer);
        content.addView(previewCard);

        LinearLayout options = card();
        options.addView(text("VISIBLE ELEMENTS", 11, TEXT, true));
        options.addView(toggleRow("FPS counter preview", hudEditor.isFpsVisible(), true));
        options.addView(toggleRow("CPS counter preview", hudEditor.isCpsVisible(), false));
        content.addView(space(10));
        content.addView(options);
        content.addView(space(10));

        TextView reset = text("RESET HUD POSITION", 11, TEXT, true);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(dp(12), dp(13), dp(12), dp(13));
        reset.setBackground(pill(CARD, BORDER, 1));
        reset.setOnClickListener(v -> hudEditor.resetPosition());
        content.addView(reset);
    }

    private View toggleRow(String label, boolean checked, boolean fps) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        TextView name = text(label, 11, TEXT, false);
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch control = new Switch(this);
        tintSwitch(control);
        control.setChecked(checked);
        control.setOnCheckedChangeListener((button, value) -> {
            if (hudEditor != null) {
                if (fps) hudEditor.setFpsVisible(value);
                else hudEditor.setCpsVisible(value);
            }
        });
        row.addView(control);
        return row;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(pill(CARD, BORDER, 1));
        return card;
    }

    private TextView text(String value, float size, int color, boolean medium) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(
                medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private GradientDrawable pill(int fill, int stroke, int strokeWidth) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(12));
        if (strokeWidth > 0) drawable.setStroke(dp(strokeWidth), stroke);
        return drawable;
    }

    private void tintSwitch(Switch control) {
        int[][] states = new int[][] { new int[] { android.R.attr.state_checked }, new int[] {} };
        int[] thumb = new int[] { GOLD, Color.rgb(205, 206, 208) };
        int[] track = new int[] { Color.rgb(237, 219, 159), Color.rgb(225, 226, 228) };
        control.setThumbTintList(new ColorStateList(states, thumb));
        control.setTrackTintList(new ColorStateList(states, track));
    }

    private String format(double value) {
        return new DecimalFormat("0.##").format(value);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toggleOverlay() {
        if (SiriusOverlayService.isRunning()) {
            stopService(new Intent(this, SiriusOverlayService.class));
            updateOverlayButton();
            Toast.makeText(this, "SIRIUS overlay stopped", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this)) {
            Intent permission = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(permission, REQUEST_OVERLAY_PERMISSION);
            return;
        }
        startOverlayService();
    }

    private void startOverlayService() {
        try {
            Intent service = new Intent(this, SiriusOverlayService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(service);
            } else {
                startService(service);
            }
            if (overlayToggle != null) overlayToggle.setText("STOP FLOATING ORB");
            Toast.makeText(this, "SIRIUS floating orb enabled", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException exception) {
            Toast.makeText(this, "Could not start the overlay: " + exception.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void updateOverlayButton() {
        if (overlayToggle != null) {
            overlayToggle.setText(SiriusOverlayService.isRunning()
                    ? "STOP FLOATING ORB" : "ENABLE FLOATING ORB");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_OVERLAY_PERMISSION) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                    || Settings.canDrawOverlays(this)) {
                startOverlayService();
            } else {
                Toast.makeText(this, "Overlay permission was not granted",
                        Toast.LENGTH_SHORT).show();
            }
            updateOverlayButton();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateOverlayButton();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Sirius app = (Sirius) getApplication();
        if (app.getCore() != null
                && app.getCore().onKeyDown(keyCode, event.getRepeatCount() > 0)) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private final class AstroideView extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();

        AstroideView(Activity context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float side = Math.min(getWidth(), getHeight()) * 0.78f;
            float left = (getWidth() - side) / 2f;
            float top = (getHeight() - side) / 2f;
            canvas.save();
            canvas.translate(left, top);
            canvas.scale(side, side);
            path.reset();
            path.moveTo(0.5f, 0f);
            path.cubicTo(0.5f, 0.276f, 0.276f, 0.5f, 0f, 0.5f);
            path.cubicTo(0.276f, 0.5f, 0.5f, 0.724f, 0.5f, 1f);
            path.cubicTo(0.5f, 0.724f, 0.724f, 0.5f, 1f, 0.5f);
            path.cubicTo(0.724f, 0.5f, 0.5f, 0.276f, 0.5f, 0f);
            path.close();
            paint.setShader(new android.graphics.LinearGradient(0f, 0f, 1f, 1f,
                    GOLD_LIGHT, GOLD, android.graphics.Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            canvas.restore();
        }
    }
}
