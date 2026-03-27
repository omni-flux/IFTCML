package dev.lapkey;

import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class LapkeyServer {

    // ── Config ────────────────────────────────────────────────────────────────
    private static final int    PORT        = 7474;
    private static final String CONFIG_FILE = "lapkey.properties";

    // Loaded at startup from lapkey.properties (or env var LAPKEY_TOKEN)
    private static String SECRET_TOKEN;

    // Simple per-IP rate limiting: max 10 requests per 60s
    private static final int RATE_LIMIT_MAX    = 10;
    private static final int RATE_LIMIT_WINDOW = 60_000; // ms
    private static final ConcurrentHashMap<String, long[]> rateLimitMap = new ConcurrentHashMap<>();

    // ── Supported commands ────────────────────────────────────────────────────
    /**
     * Each command maps to a Runnable that fires the correct key sequence.
     * Add new commands here — they automatically appear in /api/commands.
     */
    private static final Map<String, Runnable> COMMANDS = Map.of(
        "lock",        LapkeyServer::doLockScreen,
        "sleep",       LapkeyServer::doSleep,
        "mute",        LapkeyServer::doMute,
        "volumeup",    LapkeyServer::doVolumeUp,
        "volumedown",  LapkeyServer::doVolumeDown,
        "playpause",   LapkeyServer::doPlayPause,
        "taskmanager", LapkeyServer::doTaskManager,
        "screenshot",  LapkeyServer::doScreenshot
    );

    // ── Entry point ───────────────────────────────────────────────────────────
    public static void main(String[] args) throws Exception {
        loadConfig();

        var app = Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.bundledPlugins.enableCors(cors -> cors.addRule(it -> {
                it.anyHost(); // Android app can call from any origin
            }));
        });

        // ── Routes ────────────────────────────────────────────────────────────
        app.get("/api/ping",     ctx -> ctx.json(Map.of("status", "ok", "time", Instant.now().toString())));
        app.get("/api/commands", ctx -> ctx.json(Map.of("commands", COMMANDS.keySet())));
        app.post("/api/cmd/{command}", LapkeyServer::handleCommand);

        // 404 fallback
        app.error(404, ctx -> ctx.json(Map.of("error", "unknown endpoint")));

        app.start(PORT);
        System.out.printf("[lapkey] Server running on http://localhost:%d%n", PORT);
        System.out.println("[lapkey] Press Ctrl+C to stop.");
    }

    // ── Request handler ───────────────────────────────────────────────────────
    private static void handleCommand(Context ctx) {
        // 1. Auth check
        String token = ctx.header("X-Lapkey-Token");
        if (token == null || !token.equals(SECRET_TOKEN)) {
            ctx.status(HttpStatus.UNAUTHORIZED).json(Map.of("error", "invalid token"));
            return;
        }

        // 2. Rate limit
        if (!allowRequest(ctx.ip())) {
            ctx.status(HttpStatus.TOO_MANY_REQUESTS).json(Map.of("error", "rate limit exceeded"));
            return;
        }

        // 3. Execute
        String command = ctx.pathParam("command").toLowerCase();
        Runnable action = COMMANDS.get(command);
        if (action == null) {
            ctx.status(HttpStatus.BAD_REQUEST).json(
                Map.of("error", "unknown command", "available", COMMANDS.keySet())
            );
            return;
        }

        try {
            action.run();
            ctx.json(Map.of("status", "executed", "command", command));
            System.out.printf("[lapkey] ✓ executed: %s (from %s)%n", command, ctx.ip());
        } catch (Exception e) {
            ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).json(Map.of("error", e.getMessage()));
            System.err.printf("[lapkey] ✗ failed: %s → %s%n", command, e.getMessage());
        }
    }

    // ── Command implementations ───────────────────────────────────────────────
    private static void doLockScreen() {
        // rundll32 lock — most reliable way from a background process
        try {
            Runtime.getRuntime().exec(new String[]{
                "rundll32.exe", "user32.dll,LockWorkStation"
            }).waitFor();
        } catch (Exception e) {
            throw new RuntimeException("Lock failed: " + e.getMessage(), e);
        }
    }

    private static void doSleep() {
        // rundll32 triggers sleep without needing admin — fire and forget
        try {
            Runtime.getRuntime().exec(new String[]{
                "rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"
            });
        } catch (Exception e) {
            throw new RuntimeException("Sleep failed: " + e.getMessage(), e);
        }
    }

    private static void doMute() {
        // VK_VOLUME_MUTE removed from KeyEvent in JDK 25 — use Windows vkey hex directly
        pressWinKey(0xAD);
    }

    private static void doVolumeUp() {
        pressWinKey(0xAF); // VK_VOLUME_UP
    }

    private static void doVolumeDown() {
        pressWinKey(0xAE); // VK_VOLUME_DOWN
    }

    private static void doPlayPause() {
        pressWinKey(0xB3); // VK_MEDIA_PLAY_PAUSE
    }

    private static void doTaskManager() {
        try {
            Runtime.getRuntime().exec(new String[]{"taskmgr.exe"});
        } catch (Exception e) {
            throw new RuntimeException("TaskManager failed: " + e.getMessage(), e);
        }
    }

    private static void doScreenshot() {
        // Launch Snipping Tool directly
        try {
            Runtime.getRuntime().exec(new String[]{
                "powershell", "-NoProfile", "-NonInteractive", "-Command",
                "Start-Process snippingtool"
            });
        } catch (Exception e) {
            throw new RuntimeException("Screenshot failed: " + e.getMessage(), e);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────
    private static void pressWinKey(int vkCode) {
        try {
            String ps = String.format(
                "(New-Object -ComObject WScript.Shell).SendKeys([char]%d)", vkCode
            );
            Runtime.getRuntime().exec(new String[]{
                "powershell", "-NoProfile", "-NonInteractive", "-Command", ps
            }).waitFor();
        } catch (Exception e) {
            throw new RuntimeException("WinKey failed for vkCode 0x" + Integer.toHexString(vkCode) + ": " + e.getMessage(), e);
        }
    }

    private static boolean allowRequest(String ip) {
        long now = System.currentTimeMillis();
        rateLimitMap.compute(ip, (k, v) -> {
            if (v == null) return new long[]{now, 1};
            if (now - v[0] > RATE_LIMIT_WINDOW) { v[0] = now; v[1] = 1; }
            else v[1]++;
            return v;
        });
        long[] entry = rateLimitMap.get(ip);
        return entry[1] <= RATE_LIMIT_MAX;
    }

    private static void loadConfig() throws Exception {
        // Priority: env var > lapkey.properties > auto-generate
        String envToken = System.getenv("LAPKEY_TOKEN");
        if (envToken != null && !envToken.isBlank()) {
            SECRET_TOKEN = envToken.trim();
            System.out.println("[lapkey] Token loaded from environment variable.");
            return;
        }

        Path configPath = Paths.get(CONFIG_FILE);
        if (Files.exists(configPath)) {
            var props = new java.util.Properties();
            try (var reader = Files.newBufferedReader(configPath)) {
                props.load(reader);
            }
            SECRET_TOKEN = props.getProperty("token", "").trim();
            if (!SECRET_TOKEN.isBlank()) {
                System.out.println("[lapkey] Token loaded from lapkey.properties.");
                return;
            }
        }

        // Auto-generate a token and save it
        SECRET_TOKEN = java.util.UUID.randomUUID().toString().replace("-", "");
        try (var writer = Files.newBufferedWriter(configPath)) {
            writer.write("# LapKey secret token - paste this into your Android app\n");
            writer.write("token=" + SECRET_TOKEN + "\n");
        }
        System.out.println("[lapkey] ★ Generated new token → lapkey.properties");
        System.out.println("[lapkey] ★ TOKEN: " + SECRET_TOKEN);
        System.out.println("[lapkey] ★ Copy this into your Android app.");
    }
}
