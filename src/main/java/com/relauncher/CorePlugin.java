package com.relauncher;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
import cpw.mods.fml.relauncher.IFMLLoadingPlugin.MCVersion;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

@MCVersion("1.7.10")
public class CorePlugin implements IFMLLoadingPlugin {

    private static File mcDir;

    @Override
    public String[] getASMTransformerClass() {
        return new String[0];
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        // Start parent monitor in the child process (relaunched instance)
        String parentPid = System.getProperty("desertLauncher.parentPid");
        if (parentPid != null && !parentPid.isEmpty()) {
            Relauncher.startParentMonitor(parentPid);
        }

        if (data.containsKey("mcLocation")) {
            mcDir = (File) data.get("mcLocation");
        }
        if (mcDir == null) {
            mcDir = new File(".");
        }

        RelauncherConfig config = new RelauncherConfig(mcDir);

        if (!config.isEnabled()) {
            System.out.println("[DesertLauncher] Disabled via config, skipping.");
            return;
        }

        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("[DesertLauncher] Headless environment, skipping GUI.");
            return;
        }

        if (Boolean.getBoolean("desertLauncher.relaunched")) {
            System.out.println("[DesertLauncher] Relaunched instance, skipping GUI.");
            return;
        }

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        // Load saved auth
        Map<String, String> saved = config.loadAuth();
        boolean hasSaved = saved.containsKey("username") && !saved.get("username").isEmpty();

        Map<String, String> authData = null;

        if (hasSaved) {
            // 3 buttons: Continue, New account, Cancel
            String choice = RelauncherGUI.showSavedDialog(saved.get("username"));
            if ("continue".equals(choice)) {
                authData = saved;
            } else if ("new".equals(choice)) {
                authData = tryBrowserAuth(config);
            } else {
                crash("User cancelled.");
            }
        } else {
            // 2 buttons: Login, Cancel
            boolean login = RelauncherGUI.showLoginDialog();
            if (login) {
                authData = tryBrowserAuth(config);
            } else {
                crash("User cancelled.");
            }
        }

        if (authData != null) {
            config.saveAuth(authData);
            updateBlackboardAuth(authData);
            System.out.println("[DesertLauncher] Relaunching with auth: " + authData);
            Relauncher.relaunch(authData.get("username"));
        }
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }

    private static void crash(String msg) {
        throw new RuntimeException("[DesertLauncher] " + msg);
    }

    private static Map<String, String> tryBrowserAuth(RelauncherConfig config) {
        final CountDownLatch dialogDone = new CountDownLatch(1);
        final boolean[] cancelled = {false};
        final JDialog[] dialogRef = new JDialog[1];

        AuthServer server;
        try {
            server = new AuthServer();
        } catch (Exception e) {
            System.out.println("[DesertLauncher] Could not start auth server: " + e);
            return null;
        }

        final AuthServer srv = server;

        SwingUtilities.invokeLater(() -> {
            JDialog dialog = new JDialog();
            dialogRef[0] = dialog;
            dialog.setTitle("Desert Launcher");
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dialog.setResizable(false);

            JPanel panel = new JPanel(new BorderLayout(10, 10));
            panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

            JLabel icon = new JLabel("Ожидание авторизации в браузере...", SwingConstants.CENTER);
            JLabel sub = new JLabel("Если ничего не произошло — закройте это окно.", SwingConstants.CENTER);
            sub.setFont(sub.getFont().deriveFont(Font.PLAIN, 11f));
            JButton cancelBtn = new JButton("Отмена");

            cancelBtn.addActionListener(e -> {
                cancelled[0] = true;
                srv.cancel();
                dialog.dispose();
                dialogDone.countDown();
            });

            panel.add(icon, BorderLayout.NORTH);
            panel.add(sub, BorderLayout.CENTER);
            panel.add(cancelBtn, BorderLayout.SOUTH);

            dialog.setContentPane(panel);
            dialog.pack();
            dialog.setLocationRelativeTo(null);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    cancelled[0] = true;
                    srv.cancel();
                    dialogDone.countDown();
                }
            });
            dialog.setVisible(true);
        });

        server.start();
        String returnUrl = "http://localhost:" + server.getPort() + "/callback";
        try {
            String authUrl = "https://app.desert-chat.ru/?action=mcauth&return=" + java.net.URLEncoder.encode(returnUrl, "UTF-8");
            AuthServer.openBrowser(authUrl);
        } catch (Exception e) {
            System.out.println("[DesertLauncher] Failed to build auth URL: " + e);
        }

        Map<String, String> result = server.waitForCallback(120, java.util.concurrent.TimeUnit.SECONDS);

        if (dialogRef[0] != null && dialogRef[0].isVisible()) {
            SwingUtilities.invokeLater(() -> dialogRef[0].dispose());
        }
        dialogDone.countDown();

        server.stop();

        if (result == null && cancelled[0]) {
            crash("User cancelled browser auth.");
        }
        if (result == null) {
            crash("Browser auth timed out.");
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getLaunchArgs() throws Exception {
        Class<?> launchClass = Class.forName("net.minecraft.launchwrapper.Launch");
        Field bbField = launchClass.getField("blackboard");
        Map<String, Object> bb = (Map<String, Object>) bbField.get(null);
        Object obj = bb.get("launchArgs");
        if (obj instanceof Map) {
            return (Map<String, Object>) obj;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void updateBlackboardAuth(Map<String, String> auth) {
        try {
            Map<String, Object> launchArgs = getLaunchArgs();
            if (launchArgs != null) {
                for (Map.Entry<String, String> e : auth.entrySet()) {
                    String key = "--" + e.getKey();
                    if (e.getValue() != null && !e.getValue().isEmpty()) {
                        launchArgs.put(key, e.getValue());
                    }
                }
                System.out.println("[DesertLauncher] Updated launchArgs in blackboard.");
            }
        } catch (Exception e) {
            System.err.println("[DesertLauncher] Failed to update blackboard auth: " + e);
        }
    }
}
