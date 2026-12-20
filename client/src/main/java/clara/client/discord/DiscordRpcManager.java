package clara.client.discord;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.RandomAccessFile;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Zero-dependency Windows Named Pipe Discord Rich Presence IPC client (\\.\pipe\discord-ipc-0..9).
 *
 * Threading & performance contract:
 * - Runs strictly on a low-priority daemon thread (Pluma-DiscordRPC) — never touches the render or tick thread.
 * - Never performs idle blocking reads; every readPacket() strictly pairs with a synchronous HANDSHAKE or SET_ACTIVITY.
 * - Auto-reconnects cleanly if Discord is opened after Minecraft, and clears activity immediately on disable/shutdown.
 */
public final class DiscordRpcManager {
    private static final int OP_HANDSHAKE = 0;
    private static final int OP_FRAME = 1;
    private static final int OP_CLOSE = 2;
    private static final int OP_PING = 3;
    private static final int OP_PONG = 4;

    private static final int MAX_PACKET_BYTES = 1024 * 1024;
    private static final long RECONNECT_BACKOFF_MS = 12_000L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final File configFile;
    private final int jvmPid;
    private final long sessionStartEpochSec;

    private volatile String clientId = "";
    private volatile String largeImageKey = "pluma_logo";
    private volatile boolean desiredEnabled = true;
    private volatile String desiredDetails = "No Menu Principal";
    private volatile String desiredState = "Pluma Client 1.8.9";
    private volatile boolean desiredShowTimestamp = true;
    private volatile boolean dirty = true;
    private volatile boolean shutdownRequested;
    private volatile boolean connected;
    private volatile String statusMessage = "Aguardando Discord";

    private Thread workerThread;
    private RandomAccessFile pipe;

    private String lastSentDetails;
    private String lastSentState;
    private boolean lastSentTimestamp;
    private long nextConnectAttemptMs;
    private boolean loggedMissingId;

    public DiscordRpcManager(File gameDir) {
        this.configFile = new File(new File(new File(gameDir, "config"), "clara"), "discord.json");
        this.jvmPid = resolveJvmPid();
        this.sessionStartEpochSec = System.currentTimeMillis() / 1000L;
        loadConfig();
    }

    private static int resolveJvmPid() {
        try {
            String runtime = ManagementFactory.getRuntimeMXBean().getName();
            int at = runtime.indexOf('@');
            if (at > 0) {
                return Integer.parseInt(runtime.substring(0, at));
            }
        } catch (Throwable ignored) {
        }
        return 1;
    }

    public synchronized void loadConfig() {
        String sysId = sanitizeClientId(System.getProperty("pluma.discord.clientId", ""));
        String fileId = "";
        String imgKey = "pluma_logo";
        if (configFile.isFile()) {
            try (InputStreamReader reader = new InputStreamReader(new FileInputStream(configFile), StandardCharsets.UTF_8)) {
                JsonElement el = new JsonParser().parse(reader);
                if (el != null && el.isJsonObject()) {
                    JsonObject obj = el.getAsJsonObject();
                    if (obj.has("clientId") && obj.get("clientId").isJsonPrimitive()) {
                        fileId = sanitizeClientId(obj.get("clientId").getAsString());
                    }
                    if (obj.has("largeImageKey") && obj.get("largeImageKey").isJsonPrimitive()) {
                        String rawKey = obj.get("largeImageKey").getAsString().trim();
                        if (!rawKey.isEmpty()) {
                            imgKey = rawKey;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        } else {
            writeDefaultConfig();
        }
        this.clientId = !sysId.isEmpty() ? sysId : fileId;
        this.largeImageKey = imgKey;
        this.dirty = true;
    }

    private void writeDefaultConfig() {
        try {
            File parent = configFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            JsonObject obj = new JsonObject();
            obj.addProperty("clientId", "");
            obj.addProperty("largeImageKey", "pluma_logo");
            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(configFile), StandardCharsets.UTF_8)) {
                GSON.toJson(obj, writer);
            }
        } catch (Throwable ignored) {
        }
    }

    public static String sanitizeClientId(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() < 16 || trimmed.length() > 22) {
            return "";
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') {
                return "";
            }
        }
        return trimmed;
    }

    public synchronized void start() {
        if (workerThread != null) {
            return;
        }
        shutdownRequested = false;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                runLoop();
            }
        }, "Pluma-DiscordRPC");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        workerThread = t;
        t.start();
    }

    public void updatePresence(boolean enabled, String details, String state, boolean showTimestamp) {
        String cleanDetails = details != null ? details : "";
        String cleanState = state != null ? state : "";
        boolean changed = (enabled != desiredEnabled)
                || (showTimestamp != desiredShowTimestamp)
                || !cleanDetails.equals(desiredDetails)
                || !cleanState.equals(desiredState);
        if (changed) {
            this.desiredEnabled = enabled;
            this.desiredDetails = cleanDetails;
            this.desiredState = cleanState;
            this.desiredShowTimestamp = showTimestamp;
            this.dirty = true;
        }
    }

    public boolean isConnected() {
        return connected;
    }

    public boolean hasClientId() {
        return clientId != null && !clientId.isEmpty();
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    public void shutdown() {
        shutdownRequested = true;
        desiredEnabled = false;
        dirty = true;
        Thread t = workerThread;
        if (t != null) {
            t.interrupt();
            try {
                t.join(350L);
            } catch (InterruptedException ignored) {
            }
        }
        closePipeQuietly(false);
    }

    private void runLoop() {
        while (!shutdownRequested) {
            try {
                if (!desiredEnabled) {
                    if (connected) {
                        clearActivityAndDisconnect();
                    }
                    statusMessage = "Desativado";
                    sleepQuiet(750L);
                    continue;
                }

                String id = clientId;
                if (id == null || id.isEmpty()) {
                    if (connected) {
                        clearActivityAndDisconnect();
                    }
                    statusMessage = "Application ID n\u00e3o configurado";
                    if (!loggedMissingId) {
                        loggedMissingId = true;
                        System.out.println("[DiscordRPC] Application ID nao configurado. Defina em Pluma.exe -> Configuracoes -> Discord ou em "
                                + configFile.getAbsolutePath());
                    }
                    sleepQuiet(4000L);
                    continue;
                }
                loggedMissingId = false;

                if (!connected) {
                    long now = System.currentTimeMillis();
                    if (now < nextConnectAttemptMs) {
                        sleepQuiet(500L);
                        continue;
                    }
                    if (!tryConnectAndHandshake(id)) {
                        nextConnectAttemptMs = System.currentTimeMillis() + RECONNECT_BACKOFF_MS;
                        sleepQuiet(500L);
                        continue;
                    }
                    dirty = true;
                }

                if (dirty) {
                    String det = desiredDetails;
                    String st = desiredState;
                    boolean showTs = desiredShowTimestamp;
                    dirty = false;
                    if (!det.equals(lastSentDetails) || !st.equals(lastSentState) || showTs != lastSentTimestamp) {
                        if (sendActivity(det, st, showTs)) {
                            lastSentDetails = det;
                            lastSentState = st;
                            lastSentTimestamp = showTs;
                        } else {
                            closePipeQuietly(false);
                            nextConnectAttemptMs = System.currentTimeMillis() + RECONNECT_BACKOFF_MS;
                        }
                    }
                }
                sleepQuiet(800L);
            } catch (Throwable t) {
                closePipeQuietly(false);
                nextConnectAttemptMs = System.currentTimeMillis() + RECONNECT_BACKOFF_MS;
                sleepQuiet(1500L);
            }
        }
        if (connected) {
            clearActivityAndDisconnect();
        }
    }

    private boolean tryConnectAndHandshake(String appId) {
        closePipeQuietly(false);
        for (int i = 0; i < 10; i++) {
            String path = "\\\\.\\pipe\\discord-ipc-" + i;
            RandomAccessFile candidate = null;
            try {
                candidate = new RandomAccessFile(path, "rw");
                this.pipe = candidate;

                JsonObject hs = new JsonObject();
                hs.addProperty("v", 1);
                hs.addProperty("client_id", appId);
                writePacket(OP_HANDSHAKE, hs.toString());

                Packet reply = readPacket();
                if (reply == null) {
                    closePipeQuietly(false);
                    continue;
                }
                if (reply.opcode == OP_CLOSE) {
                    statusMessage = "Discord recusou Application ID: " + extractError(reply.payload);
                    System.err.println("[DiscordRPC] Handshake rejected on " + path + ": " + reply.payload);
                    closePipeQuietly(false);
                    return false;
                }
                if (reply.opcode == OP_FRAME && reply.payload.contains("\"READY\"")) {
                    connected = true;
                    lastSentDetails = null;
                    lastSentState = null;
                    statusMessage = "Conectado ao Discord";
                    System.out.println("[DiscordRPC] Connected to Discord IPC (" + path + ")");
                    return true;
                }
                closePipeQuietly(false);
            } catch (IOException ignored) {
                if (candidate != null) {
                    try {
                        candidate.close();
                    } catch (IOException ignored2) {
                    }
                }
                this.pipe = null;
            }
        }
        statusMessage = "Discord n\u00e3o detectado";
        return false;
    }

    private boolean sendActivity(String details, String state, boolean showTimestamp) {
        if (pipe == null || !connected) {
            return false;
        }
        try {
            JsonObject root = new JsonObject();
            root.addProperty("cmd", "SET_ACTIVITY");
            JsonObject args = new JsonObject();
            args.addProperty("pid", jvmPid);

            JsonObject activity = new JsonObject();
            if (details != null && !details.isEmpty()) {
                activity.addProperty("details", details);
            }
            if (state != null && !state.isEmpty()) {
                activity.addProperty("state", state);
            }
            if (showTimestamp) {
                JsonObject timestamps = new JsonObject();
                timestamps.addProperty("start", sessionStartEpochSec);
                activity.add("timestamps", timestamps);
            }
            JsonObject assets = new JsonObject();
            if (largeImageKey != null && !largeImageKey.isEmpty()) {
                assets.addProperty("large_image", largeImageKey);
            }
            assets.addProperty("large_text", "Pluma Client 1.8.9");
            activity.add("assets", assets);

            args.add("activity", activity);
            root.add("args", args);
            root.addProperty("nonce", UUID.randomUUID().toString());

            writePacket(OP_FRAME, root.toString());
            Packet reply = readPacket();
            if (reply == null || reply.opcode == OP_CLOSE) {
                return false;
            }
            if (reply.opcode == OP_PING) {
                writePacket(OP_PONG, reply.payload);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void clearActivityAndDisconnect() {
        try {
            if (pipe != null && connected) {
                JsonObject root = new JsonObject();
                root.addProperty("cmd", "SET_ACTIVITY");
                JsonObject args = new JsonObject();
                args.addProperty("pid", jvmPid);
                args.add("activity", JsonNull.INSTANCE);
                root.add("args", args);
                root.addProperty("nonce", UUID.randomUUID().toString());
                writePacket(OP_FRAME, root.toString());
                writePacket(OP_CLOSE, "{}");
            }
        } catch (Throwable ignored) {
        } finally {
            closePipeQuietly(false);
            lastSentDetails = null;
            lastSentState = null;
        }
    }

    private void closePipeQuietly(boolean sendClose) {
        connected = false;
        RandomAccessFile p = this.pipe;
        this.pipe = null;
        if (p != null) {
            if (sendClose) {
                try {
                    byte[] empty = "{}".getBytes(StandardCharsets.UTF_8);
                    byte[] buf = new byte[8 + empty.length];
                    writeIntLE(buf, 0, OP_CLOSE);
                    writeIntLE(buf, 4, empty.length);
                    System.arraycopy(empty, 0, buf, 8, empty.length);
                    p.write(buf);
                } catch (Throwable ignored) {
                }
            }
            try {
                p.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private void writePacket(int opcode, String json) throws IOException {
        RandomAccessFile p = this.pipe;
        if (p == null) {
            throw new IOException("Pipe closed");
        }
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        byte[] frame = new byte[8 + payload.length];
        writeIntLE(frame, 0, opcode);
        writeIntLE(frame, 4, payload.length);
        System.arraycopy(payload, 0, frame, 8, payload.length);
        p.write(frame);
    }

    private Packet readPacket() throws IOException {
        RandomAccessFile p = this.pipe;
        if (p == null) {
            return null;
        }
        byte[] header = new byte[8];
        try {
            p.readFully(header);
        } catch (EOFException eof) {
            return null;
        }
        int op = readIntLE(header, 0);
        int len = readIntLE(header, 4);
        if (len < 0 || len > MAX_PACKET_BYTES) {
            throw new IOException("Invalid Discord IPC packet length: " + len);
        }
        byte[] body = new byte[len];
        if (len > 0) {
            p.readFully(body);
        }
        return new Packet(op, new String(body, StandardCharsets.UTF_8));
    }

    private static String extractError(String json) {
        try {
            JsonElement el = new JsonParser().parse(json);
            if (el != null && el.isJsonObject()) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("message")) {
                    return o.get("message").getAsString();
                }
            }
        } catch (Throwable ignored) {
        }
        return "erro desconhecido";
    }

    private static void writeIntLE(byte[] buf, int offset, int v) {
        buf[offset] = (byte) (v & 0xFF);
        buf[offset + 1] = (byte) ((v >>> 8) & 0xFF);
        buf[offset + 2] = (byte) ((v >>> 16) & 0xFF);
        buf[offset + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    private static int readIntLE(byte[] buf, int offset) {
        return (buf[offset] & 0xFF)
                | ((buf[offset + 1] & 0xFF) << 8)
                | ((buf[offset + 2] & 0xFF) << 16)
                | ((buf[offset + 3] & 0xFF) << 24);
    }

    private static void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static final class Packet {
        final int opcode;
        final String payload;

        Packet(int opcode, String payload) {
            this.opcode = opcode;
            this.payload = payload;
        }
    }
}
