package com.deatrg.fit900nb;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Minimal blocking SPP client. All callbacks arrive on a background thread;
 * writes run on a dedicated daemon writer thread so callers (the UI thread)
 * never block on socket I/O. One instance serves one connection attempt —
 * after {@link #close()} it is not reused.
 */
final class SppClient {
    interface Listener {
        void onState(String state, String message);

        void onFrame(Protocol.Frame frame);

        void onLog(String message);
    }

    private interface SocketAttempt {
        BluetoothSocket create() throws Exception;
    }

    private static final UUID SPP_UUID =
            UUID.fromString("EDF00000-EDFE-DFED-FEDF-EDFEDFEDFEDF");

    private final BluetoothAdapter adapter;
    private final BluetoothDevice device;
    private final Listener listener;
    private final Object lock = new Object();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fit900nb-write");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean running;
    private volatile BluetoothSocket socket;
    /** Socket currently inside connect(); tracked so close() can abort it. */
    private volatile BluetoothSocket pendingSocket;
    private volatile IOException lastConnectError;
    private volatile InputStream input;
    private volatile OutputStream output;

    SppClient(BluetoothAdapter adapter, BluetoothDevice device, Listener listener) {
        this.adapter = adapter;
        this.device = device;
        this.listener = listener;
    }

    void connect() {
        synchronized (lock) {
            if (running) return;
            running = true;
        }
        new Thread(this::doConnect, "fit900nb-connect").start();
    }

    /** Try one connection strategy; returns the connected socket or null. */
    private BluetoothSocket tryConnect(SocketAttempt attempt) {
        if (!running) return null;
        BluetoothSocket s = null;
        try {
            s = attempt.create();
            pendingSocket = s;
            s.connect();
            return s;
        } catch (Exception e) {
            Throwable cause = e;
            if (e instanceof InvocationTargetException && e.getCause() != null) {
                cause = e.getCause();
            }
            lastConnectError = cause instanceof IOException
                    ? (IOException) cause : new IOException(cause);
            closeQuietly(s);
            if (pendingSocket == s) pendingSocket = null;
            return null;
        }
    }

    private void doConnect() {
        listener.onState("connecting", "正在建立 SPP 连接…");
        try {
            if (adapter != null && adapter.isDiscovering()) adapter.cancelDiscovery();
        } catch (SecurityException ignored) {
        }

        // Primary path: the service record Edifier advertises.
        BluetoothSocket s = tryConnect(() -> device.createRfcommSocketToServiceRecord(SPP_UUID));
        // Fallback 1: insecure service record.
        if (s == null) {
            s = tryConnect(() -> device.createInsecureRfcommSocketToServiceRecord(SPP_UUID));
        }
        // Fallback 2: direct RFCOMM channel 1.
        if (s == null) {
            s = tryConnect(() -> {
                Method m = device.getClass().getMethod("createRfcommSocket", int.class);
                return (BluetoothSocket) m.invoke(device, 1);
            });
        }

        if (s == null) {
            if (!running) return;
            running = false;
            writer.shutdown();
            listener.onState("disconnected", "连接失败："
                    + (lastConnectError == null ? "未知错误" : safeMessage(lastConnectError)));
            return;
        }
        if (!running) {
            close();
            return;
        }

        try {
            synchronized (lock) {
                if (!running) {
                    closeQuietly(s);
                    if (pendingSocket == s) pendingSocket = null;
                    return;
                }
                socket = s;
                if (pendingSocket == s) pendingSocket = null;
                input = s.getInputStream();
                output = s.getOutputStream();
            }
        } catch (IOException e) {
            closeQuietly(s);
            synchronized (lock) {
                if (socket == s) {
                    socket = null;
                    input = null;
                    output = null;
                }
                if (pendingSocket == s) pendingSocket = null;
            }
            if (!running) return;
            running = false;
            writer.shutdown();
            listener.onState("disconnected", "获取数据流失败：" + safeMessage(e));
            return;
        }

        if (!running) {
            close();
            return;
        }
        listener.onState("connected", "SPP 已连接");
        new Thread(this::readLoop, "fit900nb-read").start();
    }

    private void readLoop() {
        Protocol.Buffer buffer = new Protocol.Buffer();
        byte[] chunk = new byte[1024];
        try {
            while (running) {
                InputStream in = input;
                if (in == null) break;
                int n = in.read(chunk);
                if (n < 0) break;
                if (n == 0) continue;
                buffer.append(chunk, n);
                for (Protocol.Frame frame : buffer.drainFrames()) {
                    listener.onFrame(frame);
                }
            }
        } catch (IOException e) {
            if (running) listener.onLog("读取结束：" + safeMessage(e));
        } catch (RuntimeException e) {
            if (running) listener.onLog("读取异常：" + safeMessage(e));
        } finally {
            boolean notify;
            synchronized (lock) {
                notify = running;
                if (notify) {
                    running = false;
                    closeQuietly(socket);
                    socket = null;
                    input = null;
                    output = null;
                }
            }
            if (notify) {
                writer.shutdown();
                listener.onState("disconnected", "连接已断开");
            }
        }
    }

    /** Enqueues a write on the writer thread; returns immediately. */
    void send(byte[] data) {
        if (data == null || !running || output == null) {
            listener.onLog("未连接，无法发送");
            return;
        }
        final byte[] payload = data.clone();
        try {
            writer.execute(() -> {
                OutputStream out = output;
                if (out == null || !running) return;
                try {
                    out.write(payload);
                    out.flush();
                } catch (IOException | RuntimeException e) {
                    listener.onLog("发送失败：" + safeMessage(e));
                    if (close()) listener.onState("disconnected", "连接已断开");
                }
            });
        } catch (RejectedExecutionException e) {
            listener.onLog("未连接，无法发送");
        }
    }

    boolean close() {
        synchronized (lock) {
            boolean active = running || socket != null || pendingSocket != null
                    || input != null || output != null;
            running = false;
            closeQuietly(pendingSocket);
            pendingSocket = null;
            closeQuietly(socket);
            socket = null;
            input = null;
            output = null;
            writer.shutdown();
            return active;
        }
    }

    private static void closeQuietly(BluetoothSocket s) {
        if (s == null) return;
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }

    private static String safeMessage(Throwable t) {
        String m = t.getMessage();
        return m == null || m.isEmpty() ? t.getClass().getSimpleName() : m;
    }
}
