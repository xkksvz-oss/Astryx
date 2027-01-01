package com.sirius.module;

import android.graphics.Canvas;

import com.sirius.event.PacketEvent;
import com.sirius.event.Render3DEvent;
import com.sirius.settings.Setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Module {
    private final String name;
    private final String description;
    private final ModuleCategory category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private volatile boolean enabled;
    private volatile int keybind;

    protected Module(String name, String description, ModuleCategory category) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Module name cannot be empty");
        }
        if (category == null) throw new IllegalArgumentException("Module category cannot be null");
        this.name = name.trim();
        this.description = description == null ? "" : description.trim();
        this.category = category;
    }

    public final synchronized void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        if (enabled) {
            this.enabled = true;
            try {
                onEnable();
            } catch (RuntimeException exception) {
                this.enabled = false;
                throw exception;
            }
        } else {
            this.enabled = false;
            onDisable();
        }
    }

    public final void toggle() { setEnabled(!enabled); }

    public final void setKeybind(int keybind) {
        if (keybind < 0) throw new IllegalArgumentException("keybind cannot be negative");
        this.keybind = keybind;
    }

    protected final <T extends Setting<?>> T addSetting(T setting) {
        if (setting == null) throw new IllegalArgumentException("setting cannot be null");
        for (Setting<?> existing : settings) {
            if (existing.getId().equals(setting.getId())) {
                throw new IllegalArgumentException("Duplicate setting id: " + setting.getId());
            }
        }
        settings.add(setting);
        return setting;
    }

    public final Setting<?> getSetting(String id) {
        for (Setting<?> setting : settings) {
            if (setting.getId().equals(id)) return setting;
        }
        return null;
    }

    public final List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public final String getName() { return name; }
    public final String getDescription() { return description; }
    public final ModuleCategory getCategory() { return category; }
    public final boolean isEnabled() { return enabled; }
    public final int getKeybind() { return keybind; }

    protected void onEnable() { }
    protected void onDisable() { }
    public void onUpdate() { }
    public void onRender2D(Canvas canvas, float deltaSeconds) { }
    public void onRender3D(Render3DEvent event) { }
    public void onPacketSend(PacketEvent event) { }
    public void onPacketReceive(PacketEvent event) { }
}
