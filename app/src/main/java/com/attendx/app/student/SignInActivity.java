package com.attendx.app.student;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;

import com.attendx.app.R;
import com.attendx.app.data.DbHelper;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.data.User;
import com.attendx.app.databinding.ScreenSignInBinding;
import com.attendx.app.professor.ProfessorActivity;
import com.attendx.app.ui.Notify;
import com.attendx.app.ui.Ui;

/**
 * Activity 1 · Sign in (launcher).
 * Holds two screens: Welcome (video + permissions) and Sign in (form).
 * We show one and hide the other with setVisibility.
 */
public class SignInActivity extends AppCompatActivity {

    private static final String TAG = "AttendX";
    private static final int REQ_NOTIF = 1;
    private static final int REQ_CAMERA = 2;
    private static final int REQ_LOCATION = 3;

    private Session session;
    private Repo repo;

    // the two screens
    private View welcomeScreen;
    private ScreenSignInBinding b; // sign in form (View Binding)

    // welcome views
    private VideoView video;
    private ImageView btnPlay;
    private TextView tvNotif, tvDnd, tvCamera, tvLocation;

    // Back on the sign in screen goes back to welcome
    private OnBackPressedCallback backToWelcome;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sign_in);
        session = new Session(this);
        repo = new Repo(this);

        // already signed in with "Remember me" -> go straight in
        if (session.isLoggedIn() && session.remember()) {
            boolean exists = session.role().equals("professor")
                    ? repo.getProfessor(session.userId()) != null
                    : repo.getStudent(session.userId()) != null;
            if (exists) {
                openHome(session.role());
                return;
            }
            session.logout(); // the saved account is not in the database any more
        }

        welcomeScreen = findViewById(R.id.welcomeScreen);
        b = ScreenSignInBinding.bind(findViewById(R.id.signInScreen));

        setUpWelcome();
        setUpSignIn();

        backToWelcome = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                showWelcome();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backToWelcome);

        // first launch -> welcome, later -> sign in
        boolean cameFromWelcome = savedInstanceState != null && savedInstanceState.getBoolean("fromWelcome");
        if (session.seenWelcome()) {
            showSignIn(false);
            backToWelcome.setEnabled(cameFromWelcome);
        } else {
            showWelcome();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (backToWelcome != null) out.putBoolean("fromWelcome", backToWelcome.isEnabled());
    }

    // ---------- switch screens ----------

    private void showWelcome() {
        welcomeScreen.setVisibility(View.VISIBLE);
        b.getRoot().setVisibility(View.GONE);
        backToWelcome.setEnabled(false); // Back now closes the app
        refreshPermissions();
    }

    private void showSignIn(boolean fade) {
        session.setSeenWelcome();
        if (video.isPlaying()) video.pause();
        welcomeScreen.setVisibility(View.GONE);
        b.getRoot().setVisibility(View.VISIBLE);
        if (fade) {
            b.getRoot().setAlpha(0f);
            b.getRoot().animate().alpha(1f).setDuration(250); // small fade-in
            backToWelcome.setEnabled(true);
        }
    }

    // ---------- screen 1: welcome ----------

    private void setUpWelcome() {
        video = findViewById(R.id.videoIntro);
        btnPlay = findViewById(R.id.btnPlay);
        tvNotif = findViewById(R.id.tvPermNotif);
        tvDnd = findViewById(R.id.tvPermDnd);
        tvCamera = findViewById(R.id.tvPermCamera);
        tvLocation = findViewById(R.id.tvPermLocation);

        // the 3 steps reuse one included layout
        setStep(R.id.step1, "1", R.string.step1_title, R.string.step1_sub);
        setStep(R.id.step2, "2", R.string.step2_title, R.string.step2_sub);
        setStep(R.id.step3, "3", R.string.step3_title, R.string.step3_sub);

        // intro video from res/raw
        video.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.intro));
        MediaController controller = new MediaController(this);
        controller.setAnchorView(video);
        video.setMediaController(controller);
        video.setOnCompletionListener(mp -> btnPlay.setVisibility(View.VISIBLE));
        btnPlay.setOnClickListener(x -> {
            btnPlay.setVisibility(View.GONE);
            video.start();
        });

        // runtime permissions (the result is shown again in onResume)
        findViewById(R.id.rowNotif).setOnClickListener(x -> {
            if (Build.VERSION.SDK_INT >= 33) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            }
        });
        // Do Not Disturb access is turned on in the system settings (implicit intent)
        findViewById(R.id.rowDnd).setOnClickListener(x ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
        findViewById(R.id.rowCamera).setOnClickListener(x ->
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_CAMERA));
        findViewById(R.id.rowLocation).setOnClickListener(x ->
                ActivityCompat.requestPermissions(this, new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION));

        // go to the sign in screen
        findViewById(R.id.btnClose).setOnClickListener(x -> showSignIn(true));
        findViewById(R.id.btnContinue).setOnClickListener(x -> showSignIn(true));
    }

    private void setStep(int includeId, String number, int title, int sub) {
        View step = findViewById(includeId);
        ((TextView) step.findViewById(R.id.tvStepNumber)).setText(number);
        ((TextView) step.findViewById(R.id.tvStepTitle)).setText(title);
        ((TextView) step.findViewById(R.id.tvStepSub)).setText(sub);
    }

    private void refreshPermissions() {
        setChip(tvNotif, Notify.canNotify(this));
        setChip(tvDnd, Notify.hasDndAccess(this));
        setChip(tvCamera, granted(Manifest.permission.CAMERA) && granted(Manifest.permission.RECORD_AUDIO));
        setChip(tvLocation, granted(Manifest.permission.ACCESS_FINE_LOCATION)
                || granted(Manifest.permission.ACCESS_COARSE_LOCATION));
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void setChip(TextView chip, boolean allowed) {
        chip.setText(allowed ? R.string.status_allowed : R.string.status_needed);
        Ui.chip(chip, allowed ? "green" : "amber");
    }

    // ---------- screen 2: sign in ----------

    private void setUpSignIn() {
        // RadioGroup: change the ID label for professors
        b.rgRole.setOnCheckedChangeListener((group, checkedId) -> {
            boolean prof = checkedId == R.id.rbProfessor;
            b.tvIdLabel.setText(prof ? R.string.staff_id : R.string.student_id);
            b.etId.setHint(prof ? R.string.staff_id_hint : R.string.student_id_hint);
        });

        b.btnSignIn.setOnClickListener(v -> signIn());

        // demo accounts from the seeded database: fill the form, the user still presses Sign in
        b.tvDemoStudent.setOnClickListener(v -> fillDemo(false));
        b.tvDemoProfessor.setOnClickListener(v -> fillDemo(true));
        b.tvRegister.setOnClickListener(v ->
                Toast.makeText(this, R.string.register_hint, Toast.LENGTH_LONG).show());

        // EN <-> Arabic (Android recreates the activity in the new language)
        b.btnLanguage.setOnClickListener(v -> {
            String next = session.lang().equals("ar") ? "en" : "ar";
            session.setLang(next);
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next));
        });
    }

    private void fillDemo(boolean professor) {
        b.rgRole.check(professor ? R.id.rbProfessor : R.id.rbStudent);
        b.etId.setText(professor ? DbHelper.DEMO_PROFESSOR : DbHelper.DEMO_STUDENT);
        b.etPassword.setText("password");
        b.etId.setError(null);
        b.etPassword.setError(null);
    }

    private void signIn() {
        String id = b.etId.getText().toString().trim();
        String password = b.etPassword.getText().toString();

        // validation: show the error on the field itself
        if (id.isEmpty()) {
            b.etId.setError(getString(R.string.enter_id));
            b.etId.requestFocus();
            return;
        }
        if (!id.matches("[A-Za-z]?[0-9]{4,8}")) {
            b.etId.setError(getString(R.string.id_format));
            b.etId.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            b.etPassword.setError(getString(R.string.enter_password));
            b.etPassword.requestFocus();
            return;
        }

        String role = b.rbProfessor.isChecked() ? "professor" : "student";
        User user = repo.login(id, password, role);
        if (user == null) {
            b.etPassword.setError(getString(R.string.wrong_login));
            Log.d(TAG, "Wrong login for " + id);
            return;
        }

        session.login(user.getId(), role, b.cbRemember.isChecked());
        Log.d(TAG, "Signed in " + id + " as " + role);
        Toast.makeText(this, getString(R.string.welcome_toast, user.getFirstName()), Toast.LENGTH_SHORT).show();
        openHome(role);
    }

    // explicit intent to the next activity
    public void openHome(String role) {
        Intent intent;
        if (role.equals("professor")) {
            intent = new Intent(this, ProfessorActivity.class);
        } else {
            intent = new Intent(this, StudentActivity.class);
        }
        intent.putExtra(StudentActivity.EXTRA_USER_ID, session.userId());
        startActivity(intent);
        finish(); // Back from Home should not return to Sign in
    }

    // ---------- lifecycle ----------

    @Override
    protected void onResume() {
        super.onResume();
        if (tvNotif != null) refreshPermissions(); // back from a permission dialog or the settings
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (video != null && video.isPlaying()) video.pause();
    }
}
