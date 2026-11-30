package com.attendx.app.data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * The rotating 6-digit check-in code (like the codes in an authenticator app).
 * The professor's screen and the student's phone both CALCULATE the code from
 * the course + the current 30-second window, so no internet is needed and both
 * phones always agree (as long as their clocks are right).
 * A code sent to a friend at home stops working within 30 seconds.
 */
public class CheckInCode {

    public static final int WINDOW_SEC = 30;
    private static final String SECRET = "AttendX-UoS-2026"; // shared by every copy of the app

    // which 30-second window we are in (0, 1, 2 ... since 1970)
    public static long window(long timeMs) {
        return timeMs / 1000 / WINDOW_SEC;
    }

    // the code for one course in one window, e.g. "482913"
    public static String codeFor(long courseId, long window) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] h = sha.digest((SECRET + ":" + courseId + ":" + window).getBytes(StandardCharsets.UTF_8));
            int n = ((h[0] & 0x7f) << 24) | ((h[1] & 0xff) << 16) | ((h[2] & 0xff) << 8) | (h[3] & 0xff);
            return String.format(Locale.US, "%06d", n % 1000000);
        } catch (Exception e) {
            return "000000";
        }
    }

    // the code the professor shows right now
    public static String current(long courseId) {
        return codeFor(courseId, window(System.currentTimeMillis()));
    }

    // seconds until the code changes (30 ... 1)
    public static int secondsLeft() {
        long sec = System.currentTimeMillis() / 1000;
        return (int) (WINDOW_SEC - sec % WINDOW_SEC);
    }

    // "482913" -> "482 913" (easier to read on the projector)
    public static String pretty(String code) {
        return code.substring(0, 3) + " " + code.substring(3);
    }

    // the student's code is accepted for this window AND the one before
    // (so a student who types slowly at the last second is not refused)
    public static boolean matches(long courseId, String typed) {
        long w = window(System.currentTimeMillis());
        return typed.equals(codeFor(courseId, w)) || typed.equals(codeFor(courseId, w - 1));
    }
}
