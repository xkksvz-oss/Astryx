package com.sirius.module;

import android.util.Log;

import com.sirius.event.EventBus;
import com.sirius.event.PacketEvent;
import com.sirius.event.Render2DEvent;
import com.sirius.event.Render3DEvent;
import com.sirius.event.SiriusEvent;
import com.sirius.event.UpdateEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ModuleManager implements EventBus.Listener {
    private static final String TAG = "SIRIUS.Modules";
    private final CopyOnWriteArrayList<Module> modules = new CopyOnWriteArrayList<>();

    public ModuleManager(EventBus eventBus) {
        if (eventBus == null) throw new IllegalArgumentException("eventBus cannot be null");
        eventBus.register(this);
    }

    public void register(Module module) {
        if (module == null) throw new IllegalArgumentException("module cannot be null");
        String expected = module.getName().toLowerCase(Locale.ROOT);
        for (Module existing : modules) {
            if (existing.getName().toLowerCase(Locale.ROOT).equals(expected)) {
                throw new IllegalArgumentException("Duplicate module: " + module.getName());
            }
        }
        modules.add(module);
    }

    public void registerAnnotated(Module module) {
        if (module == null || module.getClass().getAnnotation(RegisterModule.class) == null) {
            throw new IllegalArgumentException("Module must declare @RegisterModule");
        }
        RegisterModule metadata = module.getClass().getAnnotation(RegisterModule.class);
        if (!metadata.name().equals(module.getName())
                || metadata.category() != module.getCategory()) {
            throw new IllegalArgumentException("Module metadata does not match its annotation");
        }
        register(module);
    }

    public Module getByName(String name) {
        if (name == null) return null;
        for (Module module : modules) {
            if (module.getName().equalsIgnoreCase(name.trim())) return module;
        }
        return null;
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(new ArrayList<>(modules));
    }

    public List<Module> getByCategory(ModuleCategory category) {
        List<Module> result = new ArrayList<>();
        for (Module module : modules) {
            if (module.getCategory() == category) result.add(module);
        }
        return Collections.unmodifiableList(result);
    }

    @Override
    public void onEvent(SiriusEvent event) {
        for (Module module : modules) {
            if (!module.isEnabled()) continue;
            try {
                if (event instanceof UpdateEvent) {
                    module.onUpdate();
                } else if (event instanceof Render2DEvent) {
                    Render2DEvent render = (Render2DEvent) event;
                    module.onRender2D(render.getCanvas(),
                            render.getDeltaNanos() / 1_000_000_000.0f);
                } else if (event instanceof Render3DEvent) {
                    module.onRender3D((Render3DEvent) event);
                } else if (event instanceof PacketEvent) {
                    PacketEvent packet = (PacketEvent) event;
                    if (packet.getDirection() == PacketEvent.Direction.SEND) {
                        module.onPacketSend(packet);
                    } else {
                        module.onPacketReceive(packet);
                    }
                }
            } catch (RuntimeException exception) {
                Log.e(TAG, "Disabling module after callback failure: " + module.getName(), exception);
                try {
                    module.setEnabled(false);
                } catch (RuntimeException disableException) {
                    Log.e(TAG, "Module shutdown callback failed: " + module.getName(), disableException);
                }
            }
        }
    }

    public void disableAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                try {
                    module.setEnabled(false);
                } catch (RuntimeException exception) {
                    Log.e(TAG, "Failed to disable " + module.getName(), exception);
                }
            }
        }
    }

    public int size() { return modules.size(); }
}
