package com.deatrg.fit900nb;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Edifier SPP v2 framing for Fit900NB.
 *
 * TX: AA EC CMD LEN_H LEN_L PAYLOAD... CRC
 * RX: BB EC CMD LEN_H LEN_L PAYLOAD... CRC   (some firmware sends CC instead of BB)
 *
 * CRC = sum(all bytes before CRC) & 0xFF.
 * Fit900NB product config uses encryption-method 0, so payloads are plaintext.
 */
final class Protocol {
    static final int HEADER_SEND = 0xAA;
    static final int HEADER_RECV = 0xBB;
    static final int HEADER_RECV_OLD = 0xCC;
    static final int APP_CODE = 0xEC;

    static final int CMD_SCENE_QUERY = 0x08;
    static final int CMD_SCENE_SET = 0x09;
    static final int CMD_EQ_QUERY = 0xD5;
    static final int CMD_EQ_SET = 0xC4;
    static final int CMD_VERSION = 0xC6;
    static final int CMD_NAME = 0xC9;
    static final int CMD_ANC_SET = 0xC1;
    static final int CMD_ANC_QUERY = 0xCC;
    static final int CMD_SHUTDOWN = 0xCE;
    static final int CMD_BATTERY = 0xD0;
    static final int CMD_FUNCTION = 0xD8;
    static final int CMD_DEVICE_STATE = 0xF2;

    /** Shared immutable empty payload; {@link #frame} copies it, so sharing is safe. */
    static final byte[] EMPTY = new byte[0];

    private static final int MAX_PAYLOAD = 4096;
    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

    private Protocol() {
    }

    static byte[] frame(int cmd, byte... payload) {
        if (payload == null) payload = EMPTY;
        int len = payload.length;
        byte[] out = new byte[5 + len + 1];
        out[0] = (byte) HEADER_SEND;
        out[1] = (byte) APP_CODE;
        out[2] = (byte) cmd;
        out[3] = (byte) ((len >>> 8) & 0xFF);
        out[4] = (byte) (len & 0xFF);
        System.arraycopy(payload, 0, out, 5, len);
        out[out.length - 1] = (byte) crc(out, out.length - 1);
        return out;
    }

    static int crc(byte[] data, int endExclusive) {
        return crcRange(data, 0, endExclusive);
    }

    static int crcRange(byte[] data, int start, int endExclusive) {
        int sum = 0;
        for (int i = start; i < endExclusive; i++) sum += data[i] & 0xFF;
        return sum & 0xFF;
    }

    /**
     * Growable receive buffer that parses frames in place. {@link #drainFrames()}
     * returns complete CRC-valid frames, keeps incomplete trailing bytes for the
     * next chunk, and skips garbage bytes — without copying the buffered data on
     * every read (only the small unconsumed tail is moved to the front).
     */
    static final class Buffer {
        byte[] data = new byte[1024];
        int len;

        void append(byte[] chunk, int count) {
            if (count <= 0) return;
            ensureCapacity(len + count);
            System.arraycopy(chunk, 0, data, len, count);
            len += count;
        }

        private void ensureCapacity(int capacity) {
            if (capacity <= data.length) return;
            int next = data.length;
            while (next < capacity) next *= 2;
            byte[] bigger = new byte[next];
            System.arraycopy(data, 0, bigger, 0, len);
            data = bigger;
        }

        List<Frame> drainFrames() {
            List<Frame> frames = new ArrayList<>();
            int off = 0;
            while (len - off >= 3) {
                int start = off;
                while (start < len && (data[start] & 0xFF) != HEADER_RECV
                        && (data[start] & 0xFF) != HEADER_RECV_OLD) {
                    start++;
                }
                off = start;
                if (len - off < 5) break;

                // Reject false syncs cheaply before paying for the CRC.
                if ((data[off + 1] & 0xFF) != APP_CODE) {
                    off++;
                    continue;
                }

                int payloadLen = ((data[off + 3] & 0xFF) << 8) | (data[off + 4] & 0xFF);
                if (payloadLen > MAX_PAYLOAD) {
                    off++;
                    continue;
                }
                int total = 5 + payloadLen + 1;
                if (len - off < total) break;

                int expected = data[off + total - 1] & 0xFF;
                int actual = crcRange(data, off, off + total - 1);
                if (expected != actual) {
                    // Not a frame boundary. Move one byte and keep looking.
                    off++;
                    continue;
                }

                byte[] payload = new byte[payloadLen];
                System.arraycopy(data, off + 5, payload, 0, payloadLen);
                frames.add(new Frame(
                        data[off] & 0xFF,
                        data[off + 1] & 0xFF,
                        data[off + 2] & 0xFF,
                        payloadLen,
                        payload,
                        expected));
                off += total;
            }

            if (off > 0) {
                int remaining = len - off;
                System.arraycopy(data, off, data, 0, remaining);
                len = remaining;
            }
            return frames;
        }
    }

    /** Compatibility wrapper for callers holding a {@link ByteArrayOutputStream}. */
    static List<Frame> drain(ByteArrayOutputStream buffer) {
        Buffer buf = new Buffer();
        byte[] data = buffer.toByteArray();
        buf.append(data, data.length);
        List<Frame> frames = buf.drainFrames();
        buffer.reset();
        if (buf.len > 0) buffer.write(buf.data, 0, buf.len);
        return frames;
    }

    private static void appendHexByte(StringBuilder sb, int value) {
        sb.append(HEX_DIGITS[(value >>> 4) & 0xF]);
        sb.append(HEX_DIGITS[value & 0xF]);
    }

    static String hex(byte[] data) {
        if (data == null) return "";
        StringBuilder sb = new StringBuilder(data.length * 3);
        for (int i = 0; i < data.length; i++) {
            if (i > 0) sb.append(' ');
            appendHexByte(sb, data[i] & 0xFF);
        }
        return sb.toString();
    }

    /** Hex of a whole frame without allocating a copy of its raw bytes first. */
    static String hexFrame(int header, int appCode, int cmd, byte[] payload, int crc) {
        if (payload == null) payload = EMPTY;
        StringBuilder sb = new StringBuilder((5 + payload.length + 1) * 3 - 1);
        appendHexByte(sb, header & 0xFF);
        sb.append(' ');
        appendHexByte(sb, appCode & 0xFF);
        sb.append(' ');
        appendHexByte(sb, cmd & 0xFF);
        sb.append(' ');
        appendHexByte(sb, (payload.length >>> 8) & 0xFF);
        sb.append(' ');
        appendHexByte(sb, payload.length & 0xFF);
        for (byte b : payload) {
            sb.append(' ');
            appendHexByte(sb, b & 0xFF);
        }
        sb.append(' ');
        appendHexByte(sb, crc & 0xFF);
        return sb.toString();
    }

    static String ascii(byte[] data) {
        if (data == null) return "";
        int end = data.length;
        while (end > 0 && (data[end - 1] == 0 || data[end - 1] == 0x20)) end--;
        return new String(data, 0, end, StandardCharsets.UTF_8).trim();
    }

    static final class Frame {
        final int header;
        final int appCode;
        final int cmd;
        final int length;
        final byte[] payload;
        final int crc;

        Frame(int header, int appCode, int cmd, int length, byte[] payload, int crc) {
            this.header = header;
            this.appCode = appCode;
            this.cmd = cmd;
            this.length = length;
            this.payload = payload;
            this.crc = crc;
        }

        byte[] raw() {
            byte[] out = new byte[5 + payload.length + 1];
            out[0] = (byte) header;
            out[1] = (byte) appCode;
            out[2] = (byte) cmd;
            out[3] = (byte) ((payload.length >>> 8) & 0xFF);
            out[4] = (byte) (payload.length & 0xFF);
            System.arraycopy(payload, 0, out, 5, payload.length);
            out[out.length - 1] = (byte) crc;
            return out;
        }
    }
}
