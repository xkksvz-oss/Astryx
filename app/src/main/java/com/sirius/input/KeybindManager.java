package com.sirius.input;

import android.view.KeyEvent;

import com.sirius.module.Module;

import java.util.Collection;
import java.util.function.Supplier;

public final class KeybindManager {
    public interface ToggleListener {
        void onModuleToggled(Module module);
    }

    private final Supplier<Collection<Module>> modules;
    private volatile ToggleListener toggleListener;

    public KeybindManager(Supplier<Collection<Module>> modules) {
        if (modules == null) throw new IllegalArgumentException("Module supplier cannot be null");
        this.modules = modules;
    }

    public void setToggleListener(ToggleListener listener) {
        this.toggleListener = listener;
    }

    public boolean onKeyDown(int keyCode, boolean repeated) {
        if (repeated || keyCode == KeyEvent.KEYCODE_UNKNOWN) return false;
        Collection<Module> current = modules.get();
        if (current == null) return false;

        boolean handled = false;
        for (Module module : current) {
            if (module.getKeybind() == 0 || module.getKeybind() != keyCode) continue;
            try {
                module.toggle();
                handled = true;
                ToggleListener listener = toggleListener;
                if (listener != null) listener.onModuleToggled(module);
            } catch (RuntimeException ignored) {
                // Keep Android input handling alive if a module callback fails.
            }
        }
        return handled;
    }

    public static String describe(int keyCode) {
        return keyCode == 0 ? "NONE" : KeyEvent.keyCodeToString(keyCode).replace("KEYCODE_", "");
    }
}
