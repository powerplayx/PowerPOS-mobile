package com.powerpos.mobile;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Minimal PostgreSQL v3 client using simple queries. Like MySqlWire it keeps
 * the desktop app's sync method (direct database connection, pp_* tables)
 * without a JDBC driver that would not run on Android 6.0.
 */
final class PostgresWire implements SyncConnection {
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final String user;
    private final String password;
    private final String database;
    private String serverVersion = "";
    private String scramClientFirstBare = "";
    private String scramNonce = "";
    private String scramExpectedSignature = "";

    private PostgresWire(SyncSettings settings) throws IOException {
        this.user = settings.user == null ? "" : settings.user;
        this.password = settings.password == null ? "" : settings.password;
        this.database = settings.database == null ? "" : settings.database;
        this.socket = new Socket();
        this.socket.connect(new InetSocketAddress(settings.host, settings.effectivePort()), 10000);
        this.socket.setSoTimeout(60000);
        this.socket.setTcpNoDelay(true);
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
    }

    static PostgresWire connect(SyncSettings settings) throws Exception {
        PostgresWire client = new PostgresWire(settings);
        try {
            client.startup();
            return client;
        } catch (Exception ex) {
            client.close();
            throw ex;
        }
    }

    @Override public String serverVersion() { return serverVersion; }

    // ----------------------------------------------------------- startup ----

    private void startup() throws Exception {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        writeInt32(payload, 196608);
        writeCString(payload, "user");
        writeCString(payload, user);
        writeCString(payload, "database");
        writeCString(payload, database);
        writeCString(payload, "client_encoding");
        writeCString(payload, "UTF8");
        writeCString(payload, "application_name");
        writeCString(payload, "PowerPOS-mobile");
        payload.write(0);
        out.writeInt(payload.size() + 4);
        out.write(payload.toByteArray());
        out.flush();

        while (true) {
            PgMessage message = readMessage();
            if (message.type == 'R') {
                handleAuth(message.payload);
            } else if (message.type == 'S') {
                parseParameter(message.payload);
            } else if (message.type == 'Z') {
                return;
            } else if (message.type == 'E') {
                throw pgError(message.payload);
            } else if (message.type == 'N' || message.type == 'K' || message.type == 'A') {
                // Notice, backend key data, notification.
            }
        }
    }

    private void handleAuth(byte[] payload) throws Exception {
        int authType = readInt32(payload, 0);
        if (authType == 0) return;
        if (authType == 3) {
            sendPassword(password);
            return;
        }
        if (authType == 5) {
            if (payload.length < 8) throw new Exception("Malformed PostgreSQL MD5 authentication request.");
            byte[] salt = new byte[4];
            System.arraycopy(payload, 4, salt, 0, 4);
            sendPassword(md5Password(user, password, salt));
            return;
        }
        if (authType == 10) {
            boolean supported = false;
            int pos = 4;
            while (pos < payload.length) {
                int end = indexOf(payload, (byte) 0, pos);
                if (end < 0) break;
                String mechanism = new String(payload, pos, end - pos, StandardCharsets.UTF_8);
                if ("SCRAM-SHA-256".equals(mechanism)) supported = true;
                pos = end + 1;
                if (pos >= payload.length || payload[pos] == 0) break;
            }
            if (!supported) throw new Exception("The PostgreSQL server only offers SASL mechanisms that are not supported.");
            byte[] random = new byte[18];
            new SecureRandom().nextBytes(random);
            scramNonce = Base64Codec.encode(random);
            scramClientFirstBare = "n=,r=" + scramNonce;
            String clientFirst = "n,," + scramClientFirstBare;
            byte[] mechanism = "SCRAM-SHA-256".getBytes(StandardCharsets.UTF_8);
            byte[] first = clientFirst.getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream response = new ByteArrayOutputStream();
            response.write(mechanism, 0, mechanism.length);
            response.write(0);
            writeInt32(response, first.length);
            response.write(first, 0, first.length);
            send('p', response.toByteArray());
            return;
        }
        if (authType == 11) {
            String serverFirst = new String(payload, 4, payload.length - 4, StandardCharsets.UTF_8);
            handleSaslContinue(serverFirst);
            return;
        }
        if (authType == 12) {
            String serverFinal = new String(payload, 4, payload.length - 4, StandardCharsets.UTF_8);
            for (String part : serverFinal.split(",")) {
                if (part.startsWith("v=")) {
                    String value = part.substring(2);
                    if (scramExpectedSignature.length() > 0 && !scramExpectedSignature.equals(value)) {
                        throw new Exception("The PostgreSQL server signature could not be verified.");
                    }
                }
            }
            return;
        }
        throw new Exception("Unsupported PostgreSQL authentication method " + authType + ".");
    }

    private void handleSaslContinue(String serverFirst) throws Exception {
        String combinedNonce = "";
        String saltText = "";
        int iterations = 0;
        for (String part : serverFirst.split(",")) {
            if (part.startsWith("r=")) combinedNonce = part.substring(2);
            else if (part.startsWith("s=")) saltText = part.substring(2);
            else if (part.startsWith("i=")) iterations = Integer.parseInt(part.substring(2));
        }
        if (combinedNonce.length() == 0 || saltText.length() == 0 || iterations <= 0) {
            throw new Exception("Malformed SCRAM challenge from the PostgreSQL server.");
        }
        if (!combinedNonce.startsWith(scramNonce)) {
            throw new Exception("The PostgreSQL server returned an unexpected SCRAM nonce.");
        }
        byte[] salt = Base64Codec.decode(saltText);
        byte[] salted = pbkdf2HmacSha256(password.getBytes(StandardCharsets.UTF_8), salt, iterations, 32);
        byte[] clientKey = hmacSha256(salted, "Client Key".getBytes(StandardCharsets.UTF_8));
        byte[] storedKey = sha256(clientKey);
        String withoutProof = "c=biws,r=" + combinedNonce;
        String authMessage = scramClientFirstBare + "," + serverFirst + "," + withoutProof;
        byte[] clientSignature = hmacSha256(storedKey, authMessage.getBytes(StandardCharsets.UTF_8));
        byte[] clientProof = xor(clientKey, clientSignature);
        String finalMessage = withoutProof + ",p=" + Base64Codec.encode(clientProof);
        send('p', finalMessage.getBytes(StandardCharsets.UTF_8));
        byte[] serverKey = hmacSha256(salted, "Server Key".getBytes(StandardCharsets.UTF_8));
        scramExpectedSignature = Base64Codec.encode(hmacSha256(serverKey, authMessage.getBytes(StandardCharsets.UTF_8)));
    }

    private void parseParameter(byte[] payload) {
        int end = indexOf(payload, (byte) 0, 0);
        if (end < 0) return;
        String key = new String(payload, 0, end, StandardCharsets.UTF_8);
        int valueStart = end + 1;
        int valueEnd = indexOf(payload, (byte) 0, valueStart);
        if (valueEnd < 0) valueEnd = payload.length;
        if ("server_version".equals(key)) {
            serverVersion = new String(payload, valueStart, valueEnd - valueStart, StandardCharsets.UTF_8);
        }
    }

    private void sendPassword(String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        byte[] payload = new byte[bytes.length + 1];
        System.arraycopy(bytes, 0, payload, 0, bytes.length);
        send('p', payload);
    }

    private static String md5Password(String user, String password, byte[] salt) throws Exception {
        byte[] inner = md5((password + user).getBytes(StandardCharsets.UTF_8));
        String innerHex = hex(inner);
        ByteArrayOutputStream combined = new ByteArrayOutputStream();
        byte[] hexBytes = innerHex.getBytes(StandardCharsets.US_ASCII);
        combined.write(hexBytes, 0, hexBytes.length);
        combined.write(salt, 0, salt.length);
        return "md5" + hex(md5(combined.toByteArray()));
    }

    // ----------------------------------------------------------- queries ----

    @Override public void execute(String sql) throws Exception {
        byte[] query = sql.getBytes(StandardCharsets.UTF_8);
        byte[] payload = new byte[query.length + 1];
        System.arraycopy(query, 0, payload, 0, query.length);
        send('Q', payload);
        while (true) {
            PgMessage message = readMessage();
            if (message.type == 'E') {
                Exception error = pgError(message.payload);
                drainUntilReady();
                throw error;
            }
            if (message.type == 'Z') return;
        }
    }

    @Override public long queryLong(String sql) throws Exception {
        byte[] query = sql.getBytes(StandardCharsets.UTF_8);
        byte[] payload = new byte[query.length + 1];
        System.arraycopy(query, 0, payload, 0, query.length);
        send('Q', payload);
        long result = 0;
        while (true) {
            PgMessage message = readMessage();
            if (message.type == 'E') {
                Exception error = pgError(message.payload);
                drainUntilReady();
                throw error;
            }
            if (message.type == 'D' && message.payload.length >= 2) {
                int columns = ((message.payload[0] & 0xFF) << 8) | (message.payload[1] & 0xFF);
                if (columns > 0) {
                    int length = readInt32(message.payload, 2);
                    if (length >= 0) {
                        int end = Math.min(message.payload.length, 6 + length);
                        String text = new String(message.payload, 6, Math.max(0, end - 6), StandardCharsets.UTF_8).trim();
                        try { result = Long.parseLong(text); } catch (NumberFormatException ignored) { result = 0; }
                    }
                }
            }
            if (message.type == 'Z') return result;
        }
    }

    private void drainUntilReady() throws IOException {
        while (true) {
            PgMessage message = readMessage();
            if (message.type == 'Z') return;
        }
    }

    @Override public void begin() throws Exception { execute("BEGIN"); }
    @Override public void commit() throws Exception { execute("COMMIT"); }
    @Override public void rollback() throws Exception { execute("ROLLBACK"); }

    @Override public void close() {
        try { send('X', new byte[0]); } catch (Exception ignored) { }
        try { socket.close(); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------- messages ----

    private static final class PgMessage {
        char type;
        byte[] payload;
    }

    private PgMessage readMessage() throws IOException {
        int type = in.read();
        if (type < 0) throw new EOFException("The PostgreSQL server closed the connection.");
        int length = in.readInt();
        if (length < 4) throw new IOException("Invalid PostgreSQL message length.");
        byte[] payload = new byte[length - 4];
        in.readFully(payload);
        PgMessage message = new PgMessage();
        message.type = (char) type;
        message.payload = payload;
        return message;
    }

    private void send(char type, byte[] payload) throws IOException {
        out.write(type);
        out.writeInt(payload.length + 4);
        out.write(payload);
        out.flush();
    }

    private Exception pgError(byte[] payload) {
        String message = "";
        String code = "";
        int pos = 0;
        while (pos < payload.length) {
            int field = payload[pos] & 0xFF;
            pos++;
            if (field == 0) break;
            int end = indexOf(payload, (byte) 0, pos);
            if (end < 0) end = payload.length;
            String text = new String(payload, pos, end - pos, StandardCharsets.UTF_8);
            if (field == 'M') message = text;
            else if (field == 'C') code = text;
            pos = end + 1;
        }
        return new Exception("PostgreSQL error" + (code.length() > 0 ? " " + code : "") +
                (message.length() > 0 ? ": " + message : ""));
    }

    private static int indexOf(byte[] data, byte value, int from) {
        for (int i = from; i < data.length; i++) if (data[i] == value) return i;
        return -1;
    }

    private static int readInt32(byte[] data, int offset) {
        if (offset + 3 >= data.length) return 0;
        return ((data[offset] & 0xFF) << 24) | ((data[offset + 1] & 0xFF) << 16) |
                ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }

    private static void writeInt32(ByteArrayOutputStream out, int value) {
        out.write((value >> 24) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static void writeCString(ByteArrayOutputStream out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.write(bytes, 0, bytes.length);
        out.write(0);
    }

    private static byte[] md5(byte[] data) throws Exception {
        return MessageDigest.getInstance("MD5").digest(data);
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static String hex(byte[] data) {
        StringBuilder builder = new StringBuilder(data.length * 2);
        for (byte value : data) builder.append(String.format("%02x", value & 0xFF));
        return builder.toString();
    }

    private static byte[] hmacSha256(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] pbkdf2HmacSha256(byte[] password, byte[] salt, int iterations, int keyLength) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password, "HmacSHA256"));
        int hashLength = 32;
        int blocks = (keyLength + hashLength - 1) / hashLength;
        byte[] result = new byte[blocks * hashLength];
        int offset = 0;
        for (int block = 1; block <= blocks; block++) {
            mac.update(salt);
            mac.update((byte) (block >>> 24));
            mac.update((byte) (block >>> 16));
            mac.update((byte) (block >>> 8));
            mac.update((byte) block);
            byte[] u = mac.doFinal();
            byte[] t = u.clone();
            for (int i = 1; i < iterations; i++) {
                u = mac.doFinal(u);
                for (int j = 0; j < t.length; j++) t[j] ^= u[j];
            }
            System.arraycopy(t, 0, result, offset, t.length);
            offset += t.length;
        }
        if (result.length == keyLength) return result;
        byte[] trimmed = new byte[keyLength];
        System.arraycopy(result, 0, trimmed, 0, keyLength);
        return trimmed;
    }

    private static byte[] xor(byte[] left, byte[] right) {
        byte[] result = new byte[Math.min(left.length, right.length)];
        for (int i = 0; i < result.length; i++) result[i] = (byte) (left[i] ^ right[i]);
        return result;
    }
}
