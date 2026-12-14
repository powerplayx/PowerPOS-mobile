package com.powerpos.mobile;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import javax.crypto.Cipher;

/**
 * Minimal MariaDB/MySQL client speaking the classic protocol (COM_QUERY).
 * It avoids shipping a JDBC driver, which would not run on Android 6.0, while
 * using the same TCP/SQL sync method and the same pp_* tables as PowerPOS win.
 */
final class MySqlWire implements SyncConnection {
    private static final int CLIENT_LONG_PASSWORD = 1;
    private static final int CLIENT_LONG_FLAG = 4;
    private static final int CLIENT_CONNECT_WITH_DB = 8;
    private static final int CLIENT_PROTOCOL_41 = 512;
    private static final int CLIENT_TRANSACTIONS = 8192;
    private static final int CLIENT_SECURE_CONNECTION = 32768;
    private static final int CLIENT_PLUGIN_AUTH = 524288;

    private static final int OK = 0x00;
    private static final int EOF = 0xFE;
    private static final int ERR = 0xFF;
    private static final int AUTH_MORE_DATA = 0x01;
    private static final int AUTH_SWITCH = 0xFE;

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private final String password;
    private final String database;
    private final String user;
    private int sequence;
    private String serverVersion = "";

    private MySqlWire(SyncSettings settings) throws IOException {
        this.password = settings.password == null ? "" : settings.password;
        this.database = settings.database == null ? "" : settings.database;
        this.user = settings.user == null ? "" : settings.user;
        this.socket = new Socket();
        this.socket.connect(new InetSocketAddress(settings.host, settings.effectivePort()), 10000);
        this.socket.setSoTimeout(60000);
        this.socket.setTcpNoDelay(true);
        this.in = new DataInputStream(socket.getInputStream());
        this.out = socket.getOutputStream();
    }

    static MySqlWire connect(SyncSettings settings) throws Exception {
        MySqlWire client = new MySqlWire(settings);
        try {
            client.authenticate();
            return client;
        } catch (Exception ex) {
            client.close();
            throw ex;
        }
    }

    @Override public String serverVersion() { return serverVersion; }

    // -------------------------------------------------------------- auth ----

    private void authenticate() throws Exception {
        byte[] greeting = readPacket();
        if (greeting.length == 0) throw new Exception("The MariaDB/MySQL server closed the connection.");
        if ((greeting[0] & 0xFF) == ERR) throw sqlError(greeting);
        if ((greeting[0] & 0xFF) != 10) throw new Exception("Unsupported MariaDB/MySQL protocol version.");
        int pos = 1;
        int end = indexOf(greeting, (byte) 0, pos);
        if (end < 0) throw new Exception("Malformed server greeting.");
        serverVersion = new String(greeting, pos, end - pos, StandardCharsets.UTF_8);
        pos = end + 1;
        pos += 4; // connection id
        if (pos + 8 > greeting.length) throw new Exception("Malformed server greeting.");
        byte[] scramble = new byte[20];
        System.arraycopy(greeting, pos, scramble, 0, 8);
        pos += 8;
        pos += 1; // filler
        int lower = le16(greeting, pos);
        pos += 2;
        pos += 1; // server charset
        pos += 2; // status
        int upper = le16(greeting, pos);
        pos += 2;
        int capabilities = lower | (upper << 16);
        int authLength = 0;
        if (pos < greeting.length) authLength = greeting[pos] & 0xFF;
        pos += 1;
        pos += 10; // reserved
        if (pos < greeting.length) {
            int copy = Math.min(12, greeting.length - pos);
            System.arraycopy(greeting, pos, scramble, 8, copy);
            int part2 = Math.max(13, authLength - 8);
            pos += Math.min(part2, greeting.length - pos);
        }
        String plugin = "mysql_native_password";
        if ((capabilities & CLIENT_PLUGIN_AUTH) != 0 && pos < greeting.length) {
            int pluginEnd = indexOf(greeting, (byte) 0, pos);
            if (pluginEnd < 0) pluginEnd = greeting.length;
            if (pluginEnd > pos) plugin = new String(greeting, pos, pluginEnd - pos, StandardCharsets.UTF_8);
        }
        if (plugin.length() == 0) plugin = "mysql_native_password";

        int flags = CLIENT_LONG_PASSWORD | CLIENT_LONG_FLAG | CLIENT_PROTOCOL_41 |
                CLIENT_TRANSACTIONS | CLIENT_SECURE_CONNECTION;
        if ((capabilities & CLIENT_PLUGIN_AUTH) != 0) flags |= CLIENT_PLUGIN_AUTH;
        boolean withDatabase = database.length() > 0;
        if (withDatabase && (capabilities & CLIENT_CONNECT_WITH_DB) != 0) flags |= CLIENT_CONNECT_WITH_DB;
        flags &= capabilities;

        byte[] authResponse;
        if (password.length() == 0) authResponse = new byte[0];
        else if ("sha256_password".equals(plugin)) authResponse = new byte[] { 0x01 };
        else authResponse = authToken(plugin, password, scramble);

        ByteArrayOutputStream response = new ByteArrayOutputStream();
        writeInt32LE(response, flags);
        writeInt32LE(response, 16777216);
        response.write(45); // utf8mb4_general_ci
        for (int i = 0; i < 23; i++) response.write(0);
        writeCString(response, user);
        if ((flags & CLIENT_SECURE_CONNECTION) != 0) response.write(authResponse.length);
        response.write(authResponse, 0, authResponse.length);
        if ((flags & CLIENT_CONNECT_WITH_DB) != 0) writeCString(response, database);
        if ((flags & CLIENT_PLUGIN_AUTH) != 0) writeCString(response, plugin);
        sendAuthPacket(response.toByteArray());

        String activePlugin = plugin;
        byte[] activeScramble = scramble;
        while (true) {
            byte[] packet = readPacket();
            if (packet.length == 0) throw new Exception("The MariaDB/MySQL server closed the connection.");
            int type = packet[0] & 0xFF;
            if (type == OK) break;
            if (type == ERR) throw sqlError(packet);
            if (type == AUTH_SWITCH) {
                if (packet.length == 1) {
                    throw new Exception("The server requested the old password authentication method, which is not supported.");
                }
                int sep = indexOf(packet, (byte) 0, 1);
                if (sep < 0) throw new Exception("Malformed authentication switch request.");
                activePlugin = new String(packet, 1, sep - 1, StandardCharsets.UTF_8);
                if (activePlugin.length() == 0) activePlugin = "mysql_native_password";
                int scrambleLength = Math.min(20, packet.length - sep - 1);
                activeScramble = new byte[scrambleLength];
                System.arraycopy(packet, sep + 1, activeScramble, 0, scrambleLength);
                byte[] token;
                if (password.length() == 0) token = new byte[0];
                else if ("sha256_password".equals(activePlugin)) token = new byte[] { 0x01 };
                else token = authToken(activePlugin, password, activeScramble);
                sendAuthPacket(token);
                continue;
            }
            if (type == AUTH_MORE_DATA) {
                if ("caching_sha2_password".equals(activePlugin)) {
                    if (packet.length >= 2 && packet[1] == 0x03) continue; // fast auth ok, next packet is OK
                    if (packet.length >= 2 && packet[1] == 0x04) {
                        if (password.length() == 0) {
                            sendAuthPacket(new byte[] { 0x00 });
                            continue;
                        }
                        sendAuthPacket(new byte[] { 0x02 }); // request the server RSA public key
                        byte[] keyPacket = readPacket();
                        if (keyPacket.length == 0) throw new Exception("The server did not return its public key.");
                        if ((keyPacket[0] & 0xFF) == ERR) throw sqlError(keyPacket);
                        if ((keyPacket[0] & 0xFF) != AUTH_MORE_DATA) {
                            throw new Exception("The server did not return its public key.");
                        }
                        byte[] key = new byte[keyPacket.length - 1];
                        System.arraycopy(keyPacket, 1, key, 0, key.length);
                        sendAuthPacket(encryptPassword(password, activeScramble, key));
                        continue;
                    }
                }
                if ("sha256_password".equals(activePlugin)) {
                    if (packet.length <= 1) throw new Exception("The server did not return its public key.");
                    byte[] key = new byte[packet.length - 1];
                    System.arraycopy(packet, 1, key, 0, key.length);
                    sendAuthPacket(encryptPassword(password, activeScramble, key));
                    continue;
                }
                throw new Exception("Unexpected authentication response from the server.");
            }
            throw new Exception("Unexpected authentication packet from the server.");
        }
        if (withDatabase && (flags & CLIENT_CONNECT_WITH_DB) == 0) {
            execute("USE " + quoteIdentifier(database));
        }
    }

    private static String quoteIdentifier(String value) {
        return "`" + value.replace("`", "``") + "`";
    }

    private static byte[] authToken(String plugin, String password, byte[] scramble) throws Exception {
        byte[] pass = password == null ? new byte[0] : password.getBytes(StandardCharsets.UTF_8);
        if (pass.length == 0) return new byte[0];
        if ("mysql_native_password".equals(plugin)) {
            byte[] stage1 = sha1(pass);
            byte[] stage2 = sha1(stage1);
            byte[] stage3 = sha1(concat(scramble, stage2));
            return xor(stage1, stage3);
        }
        if ("caching_sha2_password".equals(plugin)) {
            byte[] hash1 = sha256(pass);
            byte[] hash2 = sha256(hash1);
            byte[] hash3 = sha256(concat(hash2, scramble));
            return xor(hash1, hash3);
        }
        if ("mysql_clear_password".equals(plugin)) {
            byte[] result = new byte[pass.length + 1];
            System.arraycopy(pass, 0, result, 0, pass.length);
            return result;
        }
        if ("sha256_password".equals(plugin)) return new byte[] { 0x01 };
        throw new Exception("The server uses the '" + plugin + "' authentication plugin, which is not supported. " +
                "Use a MariaDB/MySQL user with mysql_native_password or caching_sha2_password.");
    }

    private static byte[] encryptPassword(String password, byte[] scramble, byte[] publicKey) throws Exception {
        byte[] pass = password == null ? new byte[0] : password.getBytes(StandardCharsets.UTF_8);
        byte[] xored = new byte[pass.length + 1];
        for (int i = 0; i < pass.length; i++) {
            int mask = scramble.length == 0 ? 0 : scramble[i % scramble.length] & 0xFF;
            xored[i] = (byte) (pass[i] ^ mask);
        }
        byte[] der = pemToDer(publicKey);
        PublicKey key = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        return cipher.doFinal(xored);
    }

    private static byte[] pemToDer(byte[] pem) {
        String text = new String(pem, StandardCharsets.US_ASCII);
        if (text.indexOf("-----BEGIN") < 0) return pem;
        StringBuilder base64 = new StringBuilder();
        for (String line : text.split("\\r?\\n")) {
            String clean = line.trim();
            if (clean.length() == 0 || clean.startsWith("-----")) continue;
            base64.append(clean);
        }
        return Base64Codec.decode(base64.toString());
    }

    // ----------------------------------------------------------- queries ----

    @Override public void execute(String sql) throws Exception {
        byte[] query = sql.getBytes(StandardCharsets.UTF_8);
        byte[] command = new byte[query.length + 1];
        command[0] = 0x03;
        System.arraycopy(query, 0, command, 1, query.length);
        sequence = 0;
        writePacket(command);
        byte[] packet = readPacket();
        if (packet.length == 0) throw new Exception("The MariaDB/MySQL server closed the connection.");
        int type = packet[0] & 0xFF;
        if (type == ERR) throw sqlError(packet);
        if (type == OK) return;
        if (type == 0xFB) throw new Exception("The server requested a local file, which is not supported.");
        consumeResultSet(packet);
    }

    @Override public long queryLong(String sql) throws Exception {
        byte[] query = sql.getBytes(StandardCharsets.UTF_8);
        byte[] command = new byte[query.length + 1];
        command[0] = 0x03;
        System.arraycopy(query, 0, command, 1, query.length);
        sequence = 0;
        writePacket(command);
        byte[] packet = readPacket();
        if (packet.length == 0) throw new Exception("The MariaDB/MySQL server closed the connection.");
        int type = packet[0] & 0xFF;
        if (type == ERR) throw sqlError(packet);
        if (type == OK) return 0;
        if (type == 0xFB) throw new Exception("The server requested a local file, which is not supported.");
        LengthEncoded columns = readLengthEncoded(packet, 0);
        int columnCount = (int) columns.value;
        for (int i = 0; i < columnCount; i++) readPacket();
        byte[] afterColumns = readPacket();
        if ((afterColumns[0] & 0xFF) == ERR) throw sqlError(afterColumns);
        long result = 0;
        boolean first = true;
        while (true) {
            byte[] row = readPacket();
            if (row.length == 0) throw new Exception("The MariaDB/MySQL server closed the connection.");
            int rowType = row[0] & 0xFF;
            if (rowType == ERR) throw sqlError(row);
            if (rowType == EOF && row.length < 9) break;
            if (first) {
                LengthEncoded cell = readLengthEncoded(row, 0);
                if (!cell.isNull && cell.next <= row.length) {
                    int length = (int) Math.min(cell.value, row.length - cell.next);
                    String text = new String(row, cell.next, length, StandardCharsets.UTF_8).trim();
                    try { result = Long.parseLong(text); } catch (NumberFormatException ignored) { result = 0; }
                }
                first = false;
            }
        }
        return result;
    }

    private void consumeResultSet(byte[] first) throws Exception {
        LengthEncoded columns = readLengthEncoded(first, 0);
        int columnCount = (int) columns.value;
        for (int i = 0; i < columnCount; i++) readPacket();
        byte[] afterColumns = readPacket();
        if ((afterColumns[0] & 0xFF) == ERR) throw sqlError(afterColumns);
        while (true) {
            byte[] row = readPacket();
            if (row.length == 0) throw new Exception("The MariaDB/MySQL server closed the connection.");
            int type = row[0] & 0xFF;
            if (type == ERR) throw sqlError(row);
            if (type == EOF && row.length < 9) return;
        }
    }

    @Override public void begin() throws Exception { execute("START TRANSACTION"); }
    @Override public void commit() throws Exception { execute("COMMIT"); }
    @Override public void rollback() throws Exception { execute("ROLLBACK"); }

    @Override public void close() {
        try {
            sequence = 0;
            writePacket(new byte[] { 0x01 });
        } catch (Exception ignored) { }
        try { socket.close(); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------- packets ----

    private byte[] readPacket() throws IOException {
        byte[] header = readFully(4);
        int length = (header[0] & 0xFF) | ((header[1] & 0xFF) << 8) | ((header[2] & 0xFF) << 16);
        sequence = header[3] & 0xFF;
        byte[] payload = readFully(length);
        if (length < 0xFFFFFF) return payload;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.write(payload, 0, payload.length);
        while (true) {
            byte[] moreHeader = readFully(4);
            int moreLength = (moreHeader[0] & 0xFF) | ((moreHeader[1] & 0xFF) << 8) | ((moreHeader[2] & 0xFF) << 16);
            sequence = moreHeader[3] & 0xFF;
            byte[] more = readFully(moreLength);
            buffer.write(more, 0, more.length);
            if (moreLength < 0xFFFFFF) break;
        }
        return buffer.toByteArray();
    }

    /** Continue an authentication exchange: the next packet uses the next sequence number. */
    private void sendAuthPacket(byte[] payload) throws IOException {
        sequence = (sequence + 1) & 0xFF;
        writePacket(payload);
    }

    private void writePacket(byte[] payload) throws IOException {
        int offset = 0;
        while (true) {
            int chunk = Math.min(payload.length - offset, 0xFFFFFF);
            out.write(chunk & 0xFF);
            out.write((chunk >> 8) & 0xFF);
            out.write((chunk >> 16) & 0xFF);
            out.write(sequence & 0xFF);
            out.write(payload, offset, chunk);
            sequence = (sequence + 1) & 0xFF;
            offset += chunk;
            if (chunk < 0xFFFFFF) break;
        }
        out.flush();
    }

    private byte[] readFully(int length) throws IOException {
        byte[] data = new byte[length];
        in.readFully(data);
        return data;
    }

    private Exception sqlError(byte[] packet) {
        if (packet.length < 3) return new Exception("MariaDB/MySQL returned an error.");
        int code = (packet[1] & 0xFF) | ((packet[2] & 0xFF) << 8);
        String state = "";
        int start = 3;
        if (packet.length > 3 && packet[3] == '#') {
            if (packet.length >= 9) state = new String(packet, 4, 5, StandardCharsets.UTF_8);
            start = 9;
        }
        String message = start < packet.length
                ? new String(packet, start, packet.length - start, StandardCharsets.UTF_8) : "";
        return new Exception("MariaDB/MySQL error " + code + (state.length() > 0 ? " (" + state + ")" : "") +
                (message.length() > 0 ? ": " + message : ""));
    }

    private static final class LengthEncoded {
        long value;
        int next;
        boolean isNull;
    }

    private static LengthEncoded readLengthEncoded(byte[] data, int offset) {
        LengthEncoded result = new LengthEncoded();
        if (offset >= data.length) { result.next = data.length; result.isNull = true; return result; }
        int first = data[offset] & 0xFF;
        if (first < 0xFB) {
            result.value = first;
            result.next = offset + 1;
        } else if (first == 0xFB) {
            result.isNull = true;
            result.next = offset + 1;
        } else if (first == 0xFC) {
            result.value = (data[offset + 1] & 0xFFL) | ((data[offset + 2] & 0xFFL) << 8);
            result.next = offset + 3;
        } else if (first == 0xFD) {
            result.value = (data[offset + 1] & 0xFFL) | ((data[offset + 2] & 0xFFL) << 8) |
                    ((data[offset + 3] & 0xFFL) << 16);
            result.next = offset + 4;
        } else if (first == 0xFE) {
            result.value = 0;
            for (int i = 0; i < 8; i++) result.value |= (data[offset + 1 + i] & 0xFFL) << (8 * i);
            result.next = offset + 9;
        } else {
            result.value = 0;
            result.next = offset + 1;
        }
        return result;
    }

    private static int indexOf(byte[] data, byte value, int from) {
        for (int i = from; i < data.length; i++) if (data[i] == value) return i;
        return -1;
    }

    private static int le16(byte[] data, int offset) {
        if (offset + 1 >= data.length) return 0;
        return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8);
    }

    private static void writeInt32LE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 24) & 0xFF);
    }

    private static void writeCString(ByteArrayOutputStream out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.write(bytes, 0, bytes.length);
        out.write(0);
    }

    private static byte[] sha1(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-1").digest(data);
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static byte[] concat(byte[] left, byte[] right) {
        byte[] result = new byte[left.length + right.length];
        System.arraycopy(left, 0, result, 0, left.length);
        System.arraycopy(right, 0, result, left.length, right.length);
        return result;
    }

    private static byte[] xor(byte[] left, byte[] right) {
        byte[] result = new byte[Math.min(left.length, right.length)];
        for (int i = 0; i < result.length; i++) result[i] = (byte) (left[i] ^ right[i]);
        return result;
    }
}
