package com.attendx.app.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Excuse;
import com.attendx.app.data.Repo;

/** Small helpers shared by many screens. */
public class Ui {

    public static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    // "Rawan Hijazi" -> "RH"
    public static String initials(String name) {
        if (name == null || name.isEmpty()) return "";
        String[] p = name.trim().split(" ");
        String s = p[0].substring(0, 1);
        if (p.length > 1) s += p[1].substring(0, 1);
        return s.toUpperCase();
    }

    // colour a chip TextView: "cyan", "green", "amber", "red", "neutral"
    public static void chip(TextView chip, String tone) {
        int bg, ink;
        switch (tone) {
            case "green":
                bg = R.drawable.bg_chip_green;
                ink = R.color.green_ink;
                break;
            case "amber":
                bg = R.drawable.bg_chip_amber;
                ink = R.color.amber_ink;
                break;
            case "red":
                bg = R.drawable.bg_chip_red;
                ink = R.color.danger_ink;
                break;
            case "neutral":
                bg = R.drawable.bg_chip_neutral;
                ink = R.color.text_muted;
                break;
            default:
                bg = R.drawable.bg_chip_cyan;
                ink = R.color.cyan_ink;
        }
        chip.setBackgroundResource(bg);
        chip.setTextColor(ContextCompat.getColor(chip.getContext(), ink));
    }

    // chip colour for a check-in status
    public static String toneFor(String status) {
        if (CheckIn.LATE.equals(status)) return "amber";
        if (CheckIn.LOW.equals(status)) return "red";
        if (CheckIn.ABSENT.equals(status)) return "neutral";
        if (CheckIn.EXCUSED.equals(status)) return "cyan";
        return "green";
    }

    // text for a check-in status ("On time", "Late 9 min", "Distracted" ...)
    public static String statusLabel(Context c, CheckIn k) {
        if (CheckIn.LATE.equals(k.status)) return c.getString(R.string.status_late_fmt, k.lateMinutes);
        if (CheckIn.LOW.equals(k.status)) return c.getString(R.string.status_low);
        if (CheckIn.ABSENT.equals(k.status)) return c.getString(R.string.status_absent);
        if (CheckIn.EXCUSED.equals(k.status)) return c.getString(R.string.status_excused);
        return c.getString(R.string.status_ontime);
    }

    // extra feature: text + colour for the absence warning level
    public static String warningLabel(Context c, int level) {
        switch (level) {
            case Repo.LEVEL_FIRST:
                return c.getString(R.string.warn_first);
            case Repo.LEVEL_SECOND:
                return c.getString(R.string.warn_second);
            case Repo.LEVEL_WITHDRAW:
                return c.getString(R.string.warn_withdraw);
            default:
                return c.getString(R.string.warn_ok);
        }
    }

    public static String warningTone(int level) {
        if (level == Repo.LEVEL_FIRST) return "amber";
        if (level >= Repo.LEVEL_SECOND) return "red";
        return "green";
    }

    // text + colour for an excuse status
    public static String excuseLabel(Context c, String status) {
        if (Excuse.ACCEPTED.equals(status)) return c.getString(R.string.excuse_accepted);
        if (Excuse.REJECTED.equals(status)) return c.getString(R.string.excuse_rejected);
        return c.getString(R.string.excuse_pending);
    }

    public static String excuseTone(String status) {
        if (Excuse.ACCEPTED.equals(status)) return "green";
        if (Excuse.REJECTED.equals(status)) return "red";
        return "amber";
    }

    // seat box for the live seat map (built in code = dynamic UI)
    public static GradientDrawable seatBox(Context c, String status) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(c, 12));
        int fill, stroke;
        if (status == null) {
            fill = android.R.color.transparent;
            stroke = R.color.border_strong;
            d.setStroke(dp(c, 1), ContextCompat.getColor(c, stroke), dp(c, 4), dp(c, 4)); // dashed = empty
            d.setColor(ContextCompat.getColor(c, fill));
            return d;
        } else if (CheckIn.LATE.equals(status)) {
            fill = R.color.amber_soft;
            stroke = R.color.amber;
        } else if (CheckIn.LOW.equals(status)) {
            fill = R.color.danger_soft;
            stroke = R.color.danger;
        } else {
            fill = R.color.cyan_deep;
            stroke = R.color.cyan;
        }
        d.setColor(ContextCompat.getColor(c, fill));
        d.setStroke(dp(c, 1), ContextCompat.getColor(c, stroke));
        return d;
    }

    // 72 -> "1h 12m", 45 -> "45m"
    public static String minutesText(int minutes) {
        if (minutes < 60) return minutes + "m";
        return (minutes / 60) + "h " + String.format(java.util.Locale.US, "%02dm", minutes % 60);
    }

    // 125 -> "2:05"
    public static String clock(int seconds) {
        return (seconds / 60) + ":" + String.format(java.util.Locale.US, "%02d", seconds % 60);
    }

    // "Lina Saeed" -> "Lina S."
    public static String shortName(String name) {
        if (name == null) return "";
        String[] p = name.trim().split(" ");
        return p.length > 1 ? p[0] + " " + p[p.length - 1].charAt(0) + "." : name;
    }

    // "2026-11-10" -> "Mon 10 Nov" (in the phone's language)
    public static String dayLabel(String day) {
        try {
            java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(day);
            return new java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(d);
        } catch (Exception e) {
            return day;
        }
    }

    // 3.0 -> "3", 4.5 -> "4.5"
    public static String hours(double h) {
        return h == Math.floor(h) ? String.valueOf((int) h) : String.format(java.util.Locale.US, "%.1f", h);
    }
}
