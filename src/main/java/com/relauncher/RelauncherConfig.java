package com.relauncher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

public class RelauncherConfig {

    private static final String CONFIG_PATH = "config" + File.separator + "relauncher.cfg";
    private static final String AUTH_FILE = "auth.json";
    private static final String KEY_ENABLED = "enabled";

    private final Properties props;
    private final File configFile;
    private final File authFile;
    private final Gson gson;

    public RelauncherConfig(File mcDir) {
        this.configFile = new File(mcDir, CONFIG_PATH);
        this.authFile = new File(mcDir, AUTH_FILE);
        this.props = new Properties();
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        props.setProperty(KEY_ENABLED, "true");
        load();
    }

    private void load() {
        if (!configFile.exists()) {
            save();
            return;
        }
        try (FileInputStream in = new FileInputStream(configFile)) {
            props.load(in);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void save() {
        File parent = configFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileOutputStream out = new FileOutputStream(configFile)) {
            props.store(out, "Desert Launcher config");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public boolean isEnabled() {
        return Boolean.parseBoolean(props.getProperty(KEY_ENABLED, "true"));
    }

    public void setEnabled(boolean enabled) {
        props.setProperty(KEY_ENABLED, String.valueOf(enabled));
    }

    public Map<String, String> loadAuth() {
        if (!authFile.isFile()) return new LinkedHashMap<>();
        try (FileReader r = new FileReader(authFile)) {
            Map<String, String> m = gson.fromJson(r,
                    new TypeToken<LinkedHashMap<String, String>>(){}.getType());
            return m != null ? m : new LinkedHashMap<>();
        } catch (IOException e) {
            e.printStackTrace();
            return new LinkedHashMap<>();
        }
    }

    public void saveAuth(Map<String, String> auth) {
        File parent = authFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileWriter w = new FileWriter(authFile)) {
            gson.toJson(auth, w);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
