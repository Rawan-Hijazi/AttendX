package com.attendx.app.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Small settings saved with SharedPreferences:
 * who is signed in, the class rules and the focus-mode counters.
 */
public class Session {

    private final SharedPreferences prefs;

    public Session(Context context) {
        prefs = context.getSharedPreferences("attendx", Context.MODE_PRIVATE);
    }

    // ---------- sign in ----------
    public void login(String id, String role, boolean remember) {
        prefs.edit().putString("user_id", id).putString("role", role).putBoolean("remember", remember).apply();
    }

    public void logout() {
        prefs.edit().remove("user_id").remove("role").remove("remember").apply();
    }

    public String userId() {
        return prefs.getString("user_id", null);
    }

    public String role() {
        return prefs.getString("role", "student");
    }

    public boolean isLoggedIn() {
        return userId() != null;
    }

    public boolean remember() {
        return prefs.getBoolean("remember", false);
    }

    public boolean seenWelcome() {
        return prefs.getBoolean("seen_welcome", false);
    }

    public void setSeenWelcome() {
        prefs.edit().putBoolean("seen_welcome", true).apply();
    }

    public String lang() {
        return prefs.getString("lang", "en");
    }

    public void setLang(String lang) {
        prefs.edit().putString("lang", lang).apply();
    }

    // ---------- professor: class rules ----------
    public long courseId() {
        return prefs.getLong("course_id", 1);
    }

    public void setCourseId(long id) {
        prefs.edit().putLong("course_id", id).apply();
    }

    public int lateAfter() {
        return prefs.getInt("late_after", 10);
    }

    public void setLateAfter(int min) {
        prefs.edit().putInt("late_after", min).apply();
    }

    public int focusLimit() {
        return prefs.getInt("focus_limit", 5);
    }

    public void setFocusLimit(int min) {
        prefs.edit().putInt("focus_limit", min).apply();
    }

    // smart chair grace period in seconds (away longer = 1 warning), set with a SeekBar
    public int graceSec() {
        return prefs.getInt("grace_sec", 180);
    }

    public void setGraceSec(int sec) {
        prefs.edit().putInt("grace_sec", sec).apply();
    }

    public boolean classRunning() {
        return prefs.getBoolean("class_running", false);
    }

    public void setClassRunning(boolean running) {
        prefs.edit().putBoolean("class_running", running).apply();
        if (running) prefs.edit().putLong("class_started_at", System.currentTimeMillis()).apply();
    }

    // minutes since the professor pressed Start class (used for "late")
    public int minutesSinceClassStart() {
        long start = prefs.getLong("class_started_at", 0);
        return start == 0 ? 0 : (int) ((System.currentTimeMillis() - start) / 60000);
    }

    // ---------- student: focus mode ----------
    public long focusStart() {
        return prefs.getLong("focus_start", 0);
    }

    public void setFocusStart(long time) {
        prefs.edit().putLong("focus_start", time).apply();
    }

    public long leftAt() {
        return prefs.getLong("left_at", 0);
    }

    public void setLeftAt(long time) {
        prefs.edit().putLong("left_at", time).apply();
    }

    public int awaySec() {
        return prefs.getInt("away_sec", 0);
    }

    public int pickups() {
        return prefs.getInt("pickups", 0);
    }

    public void saveFocus(int awaySec, int pickups) {
        prefs.edit().putInt("away_sec", awaySec).putInt("pickups", pickups).apply();
    }

    // the day focus mode was ended (End button or the professor ended the class): it does not restart that day
    public String focusEndedDay() {
        return prefs.getString("focus_ended_day", "");
    }

    public void setFocusEndedDay(String day) {
        prefs.edit().putString("focus_ended_day", day).apply();
    }

    public void resetFocus() {
        prefs.edit().remove("focus_start").remove("left_at").remove("away_sec").remove("pickups")
                .remove("break_until").apply();
    }

    public long breakUntil() {
        return prefs.getLong("break_until", 0);
    }

    public void setBreakUntil(long time) {
        prefs.edit().putLong("break_until", time).apply();
    }

    public boolean onBreak() {
        return System.currentTimeMillis() < breakUntil();
    }

    // ---------- student: settings (Profile screen) ----------
    // which seat the smart chair stands at (the prototype chair is B4)
    public String chairSeat() {
        return prefs.getString("chair_seat", "B4");
    }

    public void setChairSeat(String seat) {
        prefs.edit().putString("chair_seat", seat).apply();
    }

    // last card the chair read that belongs to nobody yet (so it can be given to a student)
    public String unknownCard() {
        return prefs.getString("unknown_card", null);
    }

    public void setUnknownCard(String uid) {
        prefs.edit().putString("unknown_card", uid).apply();
    }

    public boolean getSetting(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    public void setSetting(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    public String contactName() {
        return prefs.getString("contact_name", null);
    }

    public void setContactName(String name) {
        prefs.edit().putString("contact_name", name).apply();
    }

    public String lastWarnDay() {
        return prefs.getString("last_warn_day", "");
    }

    public void setLastWarnDay(String day) {
        prefs.edit().putString("last_warn_day", day).apply();
    }

    // setting keys
    public static final String WARN_BEFORE = "warn_before";
    public static final String REMIND_FOCUS = "remind_focus";
    public static final String WEEKLY_REPORT = "weekly_report";
    public static final String DND_IN_CLASS = "dnd_in_class";
    public static final String PICKUP_DETECTION = "pickup_detection";
}
