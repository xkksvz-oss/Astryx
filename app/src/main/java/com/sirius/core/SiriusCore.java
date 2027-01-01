package com.sirius.core;

import android.content.Context;
import android.graphics.Canvas;

import com.sirius.config.ConfigManager;
import com.sirius.event.EventBus;
import com.sirius.event.PacketEvent;
import com.sirius.event.Render2DEvent;
import com.sirius.event.Render3DEvent;
import com.sirius.event.UpdateEvent;
import com.sirius.input.KeybindManager;
import com.sirius.module.ModuleManager;
import com.sirius.notification.NotificationManager;

public final class SiriusCore {
    private final EventBus eventBus;
    private final ModuleManager moduleManager;
    private final NotificationManager notificationManager;
    private final KeybindManager keybindManager;
    private final ConfigManager configManager;
    private long lastUpdateNanos;

    public SiriusCore(Context context) {
        if (context == null) throw new IllegalArgumentException("Context cannot be null");
        eventBus = new EventBus();
        notificationManager = new NotificationManager();
        moduleManager = new ModuleManager(eventBus);
        keybindManager = new KeybindManager(moduleManager::getModules);
        configManager = new ConfigManager(context.getApplicationContext(), moduleManager);

        keybindManager.setToggleListener(module ->
                notificationManager.show(
                        module.getName(),
                        module.isEnabled() ? "Enabled" : "Disabled",
                        module.isEnabled() ? NotificationManager.Level.SUCCESS
                                : NotificationManager.Level.INFO,
                        1800L
                ));
    }

    public void update() {
        long now = System.nanoTime();
        long delta = lastUpdateNanos == 0L ? 0L : Math.max(0L, now - lastUpdateNanos);
        lastUpdateNanos = now;
        eventBus.post(new UpdateEvent(delta));
    }

    public void render2D(Canvas canvas, int width, int height, long deltaNanos) {
        eventBus.post(new Render2DEvent(canvas, width, height, deltaNanos));
    }

    public void dispatchRender3D(Object adapterContext) {
        eventBus.post(new Render3DEvent(adapterContext));
    }

    public void dispatchPacket(PacketEvent.Direction direction, Object adapterPayload) {
        eventBus.post(new PacketEvent(direction, adapterPayload));
    }

    public boolean onKeyDown(int keyCode, boolean repeated) {
        return keybindManager.onKeyDown(keyCode, repeated);
    }

    public void shutdown() {
        moduleManager.disableAll();
        notificationManager.shutdown();
        eventBus.clear();
    }

    public EventBus getEventBus() { return eventBus; }
    public ModuleManager getModuleManager() { return moduleManager; }
    public NotificationManager getNotificationManager() { return notificationManager; }
    public KeybindManager getKeybindManager() { return keybindManager; }
    public ConfigManager getConfigManager() { return configManager; }
}
