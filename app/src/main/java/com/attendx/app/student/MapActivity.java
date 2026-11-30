package com.attendx.app.student;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.attendx.app.R;
import com.attendx.app.data.Course;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Room;
import com.attendx.app.ui.Ui;

import java.util.Locale;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

/**
 * Activity 6 · Campus map (lecture: Location-Based Services / Map Apps).
 * OpenStreetMap through osmdroid (same as the Map lab, no API key) shows every building;
 * LocationManager gives the walking distance; implicit intents open navigation or share.
 */
public class MapActivity extends AppCompatActivity implements LocationListener {

    public static final String EXTRA_COURSE = "course_id";
    private static final int REQ_LOCATION = 10;

    private MapView map;
    private MyLocationNewOverlay myLocation;
    private Course course;
    private Room room;
    private LocationManager locationManager;
    private TextView tvWalk, tvOnCampus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // osmdroid needs a user agent before the map is created
        Configuration.getInstance().setUserAgentValue(getPackageName());
        setContentView(R.layout.activity_map);

        Repo repo = new Repo(this);
        course = repo.getCourse(getIntent().getLongExtra(EXTRA_COURSE, 1)); // extra from Home
        room = repo.getRoom(course.room);

        tvWalk = findViewById(R.id.tvWalk);
        tvOnCampus = findViewById(R.id.tvOnCampus);
        ((TextView) findViewById(R.id.tvMapCourse)).setText(course.name);
        ((TextView) findViewById(R.id.tvMapRoom)).setText(getString(R.string.room_starts, room.building, room.name, course.startTime));

        // the map
        map = findViewById(R.id.map);
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        GeoPoint building = new GeoPoint(room.lat, room.lng);
        map.getController().setZoom(17.5);
        map.getController().setCenter(building);

        // one marker per building, the class's room is opened
        for (Room r : repo.rooms()) {
            Marker m = new Marker(map);
            m.setPosition(new GeoPoint(r.lat, r.lng));
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            m.setTitle(r.name);
            m.setSnippet(getString(R.string.building_fmt, r.building));
            map.getOverlays().add(m);
            if (r.name.equals(room.name)) {
                m.setSnippet(course.name);
                m.showInfoWindow();
            }
        }

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnNavigate).setOnClickListener(v -> navigate());
        findViewById(R.id.btnShareLoc).setOnClickListener(v -> share());
        findViewById(R.id.fabMyLocation).setOnClickListener(v -> zoomToMe());

        // runtime permission for the location
        if (hasLocation()) {
            showMyLocation();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        }
    }

    private boolean hasLocation() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    // blue "me" dot on the map
    private void showMyLocation() {
        if (myLocation != null) return;
        myLocation = new MyLocationNewOverlay(new GpsMyLocationProvider(this), map);
        myLocation.enableMyLocation();
        map.getOverlays().add(myLocation);
    }

    private void zoomToMe() {
        if (myLocation == null || myLocation.getMyLocation() == null) {
            Toast.makeText(this, R.string.location_needed, Toast.LENGTH_SHORT).show();
            return;
        }
        map.getController().animateTo(myLocation.getMyLocation());
    }

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        if (myLocation != null) myLocation.enableMyLocation();
        startLocation();
    }

    @Override
    protected void onPause() {
        super.onPause();
        map.onPause();
        if (myLocation != null) myLocation.disableMyLocation();
        locationManager.removeUpdates(this); // save battery
    }

    private void startLocation() {
        if (!hasLocation()) return;
        try {
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last == null) last = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (last != null) onLocationChanged(last);
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000, 5, this);
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000, 5, this);
            }
        } catch (SecurityException e) {
            Log.d("AttendX", "No location permission");
        }
    }

    // ---------- LocationListener ----------
    @Override
    public void onLocationChanged(@NonNull Location location) {
        float[] result = new float[1];
        Location.distanceBetween(location.getLatitude(), location.getLongitude(), room.lat, room.lng, result);
        int meters = Math.round(result[0]);
        int minutes = Math.max(1, Math.round(meters / 80f)); // about 80 m per minute walking
        if (meters < 3000) {
            tvWalk.setText(getString(R.string.walk_chip, minutes, meters));
        } else {
            // far away (e.g. the emulator's default location): show kilometres
            tvWalk.setText(getString(R.string.km_away_fmt, String.format(Locale.US, "%,d", meters / 1000)));
        }
        boolean onCampus = meters < 1500;
        tvOnCampus.setText(onCampus ? R.string.on_campus : R.string.off_campus);
        Ui.chip(tvOnCampus, onCampus ? "green" : "neutral");
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) return;
        if (hasLocation()) {
            showMyLocation();
            startLocation();
        } else {
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_SHORT).show();
        }
    }

    // implicit intent: walking directions in a maps app (geo: as a fallback)
    private void navigate() {
        Intent nav = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + room.lat + "," + room.lng + "&mode=w"));
        nav.setPackage("com.google.android.apps.maps");
        try {
            startActivity(nav);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + room.lat + "," + room.lng + "?q=" + room.lat + "," + room.lng)));
            } catch (ActivityNotFoundException e2) {
                Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show();
            }
        }
    }

    // implicit intent: share the location as text
    private void share() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, getString(R.string.share_location_text, room.name,
                "https://www.openstreetmap.org/?mlat=" + room.lat + "&mlon=" + room.lng + "#map=18/" + room.lat + "/" + room.lng));
        startActivity(Intent.createChooser(send, getString(R.string.share)));
    }
}
