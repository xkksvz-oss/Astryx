package com.sirius.config;

import android.content.Context;

import com.sirius.module.Module;
import com.sirius.module.ModuleManager;
import com.sirius.settings.Setting;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ConfigManager {
    private static final int CONFIG_VERSION = 1;
    private final File configDirectory;
    private final ModuleManager moduleManager;

    public ConfigManager(Context context, ModuleManager moduleManager) {
        if (context == null || moduleManager == null) {
            throw new IllegalArgumentException("Context and ModuleManager are required");
        }
        this.moduleManager = moduleManager;
        this.configDirectory = new File(new File(context.getFilesDir(), "sirius"), "configs");
    }

    public synchronized File save(String configName) throws IOException {
        String safeName = validateName(configName);
        ensureDirectory();

        JSONObject root = new JSONObject();
        final String json;
        try {
            root.put("app", "SIRIUS");
            root.put("version", CONFIG_VERSION);
            root.put("savedAt", System.currentTimeMillis());

            JSONArray moduleArray = new JSONArray();
            for (Module module : moduleManager.getModules()) {
                JSONObject item = new JSONObject();
                item.put("name", module.getName());
                item.put("enabled", module.isEnabled());
                item.put("keybind", module.getKeybind());

                JSONObject settings = new JSONObject();
                for (Setting<?> setting : module.getSettings()) {
                    settings.put(setting.getId(), setting.toJsonValue());
                }
                item.put("settings", settings);
                moduleArray.put(item);
            }
            root.put("modules", moduleArray);
            json = root.toString(2);
        } catch (JSONException exception) {
            throw new IOException("Could not serialize configuration", exception);
        }

        File target = new File(configDirectory, safeName + ".json");
        File temporary = new File(configDirectory, safeName + ".json.tmp");
        File backup = new File(configDirectory, safeName + ".json.bak");
        writeSynced(temporary, json);

        if (backup.exists() && !backup.delete()) {
            throw new IOException("Could not remove stale backup");
        }
        boolean hadTarget = target.exists();
        if (hadTarget && !target.renameTo(backup)) {
            temporary.delete();
            throw new IOException("Could not stage previous configuration");
        }
        if (!temporary.renameTo(target)) {
            if (hadTarget) backup.renameTo(target);
            temporary.delete();
            throw new IOException("Could not commit configuration file");
        }
        if (backup.exists()) backup.delete();
        return target;
    }

    public synchronized boolean load(String configName) throws IOException {
        String safeName = validateName(configName);
        File file = new File(configDirectory, safeName + ".json");
        if (!file.isFile()) return false;

        final JSONObject root;
        try {
            root = new JSONObject(readFile(file));
        } catch (JSONException exception) {
            throw new IOException("Configuration JSON is invalid", exception);
        }

        if (!"SIRIUS".equals(root.optString("app"))
                || root.optInt("version", -1) != CONFIG_VERSION) {
            throw new IOException("Unsupported configuration format");
        }

        JSONArray moduleArray = root.optJSONArray("modules");
        if (moduleArray == null) throw new IOException("Configuration has no module list");

        for (int i = 0; i < moduleArray.length(); i++) {
            JSONObject item = moduleArray.optJSONObject(i);
            if (item == null) continue;
            Module module = moduleManager.getByName(item.optString("name"));
            if (module == null) continue;

            module.setKeybind(Math.max(0, item.optInt("keybind", module.getKeybind())));
            JSONObject settings = item.optJSONObject("settings");
            if (settings != null) {
                for (Setting<?> setting : module.getSettings()) {
                    if (!settings.has(setting.getId())) continue;
                    try {
                        setting.applyJsonValue(settings.get(setting.getId()));
                    } catch (JSONException | IllegalArgumentException exception) {
                        throw new IOException("Invalid setting " + setting.getId()
                                + " in module " + module.getName(), exception);
                    }
                }
            }
            try {
                module.setEnabled(item.optBoolean("enabled", module.isEnabled()));
            } catch (RuntimeException exception) {
                throw new IOException("Could not apply module state: " + module.getName(), exception);
            }
        }
        return true;
    }

    public synchronized List<String> listConfigs() throws IOException {
        ensureDirectory();
        File[] files = configDirectory.listFiles((directory, name) -> name.endsWith(".json"));
        List<String> names = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                String fileName = file.getName();
                names.add(fileName.substring(0, fileName.length() - 5));
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return Collections.unmodifiableList(names);
    }

    public File getConfigDirectory() { return configDirectory; }

    private void ensureDirectory() throws IOException {
        if (!configDirectory.isDirectory() && !configDirectory.mkdirs()
                && !configDirectory.isDirectory()) {
            throw new IOException("Cannot create SIRIUS config directory");
        }
    }

    private static String validateName(String name) throws IOException {
        if (name == null) throw new IOException("Configuration name is required");
        String value = name.trim();
        if (!value.matches("[A-Za-z0-9_-]{1,40}")) {
            throw new IOException("Use 1-40 letters, numbers, underscores or hyphens");
        }
        return value;
    }

    private static void writeSynced(File file, String data) throws IOException {
        try (FileOutputStream stream = new FileOutputStream(file);
             OutputStreamWriter writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
            writer.write(data);
            writer.flush();
            stream.getFD().sync();
        }
    }

    private static String readFile(File file) throws IOException {
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                result.append(buffer, 0, count);
                if (result.length() > 1_000_000) throw new IOException("Configuration file is too large");
            }
        }
        return result.toString();
    }
}
