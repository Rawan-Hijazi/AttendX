package com.attendx.app.bluetooth;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.attendx.app.student.FocusTracker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Student's phone: connects to the professor's phone over Bluetooth and sends the check-in.
 * If the phones are too far apart (not in the same room) the connection fails.
 * After a check-in the connection stays open: when the professor ends the class,
 * their phone sends "END" and focus mode stops on the student's phone. While it is open,
 * sendLive() reports time away to the professor ("AWAY;…"), so the seat map turns red live.
 */
public class ClassClient {

    private static final String TAG = "AttendX";

    // the answer comes back on the main thread
    public interface Result {
        void onAnswer(String reply); // "OK;name", "ERR;..." or null = could not connect
    }

    // the open link to the professor's phone after a check-in (null = none)
    private static OutputStream live;

    private final BluetoothAdapter adapter;
    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());

    public ClassClient(Context context) {
        appContext = context.getApplicationContext();
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
    }

    public boolean isOn() {
        return adapter != null && adapter.isEnabled();
    }

    // phones paired once in Settings > Bluetooth (the professor's phone is one of them)
    @SuppressLint("MissingPermission")
    public List<BluetoothDevice> pairedPhones() {
        List<BluetoothDevice> list = new ArrayList<>();
        if (adapter == null) return list;
        try {
            list.addAll(adapter.getBondedDevices());
        } catch (SecurityException ignored) {
            // no permission: empty list
        }
        return list;
    }

    @SuppressLint("MissingPermission")
    public static String nameOf(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null ? d.getAddress() : n;
        } catch (SecurityException e) {
            return d.getAddress();
        }
    }

    // connect, send one line, read one line (on a background thread)
    @SuppressLint("MissingPermission")
    public void send(String address, String line, Result result) {
        new Thread(() -> {
            String reply = null;
            BluetoothSocket socket = null;
            try {
                BluetoothDevice prof = adapter.getRemoteDevice(address);
                socket = prof.createInsecureRfcommSocketToServiceRecord(ClassServer.APP_UUID);
                socket.connect(); // fails if the professor's phone is out of range
                OutputStream out = socket.getOutputStream();
                out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                reply = in.readLine();
                String answer = reply;
                handler.post(() -> result.onAnswer(answer));
                if (reply != null && (reply.startsWith("OK") || reply.equals("ERR;ALREADY"))) {
                    live = out;     // sendLive() can use the link from now on
                    waitForEnd(in); // keep listening on this thread until the class ends
                }
            } catch (IOException | SecurityException | IllegalArgumentException e) {
                Log.d(TAG, "Bluetooth check-in failed: " + e.getMessage());
                if (reply == null) handler.post(() -> result.onAnswer(null));
            } finally {
                live = null; // the link is gone
                try {
                    if (socket != null) socket.close();
                } catch (IOException ignored) {
                }
            }
        }, "bt-checkin").start();
    }

    // one line to the professor's phone over the open link (writing is slow work: its own thread)
    public static void sendLive(String line) {
        OutputStream out = live;
        if (out == null) return; // not connected (e.g. checked in before, or the class ended)
        new Thread(() -> {
            try {
                out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (IOException e) {
                Log.d(TAG, "Live update failed: " + e.getMessage());
            }
        }, "bt-live").start();
    }

    // blocks until the professor's phone sends "END" (or the link breaks)
    private void waitForEnd(BufferedReader in) throws IOException {
        String line;
        while ((line = in.readLine()) != null) {
            if (line.equals("END")) {
                Log.d(TAG, "The professor ended the class");
                handler.post(() -> FocusTracker.classEnded(appContext)); // stop focus on the main thread
                return;
            }
        }
    }
}
