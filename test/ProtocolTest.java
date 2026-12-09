package com.deatrg.fit900nb;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Dependency-free checks for Protocol + Parsers. Run by build.sh before
 * packaging; any failure throws AssertionError and stops the build.
 * This file is compiled against the app classes but never packaged.
 */
public final class ProtocolTest {
    private static int checks;

    public static void main(String[] args) {
        testFrameRoundTrip();
        testSplitAcrossChunks();
        testGarbagePrefix();
        testBadAppCodeSkipped();
        testBadCrcResyncsToValidFrame();
        testOversizedLengthSkipped();
        testHeaderBytesInsidePayload();
        testStreamDrainCompatibility();
        testHex();
        testParsers();
        System.out.println("ProtocolTest: " + checks + " checks passed");
    }

    // ------------------------------------------------------------- helpers

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
    }

    private static void checkEq(Object expected, Object actual, String label) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }

    /** Builds a valid RX frame independently of Protocol.frame (own CRC loop). */
    private static byte[] rxFrame(int cmd, byte[] payload) {
        byte[] out = new byte[5 + payload.length + 1];
        out[0] = (byte) 0xBB;
        out[1] = (byte) 0xEC;
        out[2] = (byte) cmd;
        out[3] = (byte) ((payload.length >>> 8) & 0xFF);
        out[4] = (byte) (payload.length & 0xFF);
        System.arraycopy(payload, 0, out, 5, payload.length);
        int sum = 0;
        for (int i = 0; i < out.length - 1; i++) sum += out[i] & 0xFF;
        out[out.length - 1] = (byte) (sum & 0xFF);
        return out;
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] part : parts) total += part.length;
        byte[] out = new byte[total];
        int off = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, out, off, part.length);
            off += part.length;
        }
        return out;
    }

    private static Protocol.Buffer bufferOf(byte[]... chunks) {
        Protocol.Buffer buffer = new Protocol.Buffer();
        for (byte[] chunk : chunks) buffer.append(chunk, chunk.length);
        return buffer;
    }

    // --------------------------------------------------------------- tests

    private static void testFrameRoundTrip() {
        byte[] frame = Protocol.frame(Protocol.CMD_BATTERY, Protocol.EMPTY);
        check(frame.length == 6, "empty-payload frame length");
        check((frame[0] & 0xFF) == 0xAA && (frame[1] & 0xFF) == 0xEC, "TX header bytes");
        int sum = 0;
        for (int i = 0; i < frame.length - 1; i++) sum += frame[i] & 0xFF;
        check((frame[frame.length - 1] & 0xFF) == (sum & 0xFF), "frame CRC");

        byte[] withPayload = Protocol.frame(Protocol.CMD_ANC_SET, bytes(0x10, 0x03));
        check(withPayload.length == 8, "payload frame length");
        check((withPayload[4] & 0xFF) == 2, "payload length field");

        // EMPTY is shared: mutating a built frame must not corrupt later frames.
        frame[2] = 0;
        check(Protocol.EMPTY.length == 0, "EMPTY stays empty");
    }

    private static void testSplitAcrossChunks() {
        byte[] raw = rxFrame(Protocol.CMD_BATTERY, bytes(0x55));
        Protocol.Buffer buffer = new Protocol.Buffer();
        buffer.append(Arrays.copyOfRange(raw, 0, 3), 3);
        List<Protocol.Frame> first = buffer.drainFrames();
        check(first.isEmpty(), "partial frame yields nothing");
        check(buffer.len == 3, "partial bytes retained");

        buffer.append(Arrays.copyOfRange(raw, 3, raw.length), raw.length - 3);
        List<Protocol.Frame> second = buffer.drainFrames();
        check(second.size() == 1, "completed frame parsed");
        check(second.get(0).cmd == Protocol.CMD_BATTERY, "completed frame cmd");
        check(second.get(0).payload.length == 1
                && (second.get(0).payload[0] & 0xFF) == 0x55, "completed frame payload");
        check(buffer.len == 0, "buffer empty after complete frame");
    }

    private static void testGarbagePrefix() {
        byte[] raw = rxFrame(Protocol.CMD_VERSION, bytes(0x31));
        List<Protocol.Frame> frames = bufferOf(concat(bytes(0x00, 0x11, 0x22), raw)).drainFrames();
        check(frames.size() == 1 && frames.get(0).cmd == Protocol.CMD_VERSION,
                "garbage prefix skipped");
    }

    private static void testBadAppCodeSkipped() {
        // BB 00 ... looks like a header but the app code is wrong: must skip.
        byte[] bogus = bytes(0xBB, 0x00, 0x01, 0x00, 0x01, 0x7F, 0x00);
        byte[] raw = rxFrame(Protocol.CMD_BATTERY, bytes(0x2A));
        List<Protocol.Frame> frames = bufferOf(concat(bogus, raw)).drainFrames();
        check(frames.size() == 1 && frames.get(0).cmd == Protocol.CMD_BATTERY,
                "bad app code skipped, valid frame kept");
    }

    private static void testBadCrcResyncsToValidFrame() {
        byte[] corrupted = rxFrame(Protocol.CMD_BATTERY, bytes(0x01));
        corrupted[corrupted.length - 1] ^= 0x5A;
        byte[] raw = rxFrame(Protocol.CMD_NAME, bytes(0x41));
        List<Protocol.Frame> frames = bufferOf(concat(corrupted, raw)).drainFrames();
        check(frames.size() == 1 && frames.get(0).cmd == Protocol.CMD_NAME,
                "CRC failure resyncs to next valid frame");
    }

    private static void testOversizedLengthSkipped() {
        // Header claims a 5000-byte payload (> 4096 cap): skip one byte, resync.
        byte[] bogus = bytes(0xBB, 0xEC, 0x01, 0x13, 0x88, 0x00, 0x00);
        byte[] raw = rxFrame(Protocol.CMD_BATTERY, bytes(0x0A));
        List<Protocol.Frame> frames = bufferOf(concat(bogus, raw)).drainFrames();
        check(frames.size() == 1 && frames.get(0).cmd == Protocol.CMD_BATTERY,
                "oversized length skipped");
    }

    private static void testHeaderBytesInsidePayload() {
        byte[] payload = bytes(0xBB, 0xEC, 0x01, 0x00, 0x01);
        byte[] raw = rxFrame(Protocol.CMD_FUNCTION, payload);
        List<Protocol.Frame> frames = bufferOf(raw).drainFrames();
        check(frames.size() == 1, "payload header bytes not split");
        check(Arrays.equals(payload, frames.get(0).payload), "payload preserved verbatim");
    }

    private static void testStreamDrainCompatibility() {
        byte[] raw = rxFrame(Protocol.CMD_SCENE_QUERY, bytes(0x02, 0x00));
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        stream.write(raw, 0, 4);
        check(Protocol.drain(stream).isEmpty(), "stream drain: partial yields nothing");
        stream.write(raw, 4, raw.length - 4);
        List<Protocol.Frame> frames = Protocol.drain(stream);
        check(frames.size() == 1 && frames.get(0).cmd == Protocol.CMD_SCENE_QUERY,
                "stream drain: completed frame parsed");
        check(stream.size() == 0, "stream drain: buffer consumed");
    }

    private static void testHex() {
        checkEq("0A FF 00", Protocol.hex(bytes(0x0A, 0xFF, 0x00)), "hex bytes");
        checkEq("", Protocol.hex(null), "hex null");
        byte[] raw = rxFrame(Protocol.CMD_BATTERY, bytes(0x55));
        Protocol.Frame frame = bufferOf(raw).drainFrames().get(0);
        checkEq(Protocol.hex(frame.raw()),
                Protocol.hexFrame(frame.header, frame.appCode, frame.cmd, frame.payload, frame.crc),
                "hexFrame matches hex(raw)");
    }

    private static void testParsers() {
        // batteryD0
        Parsers.Battery b1 = Parsers.batteryD0(new byte[]{50}, false);
        check(b1 != null && b1.percent == 50 && !b1.charging, "batteryD0 plain percent");
        Parsers.Battery b2 = Parsers.batteryD0(new byte[]{(byte) 0xE4}, false);
        check(b2 != null && b2.percent == 100 && b2.charging, "batteryD0 charging flag in high bit");
        check(Parsers.batteryD0(new byte[]{(byte) 0xFF}, true) == null,
                "batteryD0 out-of-range rejected");
        check(Parsers.batteryD0(new byte[0], false) == null, "batteryD0 empty rejected");

        // deviceState
        Parsers.Battery d1 = Parsers.deviceState(new byte[]{4, 0, 0, 75, 1});
        check(d1 != null && d1.percent == 75 && d1.charging, "deviceState whole-unit type 4");
        Parsers.Battery d2 = Parsers.deviceState(new byte[]{1, 80, 60, 0, 0});
        check(d2 != null && d2.percent == 80, "deviceState earbuds take max");
        Parsers.Battery d3 = Parsers.deviceState(new byte[]{1, 0, 0, 42, 0});
        check(d3 != null && d3.percent == 42, "deviceState falls back to case");
        check(Parsers.deviceState(new byte[]{1, 0, 0, 0, 0}) == null,
                "deviceState all-zero rejected");
        check(Parsers.deviceState(new byte[]{1, 2}) == null, "deviceState short payload rejected");

        // anc
        Parsers.Anc a1 = Parsers.anc(new byte[]{0x10, 3});
        check(a1 != null && a1.index == 0x10 && a1.value == 3, "anc index+value payload");
        Parsers.Anc a2 = Parsers.anc(new byte[]{3});
        check(a2 != null && a2.index == -1 && a2.value == 3, "anc value-only payload");
        Parsers.Anc a3 = Parsers.anc(new byte[]{0, 9});
        check(a3 != null && a3.index == -1 && a3.value == 0,
                "anc invalid index falls back to value-only");
        check(Parsers.anc(new byte[0]) == null, "anc empty rejected");

        // scene
        Parsers.Scene s1 = Parsers.scene(new byte[]{2, 1});
        check(s1 != null && s1.mode == 2 && s1.menu == 1, "scene mode+menu");
        Parsers.Scene s2 = Parsers.scene(new byte[]{1});
        check(s2 != null && s2.mode == 1 && s2.menu == -1, "scene mode only");
        check(Parsers.scene(new byte[0]) == null, "scene empty rejected");

        // version
        checkEq("1.0.1", Parsers.version("1.0.1".getBytes(StandardCharsets.UTF_8)), "version ascii");
        checkEq("V1.0.2", Parsers.version(new byte[]{1, 0, 2}), "version binary");
        checkEq("", Parsers.version(new byte[0]), "version empty");
    }
}
