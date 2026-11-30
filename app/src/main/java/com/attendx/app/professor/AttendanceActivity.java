package com.attendx.app.professor;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.attendx.app.R;
import com.attendx.app.data.Course;
import com.attendx.app.data.Repo;
import com.attendx.app.ui.Refreshable;

/**
 * Activity 5 · Attendance (lecture: Fragments / multi-pane apps).
 * Two fragments: the list and the student detail.
 *  - Portrait: the detail replaces the list (added to the back stack, so Back returns).
 *  - Landscape (layout-land): both are shown side by side.
 */
public class AttendanceActivity extends AppCompatActivity
        implements AttendanceFragment.Listener, StudentDetailFragment.Listener {

    public static final String EXTRA_COURSE = "course_id";
    public static final String EXTRA_STUDENT = "student_id";

    private boolean twoPane;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendance);
        twoPane = getResources().getBoolean(R.bool.two_pane); // values-land says true

        // data from the intent extras
        Course course = new Repo(this).getCourse(getIntent().getLongExtra(EXTRA_COURSE, 1));
        ((TextView) findViewById(R.id.tvAttTitle)).setText(getString(R.string.attendance_of_fmt, course.name));
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            fm.beginTransaction().add(R.id.listContainer, new AttendanceFragment()).commit();
            // opened from the seat map with a student: show them straight away
            String student = getIntent().getStringExtra(EXTRA_STUDENT);
            if (student != null) showStudent(student);
            return;
        }

        // after rotation: move the detail fragment to the right place
        Fragment inList = fm.findFragmentById(R.id.listContainer);
        Fragment inDetail = fm.findFragmentById(R.id.detailContainer);
        if (twoPane && inList instanceof StudentDetailFragment) {
            String id = ((StudentDetailFragment) inList).getStudentId();
            fm.popBackStack(); // the list comes back on the left
            showStudent(id);   // and the student goes on the right
        } else if (!twoPane && inDetail instanceof StudentDetailFragment) {
            String id = ((StudentDetailFragment) inDetail).getStudentId();
            fm.beginTransaction().remove(inDetail).commit();
            showStudent(id);
        }
    }

    // from AttendanceFragment.Listener
    @Override
    public void onStudentSelected(String studentId) {
        showStudent(studentId);
    }

    private void showStudent(String studentId) {
        StudentDetailFragment detail = StudentDetailFragment.newInstance(studentId);
        if (twoPane) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.detailContainer, detail)
                    .commit();
        } else {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.listContainer, detail)
                    .addToBackStack("detail")
                    .commit();
        }
    }

    // from StudentDetailFragment.Listener: an excuse was accepted or a record deleted
    @Override
    public void onRecordChanged() {
        Fragment list = getSupportFragmentManager().findFragmentById(R.id.listContainer);
        if (list instanceof Refreshable) ((Refreshable) list).refresh();
    }
}
