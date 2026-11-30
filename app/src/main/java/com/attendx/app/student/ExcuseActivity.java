package com.attendx.app.student;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Course;
import com.attendx.app.data.Professor;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Activity 3 · Absence excuse (lecture: Implicit Intents / Audio, Camera and Images).
 * Opened from Home with an explicit intent (+ course id extra) and sends a result back.
 * Camera intent + FileProvider, image editing (rotate, crop, brighten),
 * MediaRecorder for the voice note and MediaPlayer to play it back.
 */
public class ExcuseActivity extends AppCompatActivity {

    public static final String EXTRA_COURSE = "course_id";

    private static final String TAG = "AttendX";
    private static final int REQ_PHOTO = 22;
    private static final int REQ_CAMERA_PERM = 20;
    private static final int REQ_AUDIO_PERM = 21;

    private Spinner spClass, spReason, spDay;
    private TextView tvNoAbsences;
    private CheckBox cbEmailCopy;
    private Repo repo;
    private List<CheckIn> absences = new ArrayList<>();
    private ImageView ivNote;
    private View llPhotoHint;
    private TextView tvVoice;
    private ImageButton btnRecord, btnPlayVoice;
    private EditText etNote;

    private Bitmap photo;
    private File photoFile;
    private File audioFile;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private boolean recording;
    private long recordStart;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable recordTick = new Runnable() {
        @Override
        public void run() {
            int sec = (int) ((System.currentTimeMillis() - recordStart) / 1000);
            tvVoice.setText(getString(R.string.recording) + " " + Ui.clock(sec));
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_excuse);

        repo = new Repo(this);
        spClass = findViewById(R.id.spClass);
        spReason = findViewById(R.id.spReason);
        spDay = findViewById(R.id.spDay);
        tvNoAbsences = findViewById(R.id.tvNoAbsences);
        cbEmailCopy = findViewById(R.id.cbEmailCopy);
        ivNote = findViewById(R.id.ivNote);
        llPhotoHint = findViewById(R.id.llPhotoHint);
        tvVoice = findViewById(R.id.tvVoice);
        btnRecord = findViewById(R.id.btnRecord);
        btnPlayVoice = findViewById(R.id.btnPlayVoice);
        etNote = findViewById(R.id.etNote);

        // Spinners
        List<Course> courses = repo.allCourses();
        ArrayAdapter<Course> classes = new ArrayAdapter<>(this, R.layout.item_spinner, courses);
        classes.setDropDownViewResource(R.layout.item_spinner_dropdown);
        spClass.setAdapter(classes);
        // the course sent by Home with putExtra()
        long courseId = getIntent().getLongExtra(EXTRA_COURSE, 1);
        for (int i = 0; i < courses.size(); i++) {
            if (courses.get(i).id == courseId) spClass.setSelection(i);
        }
        // when the class changes, show that class's absent days
        spClass.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                loadAbsentDays();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        ArrayAdapter<CharSequence> reasons = ArrayAdapter.createFromResource(this, R.array.excuse_reasons, R.layout.item_spinner);
        reasons.setDropDownViewResource(R.layout.item_spinner_dropdown);
        spReason.setAdapter(reasons);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.frPhoto).setOnClickListener(v -> takePhoto());
        findViewById(R.id.btnRotate).setOnClickListener(v -> rotate());
        findViewById(R.id.btnCrop).setOnClickListener(v -> crop());
        findViewById(R.id.btnBrighten).setOnClickListener(v -> brighten());
        btnRecord.setOnClickListener(v -> {
            if (recording) stopRecording();
            else startRecording();
        });
        btnPlayVoice.setOnClickListener(v -> play());
        findViewById(R.id.btnDeleteVoice).setOnClickListener(v -> deleteVoice());
        findViewById(R.id.btnSend).setOnClickListener(v -> send());

        // after rotation: reload the files we already have
        if (savedInstanceState != null) {
            String p = savedInstanceState.getString("photo");
            String a = savedInstanceState.getString("audio");
            if (p != null) {
                photoFile = new File(p);
                photo = loadScaled(p, 1200);
                showPhoto();
            }
            if (a != null) {
                audioFile = new File(a);
                tvVoice.setText(R.string.voice_message);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (photoFile != null) outState.putString("photo", photoFile.getAbsolutePath());
        if (audioFile != null) outState.putString("audio", audioFile.getAbsolutePath());
    }

    // absent days of the chosen class that have no excuse yet
    private void loadAbsentDays() {
        Course course = (Course) spClass.getSelectedItem();
        absences = repo.absencesToExcuse(new Session(this).userId(), course.id);
        List<String> labels = new ArrayList<>();
        for (CheckIn k : absences) labels.add(Ui.dayLabel(k.day));
        ArrayAdapter<String> days = new ArrayAdapter<>(this, R.layout.item_spinner, labels);
        days.setDropDownViewResource(R.layout.item_spinner_dropdown);
        spDay.setAdapter(days);
        // empty state
        boolean none = absences.isEmpty();
        tvNoAbsences.setVisibility(none ? View.VISIBLE : View.GONE);
        spDay.setVisibility(none ? View.GONE : View.VISIBLE);
        findViewById(R.id.btnSend).setEnabled(!none);
    }

    // ---------------- camera ----------------

    private void takePhoto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
            return;
        }
        File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        photoFile = new File(dir, "note_" + System.currentTimeMillis() + ".jpg");
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        camera.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(camera, REQ_PHOTO);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PHOTO && resultCode == RESULT_OK && photoFile != null) {
            photo = loadScaled(photoFile.getAbsolutePath(), 1200);
            showPhoto();
        }
    }

    // big camera photos are scaled down so they fit in memory
    private Bitmap loadScaled(String path, int maxSize) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int sample = 1;
        while (o.outWidth / sample > maxSize || o.outHeight / sample > maxSize) sample *= 2;
        o.inJustDecodeBounds = false;
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, o);
    }

    private void showPhoto() {
        ivNote.setImageBitmap(photo);
        llPhotoHint.setVisibility(photo == null ? View.VISIBLE : View.GONE);
    }

    // ---------------- image editing ----------------

    private boolean needPhoto() {
        if (photo == null) {
            Toast.makeText(this, R.string.take_photo_first, Toast.LENGTH_SHORT).show();
            return true;
        }
        return false;
    }

    private void rotate() {
        if (needPhoto()) return;
        Matrix m = new Matrix();
        m.postRotate(90);
        photo = Bitmap.createBitmap(photo, 0, 0, photo.getWidth(), photo.getHeight(), m, true);
        showPhoto();
    }

    // square crop from the middle
    private void crop() {
        if (needPhoto()) return;
        int size = Math.min(photo.getWidth(), photo.getHeight());
        photo = Bitmap.createBitmap(photo, (photo.getWidth() - size) / 2, (photo.getHeight() - size) / 2, size, size);
        showPhoto();
    }

    // ColorMatrix: a bit more contrast and light
    private void brighten() {
        if (needPhoto()) return;
        Bitmap out = Bitmap.createBitmap(photo.getWidth(), photo.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint();
        ColorMatrix cm = new ColorMatrix(new float[]{
                1.15f, 0, 0, 0, 20,
                0, 1.15f, 0, 0, 20,
                0, 0, 1.15f, 0, 20,
                0, 0, 0, 1, 0});
        paint.setColorFilter(new ColorMatrixColorFilter(cm));
        canvas.drawBitmap(photo, 0, 0, paint);
        photo = out;
        showPhoto();
    }

    // ---------------- voice note ----------------

    private void startRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO_PERM);
            return;
        }
        stopPlayback();
        audioFile = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "voice_" + System.currentTimeMillis() + ".m4a");
        recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setOutputFile(audioFile.getAbsolutePath());
        try {
            recorder.prepare();
            recorder.start();
            recording = true;
            recordStart = System.currentTimeMillis();
            btnRecord.setImageResource(R.drawable.ic_stop);
            handler.post(recordTick);
            Log.d(TAG, "Recording voice note");
        } catch (IOException e) {
            Log.d(TAG, "Recorder failed: " + e.getMessage());
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRecording() {
        if (recorder == null) return;
        try {
            recorder.stop();
        } catch (RuntimeException e) {
            Log.d(TAG, "Recording too short");
        }
        recorder.release();
        recorder = null;
        recording = false;
        handler.removeCallbacks(recordTick);
        btnRecord.setImageResource(R.drawable.ic_mic);
        int sec = (int) ((System.currentTimeMillis() - recordStart) / 1000);
        tvVoice.setText(getString(R.string.voice_message) + " · " + Ui.clock(sec));
    }

    private void play() {
        if (audioFile == null || !audioFile.exists()) {
            Toast.makeText(this, R.string.tap_to_record, Toast.LENGTH_SHORT).show();
            return;
        }
        if (player != null) {
            stopPlayback();
            return;
        }
        player = new MediaPlayer();
        try {
            player.setDataSource(audioFile.getAbsolutePath());
            player.prepare();
            player.start();
            btnPlayVoice.setImageResource(R.drawable.ic_pause);
            player.setOnCompletionListener(mp -> stopPlayback());
        } catch (IOException e) {
            Log.d(TAG, "Play failed: " + e.getMessage());
            stopPlayback();
        }
    }

    private void stopPlayback() {
        if (player != null) {
            player.release();
            player = null;
        }
        btnPlayVoice.setImageResource(R.drawable.ic_play);
    }

    private void deleteVoice() {
        if (recording) stopRecording();
        stopPlayback();
        if (audioFile != null && audioFile.exists() && !audioFile.delete()) {
            Log.d(TAG, "Could not delete voice note");
        }
        audioFile = null;
        tvVoice.setText(R.string.tap_to_record);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_SHORT).show();
        } else if (requestCode == REQ_CAMERA_PERM) {
            takePhoto();
        } else if (requestCode == REQ_AUDIO_PERM) {
            startRecording();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (recording) stopRecording();
        stopPlayback();
    }

    // ---------------- send ----------------

    private void send() {
        // validation: a day must be chosen and the note needs at least 10 letters
        int dayIndex = spDay.getSelectedItemPosition();
        if (absences.isEmpty() || dayIndex < 0) {
            Toast.makeText(this, R.string.no_absences, Toast.LENGTH_SHORT).show();
            return;
        }
        String note = etNote.getText().toString().trim();
        if (note.length() < 10) {
            etNote.setError(getString(R.string.note_too_short));
            etNote.requestFocus();
            return;
        }

        // save the edited photo (optional)
        String photoPath = null;
        if (photo != null) {
            File out = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "excuse_" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                photo.compress(Bitmap.CompressFormat.JPEG, 85, fos);
                photoPath = out.getAbsolutePath();
            } catch (IOException e) {
                Log.d(TAG, "Could not save photo: " + e.getMessage());
            }
        }

        Course course = (Course) spClass.getSelectedItem();
        CheckIn day = absences.get(dayIndex);
        repo.saveExcuse(new Session(this).userId(), course.id, day.id, day.day, spReason.getSelectedItem().toString(),
                note, photoPath, audioFile != null ? audioFile.getAbsolutePath() : null);
        Log.d(TAG, "Excuse saved for " + course.name + " on " + day.day);

        // implicit intent: open the email app with a copy for the professor
        if (cbEmailCopy.isChecked()) {
            Professor prof = repo.getProfessor(course.professorId);
            Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + (prof != null ? prof.getEmail() : "")));
            mail.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.excuse_mail_subject, course.name, Ui.dayLabel(day.day)));
            mail.putExtra(Intent.EXTRA_TEXT, spReason.getSelectedItem() + "\n\n" + note);
            try {
                startActivity(mail);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show();
            }
        }

        // send the result back to Home
        setResult(RESULT_OK);
        finish();
    }
}
