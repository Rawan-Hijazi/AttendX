package com.attendx.app.ui;

import com.attendx.app.data.Repo;

import java.util.Locale;

/**
 * Builds the short summary text on the student record (professor side)
 * from the numbers we already have in SQLite, using simple if/else rules.
 */
public class WeeklySummary {

    public static String build(String firstName, int attendancePct, double hoursMissed, int lates,
                               int focusScore, double pickupsPerClass) {
        StringBuilder sb = new StringBuilder();
        if (focusScore >= 85) sb.append(firstName).append(" stays very focused in class");
        else if (focusScore >= 70) sb.append(firstName).append("'s focus is good but drops at times");
        else sb.append(firstName).append(" is often distracted in class");
        sb.append(String.format(Locale.US, ", with about %.1f phone pick-ups per class. ", pickupsPerClass));

        int level = Repo.warningLevel(hoursMissed);
        if (level == Repo.LEVEL_WITHDRAW) sb.append("Absences have reached the withdrawal limit (12 h).");
        else if (level == Repo.LEVEL_SECOND) sb.append("Absences have reached the 2nd warning (9 h).");
        else if (level == Repo.LEVEL_FIRST) sb.append("Absences have reached the 1st warning (6 h).");
        else if (hoursMissed >= 4.5) sb.append("Attendance is close to the 1st warning.");
        else sb.append("Attendance is on track (").append(attendancePct).append("%).");
        if (lates > 1) sb.append(" Arrived late ").append(lates).append(" times.");
        return sb.toString();
    }
}
