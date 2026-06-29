package com.relauncher;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;

public class Relauncher {

    @SuppressWarnings("unchecked")
    public static void relaunch(String newUsername) {
        try {
            String java = System.getProperty("java.home")
                    + File.separator + "bin" + File.separator + "java";

            List<String> cmd = new ArrayList<>();
            cmd.add(java);

            // Pass all current JVM args
            for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                // Keep everything except the agent that might reference our jar
                if (arg.contains("desertLauncher.relaunched")) continue;
                cmd.add(arg);
            }

            // Mark this as a relaunched instance
            cmd.add("-DdesertLauncher.relaunched=true");

            // Pass parent PID so child can kill itself if parent is killed
            cmd.add("-DdesertLauncher.parentPid=" + getMyPid());

            // Build classpath from ALL classloaders in the hierarchy
            cmd.add("-cp");
            cmd.add(buildFullClasspath());

            // Main class — same as original
            cmd.add("net.minecraft.launchwrapper.Launch");

            // Reconstruct Minecraft args from blackboard with new username
            Class<?> launchClass = Class.forName("net.minecraft.launchwrapper.Launch");
            Field bbField = launchClass.getField("blackboard");
            Map<String, Object> bb = (Map<String, Object>) bbField.get(null);

            // Debug: dump all blackboard keys
            System.out.println("[DesertLauncher] Blackboard contents:");
            for (Map.Entry<String, Object> e : bb.entrySet()) {
                String val = e.getValue() != null ? e.getValue().toString() : "null";
                if (val.length() > 200) val = val.substring(0, 200) + "...";
                System.out.println("  [" + e.getValue().getClass().getSimpleName() + "] " + e.getKey() + " = " + val);
            }

            // Extract original launch args from blackboard
            Object launchArgsObj = bb.get("launchArgs");
            Map<String, Object> launchArgs = null;
            if (launchArgsObj instanceof Map) {
                launchArgs = (Map<String, Object>) launchArgsObj;
                System.out.println("[DesertLauncher] launchArgs map has " + launchArgs.size() + " entries:");
                for (Map.Entry<String, Object> e : launchArgs.entrySet()) {
                    String key = e.getKey().startsWith("--") ? e.getKey().substring(2) : e.getKey();
                    String val = e.getValue() != null ? e.getValue().toString() : "";
                    if (key.equals("accessToken") || key.equals("token")) {
                        val = val.length() > 10 ? val.substring(0, 10) + "..." : val;
                    }
                    System.out.println("  --" + key + " = \"" + val + "\"");
                }
            }

            cmd.add("--username");
            cmd.add(newUsername);

            // Forward original launch args from blackboard (skip username, tweakClass)
            if (launchArgs != null) {
                Set<String> skip = new HashSet<>(Arrays.asList("username", "tweakClass"));
                for (Map.Entry<String, Object> e : launchArgs.entrySet()) {
                    String key = e.getKey().startsWith("--") ? e.getKey().substring(2) : e.getKey();
                    if (skip.contains(key)) continue;
                    if (e.getValue() != null && !e.getValue().toString().isEmpty()) {
                        cmd.add("--" + key);
                        cmd.add(e.getValue().toString());
                    }
                }
            } else {
                // Legacy fallback: try individual keys
                addIfPresent(cmd, "--uuid", getBb(bb, "uuid"));
                addIfPresent(cmd, "--accessToken", getBb(bb, "accessToken"));
                addIfPresent(cmd, "--version", getBb(bb, "version"));
                addIfPresent(cmd, "--gameDir", getBb(bb, "gameDir"));
                addIfPresent(cmd, "--assetsDir", getBb(bb, "assetsDir"));
                addIfPresent(cmd, "--assetIndex", getBb(bb, "assetIndex"));
                addIfPresent(cmd, "--userProperties", getBb(bb, "userProperties"));
                addIfPresent(cmd, "--userType", getBb(bb, "userType"));
            }

            // Also try the original Launch.args if it exists
            try {
                Field argsField = launchClass.getDeclaredField("args");
                argsField.setAccessible(true);
                String[] origArgs = (String[]) argsField.get(null);
                if (origArgs != null) {
                    System.out.println("[DesertLauncher] Found Launch.args with " + origArgs.length + " entries");
                    for (int i = 0; i < origArgs.length; i++) {
                        System.out.println("  origArg[" + i + "] = " + origArgs[i]);
                    }
                }
            } catch (Exception e) {
                System.out.println("[DesertLauncher] Launch.args field not accessible: " + e);
            }

            // Add original tweak classes
            String[] tweakClasses = getTweakClasses(launchClass);
            if (tweakClasses != null) {
                for (String tc : tweakClasses) {
                    if (tc != null && !tc.isEmpty()) {
                        cmd.add("--tweakClass");
                        cmd.add(tc);
                    }
                }
            }

            System.out.println("[DesertLauncher] Starting new process with username: " + newUsername);
            System.out.println("[DesertLauncher] Full command:");
            for (int i = 0; i < cmd.size(); i++) {
                String hidden = cmd.get(i);
                if (hidden.length() > 200 && i > 2) {
                    hidden = hidden.substring(0, 160) + "..." + hidden.substring(hidden.length() - 40);
                }
                System.out.println("  [" + i + "] " + hidden);
            }

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            long childPid = getPid(process);

            // Start an OS-native watcher: kills child if parent dies.
            // Runs as a separate process so it works even if the child JVM hangs.
            String parentPid = getMyPid();
            if (parentPid != null && childPid > 0) {
                startWatcher(parentPid, String.valueOf(childPid));
            }

            System.out.println("[DesertLauncher] New PID=" + childPid + ", forwarding logs to launcher.");

            // Forward child's stdout+stderr to our stdout (which feeds back to PrismLauncher)
            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    System.out.println(line);
                }
            }

            int exitCode = process.waitFor();
            System.out.println("[DesertLauncher] New process exited with code " + exitCode + ", halting.");

            haltJvm();

        } catch (Exception e) {
            throw new RuntimeException("Failed to relaunch Minecraft", e);
        }
    }

    private static String buildFullClasspath() {
        Set<String> paths = new LinkedHashSet<>();
        List<String> debug = new ArrayList<>();

        // 1. Only the original java.class.path (PrismLauncher's essential jars)
        //    Don't include mod jars — Forge discovers them from mods/ directory
        String sysCp = System.getProperty("java.class.path");
        debug.add("java.class.path=" + (sysCp != null ? sysCp.substring(0, Math.min(sysCp.length(), 200)) : "null"));
        if (sysCp != null) {
            for (String p : sysCp.split(File.pathSeparator)) {
                if (!p.isEmpty()) paths.add(p);
            }
        }

        // 2. Try sun.boot.class.path
        String bootCp = System.getProperty("sun.boot.class.path");
        if (bootCp != null) {
            for (String p : bootCp.split(File.pathSeparator)) {
                if (!p.isEmpty()) paths.add(p);
            }
        }

        // Print debug info
        System.out.println("[DesertLauncher] Classpath diagnosis:");
        for (String line : debug) {
            System.out.println("  " + line);
        }

        String result = String.join(File.pathSeparator, paths);
        System.out.println("[DesertLauncher] Final classpath: " + paths.size() + " entries");
        int idx = 0;
        for (String p : paths) {
            System.out.println("  cp[" + (idx++) + "] " + p);
        }
        return result;
    }

    private static void haltJvm() {
        try {
            Class<?> shutdownClass = Class.forName("java.lang.Shutdown");
            Method halt0 = shutdownClass.getDeclaredMethod("halt0", int.class);
            halt0.setAccessible(true);
            halt0.invoke(null, 0);
        } catch (Exception e) {
            // Last resort — crash the JVM
            throw new Error("DesertLauncher forced termination", e);
        }
    }

    private static long getPid(Process process) {
        try {
            Field f = process.getClass().getDeclaredField("pid");
            f.setAccessible(true);
            return f.getLong(process);
        } catch (Exception ignored) {
        }
        return -1;
    }

    private static void startWatcher(String parentPid, String childPid) {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);

        if (os.contains("win")) {
            // Windows: PowerShell watcher
            String psCmd = "while ((Get-Process -Id " + childPid + " -ErrorAction SilentlyContinue) -and "
                        + "(Get-Process -Id " + parentPid + " -ErrorAction SilentlyContinue)) "
                        + "{ Start-Sleep -Seconds 1 }; "
                        + "if (Get-Process -Id " + childPid + " -ErrorAction SilentlyContinue) "
                        + "{ Stop-Process -Id " + childPid + " -Force }";
            try {
                Runtime.getRuntime().exec(new String[]{
                    "powershell", "-NoProfile", "-NonInteractive", "-Command", psCmd
                });
                System.out.println("[DesertLauncher] Started PowerShell watcher for parent PID " + parentPid);
            } catch (Exception e) {
                System.out.println("[DesertLauncher] Failed to start watcher: " + e);
            }
        } else {
            // Unix/macOS: sh watcher
            String shCmd = "while kill -0 " + childPid + " 2>/dev/null && kill -0 " + parentPid + " 2>/dev/null; "
                         + "do sleep 1; done; "
                         + "kill -9 " + childPid + " 2>/dev/null";
            try {
                Runtime.getRuntime().exec(new String[]{"sh", "-c", shCmd});
                System.out.println("[DesertLauncher] Started shell watcher for parent PID " + parentPid);
            } catch (Exception e) {
                System.out.println("[DesertLauncher] Failed to start watcher: " + e);
            }
        }
    }

    private static String getBb(Map<String, Object> bb, String key) {
        // Try the exact key first
        Object val = bb.get(key);
        if (val != null && !val.toString().isEmpty()) return val.toString();
        // Try with leading dash
        val = bb.get("--" + key);
        if (val != null && !val.toString().isEmpty()) return val.toString();
        return null;
    }

    private static void addIfPresent(List<String> cmd, String key, String value) {
        if (value != null && !value.isEmpty()) {
            cmd.add(key);
            cmd.add(value);
        }
    }

    private static String[] getTweakClasses(Class<?> launchClass) throws Exception {
        try {
            Field f = launchClass.getDeclaredField("tweakClasses");
            f.setAccessible(true);
            Object val = f.get(null);
            if (val instanceof String[]) return (String[]) val;
            if (val instanceof List) {
                List<?> list = (List<?>) val;
                return list.toArray(new String[0]);
            }
        } catch (NoSuchFieldException ignored) {
        }
        // Only the primary FMLTweaker — Forge discovers additional tweakers
        // (like MixinTweaker) from mod jars in mods/ during injectIntoClassLoader.
        // Don't scan manifest tweakers — those jars aren't on -cp in the new process.
        return new String[]{"cpw.mods.fml.common.launcher.FMLTweaker"};
    }

    public static String getMyPid() {
        String name = ManagementFactory.getRuntimeMXBean().getName();
        int at = name.indexOf('@');
        if (at > 0) {
            return name.substring(0, at);
        }
        return null;
    }

    public static void startParentMonitor(String parentPid) {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"kill", "-0", parentPid});
                    if (p.waitFor() != 0) {
                        System.out.println("[DesertLauncher] Parent process " + parentPid + " is dead, shutting down.");
                        Runtime.getRuntime().halt(1);
                    }
                    Thread.sleep(2000);
                } catch (Exception e) {
                    // If kill command itself fails, assume parent is dead
                    System.out.println("[DesertLauncher] Parent monitor error: " + e + ", shutting down.");
                    Runtime.getRuntime().halt(1);
                }
            }
        }, "parent-monitor");
        t.setDaemon(true);
        t.start();
        System.out.println("[DesertLauncher] Started parent monitor for PID " + parentPid);
    }

}
