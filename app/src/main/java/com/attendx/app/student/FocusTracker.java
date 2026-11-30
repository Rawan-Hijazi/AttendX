package com.attendx.app.student;

import android.content.Context;
import android.util.Log;

import com.attendx.app.R;
import com.attendx.app.bluetooth.ClassClient;

import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Notify;

/**
 * Focus mode without hardware (replaces the smart chair's phone holder).
 * From the moment of check-in, leaving the app = "away from class":
 *   onLeave()  (StudentActivity.onStop)  remembers when the student left
 *   onReturn() (StudentActivity.onStart) adds the time away to today's record
 * The professor's grace period (Class tab › "Grace period") is the TOTAL time a student may be away
 * in one class. One short trip is fine; once the total is longer, the record becomes Distracted.
 */
public class FocusTracker {

    private static final String TAG = "AttendX";

    /** What happened while the student was away. */
    public static class Result {
        public int awaySec;        // this time
        public int totalAwaySec;   // the whole class
        public int graceSec;       // the professor's limit
        public boolean distracted; // total is over the limit
        public boolean justBecameDistracted;
    }

    // is focus mode running? (checked in today, focus started, not on a break)
    private static boolean active(Session s, CheckIn today) {
        return today != null && s.focusStart() > 0 && !s.onBreak();
    }

    // set just before opening one of our own screens (Excuse, Map), so that is not counted as "away"
    private static boolean openingOwnScreen;

    public static void openingOwnScreen() {
        openingOwnScreen = true;
    }

    public static void onLeave(Context c) {
        if (openingOwnScreen) {
            openingOwnScreen = false;
            return;
        }
        Session s = new Session(c);
        CheckIn today = new Repo(c).todayCheckIn(s.userId());
        if (active(s, today) && s.leftAt() == 0) {
            s.setLeftAt(System.currentTimeMillis());
            Log.d(TAG, "Left the app during class");
        }
    }

    // null = nothing to report (not in focus mode, or away for only a second)
    public static Result onReturn(Context c) {
        Session s = new Session(c);
        Repo repo = new Repo(c);
        long left = s.leftAt();
        if (left == 0) return null;
        s.setLeftAt(0);
        CheckIn today = repo.todayCheckIn(s.userId());
        if (today == null || s.focusStart() == 0) return null;

        int gone = (int) Math.min((System.currentTimeMillis() - left) / 1000, 3 * 60 * 60);
        if (gone < 2) return null;

        Result r = new Result();
        r.graceSec = s.focusLimit() * 60;
        boolean wasDistracted = s.awaySec() > r.graceSec;
        r.awaySec = gone;
        r.totalAwaySec = s.awaySec() + gone;
        int timesAway = s.pickups() + 1;
        r.distracted = r.totalAwaySec > r.graceSec;
        r.justBecameDistracted = r.distracted && !wasDistracted;

        s.saveFocus(r.totalAwaySec, timesAway);
        repo.updateFocus(today.id, r.totalAwaySec, timesAway, r.distracted);
        report(r.totalAwaySec, timesAway, r.distracted); // tell the professor's phone
        Log.d(TAG, "Back after " + gone + " s, total away " + r.totalAwaySec + " s of " + r.graceSec + " s");
        return r;
    }

    // live update to the professor's phone over Bluetooth: "AWAY;seconds;times;1 = Distracted"
    public static void report(int awaySec, int times, boolean distracted) {
        ClassClient.sendLive("AWAY;" + awaySec + ";" + times + ";" + (distracted ? 1 : 0));
    }

    // seconds of grace left in this class (0 = used up)
    public static int graceLeft(Context c) {
        Session s = new Session(c);
        return Math.max(0, s.focusLimit() * 60 - s.awaySec());
    }

    // ---------------- the end of focus mode ----------------

    public static final int CLASS_MIN = 75; // one class

    // save today's focus and stop (End button, or the professor ended the class)
    public static void endFocus(Context c) {
        Session s = new Session(c);
        Repo repo = new Repo(c);
        if (s.leftAt() > 0) onReturn(c); // still away: count the time away until now
        CheckIn today = repo.todayCheckIn(s.userId());
        if (today == null || s.focusStart() == 0) return;
        int minutes = (int) ((System.currentTimeMillis() - s.focusStart()) / 60000);
        repo.saveFocusSession(s.userId(), Math.min(minutes, CLASS_MIN), s.awaySec(), s.pickups());
        Notify.setDnd(c, false);
        s.resetFocus();
        s.setFocusEndedDay(Repo.dayString(0)); // do not restart today
        Log.d(TAG, "Focus ended after " + minutes + " min");
    }

    // the professor's phone sent "END" over Bluetooth
    public static void classEnded(Context c) {
        if (new Session(c).focusStart() == 0) return; // focus already over
        endFocus(c);
        Notify.createChannel(c);
        Notify.show(c, 3, c.getString(R.string.class_ended_title), c.getString(R.string.class_ended_text));
        StudentActivity.onClassEnded(); // update the screen if the app is open
    }
}
