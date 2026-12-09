package com.deatrg.fit900nb;

/**
 * Pure decoders for Fit900NB response payloads. No Android dependencies, so
 * these are directly unit-testable (see test/ProtocolTest.java).
 */
final class Parsers {

    private Parsers() {
    }

    static final class Battery {
        final int percent;
        final boolean charging;

        Battery(int percent, boolean charging) {
            this.percent = percent;
            this.charging = charging;
        }
    }

    /** Decodes a 0xD0 battery response; null when the payload is unusable. */
    static Battery batteryD0(byte[] payload, boolean currentCharging) {
        if (payload == null || payload.length == 0) return null;
        int value = payload[0] & 0xFF;
        int percent;
        boolean charging = currentCharging;
        if (value <= 100) {
            percent = value;
        } else {
            percent = value & 0x7F;
            charging = (value & 0x80) != 0;
        }
        return percent <= 100 ? new Battery(percent, charging) : null;
    }

    /** Decodes a 0xF2 device-state response (whole-unit, earbuds, or case). */
    static Battery deviceState(byte[] payload) {
        if (payload == null || payload.length < 4) return null;

        int type = payload[0] & 0xFF;
        boolean charging = payload.length > 4 && (payload[4] & 0x0F) == 1;

        if (type == 4) {
            int percent = payload[3] & 0xFF;
            return percent <= 100 ? new Battery(percent, charging) : null;
        }

        int left = payload[1] & 0xFF;
        int right = payload[2] & 0xFF;
        int box = payload[3] & 0xFF;
        if (left <= 100 && right <= 100 && (left > 0 || right > 0)) {
            return new Battery(Math.max(left, right), charging);
        }
        if (box <= 100 && box > 0) {
            return new Battery(box, charging);
        }
        return null;
    }

    static final class Anc {
        /** Slot index reported by the device, or -1 when the payload has none. */
        final int index;
        final int value;

        Anc(int index, int value) {
            this.index = index;
            this.value = value;
        }
    }

    /** Decodes a 0xCC/0xC1 ANC payload: [index, value] or just [value]. */
    static Anc anc(byte[] payload) {
        if (payload == null || payload.length == 0) return null;
        if (payload.length >= 2) {
            int a = payload[0] & 0xFF;
            int b = payload[1] & 0xFF;
            if (a >= 1 && a <= 0x7F && b <= 0x0F) {
                return new Anc(a, b);
            }
            return new Anc(-1, a);
        }
        return new Anc(-1, payload[0] & 0xFF);
    }

    static final class Scene {
        final int mode;
        /** Menu byte, or -1 when the payload carries none. */
        final int menu;

        Scene(int mode, int menu) {
            this.mode = mode;
            this.menu = menu;
        }
    }

    /** Decodes a 0x08/0x09 scene payload: [mode] or [mode, menu]. */
    static Scene scene(byte[] payload) {
        if (payload == null || payload.length == 0) return null;
        int mode = payload[0] & 0xFF;
        int menu = payload.length > 1 ? payload[1] & 0xFF : -1;
        return new Scene(mode, menu);
    }

    /** Decodes a 0xC6 version payload: ASCII text, or dotted decimal bytes. */
    static String version(byte[] payload) {
        if (payload == null || payload.length == 0) return "";
        boolean ascii = true;
        for (byte b : payload) {
            int c = b & 0xFF;
            if (c < 0x20 || c > 0x7E) {
                ascii = false;
                break;
            }
        }
        if (ascii) return Protocol.ascii(payload);
        StringBuilder sb = new StringBuilder("V");
        for (int i = 0; i < payload.length; i++) {
            if (i > 0) sb.append('.');
            sb.append(payload[i] & 0xFF);
        }
        return sb.toString();
    }
}
