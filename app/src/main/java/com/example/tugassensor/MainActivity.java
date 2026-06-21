package com.example.tugassensor;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements SensorEventListener, LocationListener {

    private static final int REQUEST_IMAGE_CAPTURE = 1;
    private static final int REQUEST_CAMERA_PERMISSION = 100;
    private static final int REQUEST_LOCATION_PERMISSION = 101;

    private static final long LOCATION_MIN_TIME_MS = 5000;
    private static final float LOCATION_MIN_DISTANCE_M = 1f;

    private ImageView imageViewPhoto;
    private TextView textPhotoPlaceholder;
    private Button btnTakePhoto;

    private TextView textLatitude;
    private TextView textLongitude;
    private TextView textGpsStatus;

    private TextView textSensorName;
    private TextView textSensorValue1;
    private TextView textSensorValue2;
    private TextView textSensorStatus;

    private LocationManager locationManager;
    private SensorManager sensorManager;

    private String currentPhotoPath;
    private Sensor activeSensor;
    private int activeSensorType;
    private boolean locationPermissionGranted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);

        setupCameraButton();
        setupEnvironmentSensor();
        requestLocationPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        startLocationUpdates();
        registerSensorListener();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopLocationUpdates();
        unregisterSensorListener();
    }

    private void initViews() {
        imageViewPhoto = findViewById(R.id.imageViewPhoto);
        imageViewPhoto.setClipToOutline(true);
        textPhotoPlaceholder = findViewById(R.id.textPhotoPlaceholder);
        btnTakePhoto = findViewById(R.id.btnTakePhoto);

        textLatitude = findViewById(R.id.textLatitude);
        textLongitude = findViewById(R.id.textLongitude);
        textGpsStatus = findViewById(R.id.textGpsStatus);

        textSensorName = findViewById(R.id.textSensorName);
        textSensorValue1 = findViewById(R.id.textSensorValue1);
        textSensorValue2 = findViewById(R.id.textSensorValue2);
        textSensorStatus = findViewById(R.id.textSensorStatus);
    }

    private void setupCameraButton() {
        btnTakePhoto.setOnClickListener(v -> {
            if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    launchCamera();
                } else {
                    ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA_PERMISSION);
                }
            } else {
                Toast.makeText(this, "Perangkat tidak memiliki kamera", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void launchCamera() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        try {
            File photoFile = createImageFile();
            Uri photoUri = FileProvider.getUriForFile(this, getApplicationContext().getPackageName() + ".fileprovider", photoFile);
            takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
        } catch (IOException e) {
            currentPhotoPath = null;
        }

        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            startActivityForResult(takePictureIntent, REQUEST_IMAGE_CAPTURE);
        } else {
            try {
                startActivityForResult(takePictureIntent, REQUEST_IMAGE_CAPTURE);
            } catch (Exception e) {
                Toast.makeText(this, "Tidak dapat membuka kamera", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private File createImageFile() throws IOException {
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String imageFileName = "PHOTO_" + timeStamp + "_";
        File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        File image = File.createTempFile(imageFileName, ".jpg", storageDir);
        currentPhotoPath = image.getAbsolutePath();
        return image;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMAGE_CAPTURE && resultCode == RESULT_OK) {
            if (currentPhotoPath != null) {
                displayFullResPhoto();
            } else if (data != null && data.getExtras() != null) {
                Bitmap thumbnail = (Bitmap) data.getExtras().get("data");
                if (thumbnail != null) {
                    imageViewPhoto.setImageBitmap(thumbnail);
                    textPhotoPlaceholder.setVisibility(View.GONE);
                }
            }
        }
    }

    private void displayFullResPhoto() {
        int targetW = imageViewPhoto.getWidth();
        int targetH = imageViewPhoto.getHeight();

        if (targetW == 0 || targetH == 0) {
            targetW = 800;
            targetH = 600;
        }

        BitmapFactory.Options bmOptions = new BitmapFactory.Options();
        bmOptions.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(currentPhotoPath, bmOptions);
        int photoW = bmOptions.outWidth;
        int photoH = bmOptions.outHeight;

        int scaleFactor = Math.max(1, Math.min(photoW / targetW, photoH / targetH));

        bmOptions.inJustDecodeBounds = false;
        bmOptions.inSampleSize = scaleFactor;
        Bitmap bitmap = BitmapFactory.decodeFile(currentPhotoPath, bmOptions);

        if (bitmap != null) {
            imageViewPhoto.setImageBitmap(bitmap);
            textPhotoPlaceholder.setVisibility(View.GONE);
        }
    }

    private void requestLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQUEST_LOCATION_PERMISSION);
        } else {
            locationPermissionGranted = true;
        }
    }

    private void startLocationUpdates() {
        if (!locationPermissionGranted) return;
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;

        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, LOCATION_MIN_TIME_MS, LOCATION_MIN_DISTANCE_M, this);
        } catch (Exception e) {}

        try {
            locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, LOCATION_MIN_TIME_MS, LOCATION_MIN_DISTANCE_M, this);
        } catch (Exception e) {}

        showLastKnownLocation();
        textGpsStatus.setText("Mencari lokasi…");
    }

    private void stopLocationUpdates() {
        locationManager.removeUpdates(this);
    }

    private void showLastKnownLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        Location lastKnown = null;
        try { lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER); } catch (Exception e) {}
        if (lastKnown == null) {
            try { lastKnown = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER); } catch (Exception e) {}
        }
        if (lastKnown != null) {
            updateLocationUI(lastKnown);
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        updateLocationUI(location);
    }

    private void updateLocationUI(Location location) {
        textLatitude.setText(String.format(Locale.getDefault(), "%.6f", location.getLatitude()));
        textLongitude.setText(String.format(Locale.getDefault(), "%.6f", location.getLongitude()));
        textGpsStatus.setText("Lokasi diperbarui");
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) { }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
        textGpsStatus.setText("Provider " + provider + " aktif");
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
        textGpsStatus.setText("Provider " + provider + " nonaktif");
    }

    private void setupEnvironmentSensor() {
        int[] sensorTypes = {Sensor.TYPE_AMBIENT_TEMPERATURE, Sensor.TYPE_LIGHT, Sensor.TYPE_PRESSURE, Sensor.TYPE_RELATIVE_HUMIDITY};
        String[] sensorNames = {"Ambient Temperature", "Light", "Pressure", "Relative Humidity"};

        for (int i = 0; i < sensorTypes.length; i++) {
            Sensor sensor = sensorManager.getDefaultSensor(sensorTypes[i]);
            if (sensor != null) {
                activeSensor = sensor;
                activeSensorType = sensorTypes[i];
                textSensorName.setText(getString(R.string.sensor_active, sensorNames[i]));
                return;
            }
        }

        activeSensor = null;
        textSensorName.setText("");
        textSensorValue1.setText("—");
        textSensorValue2.setText("");
        textSensorStatus.setVisibility(View.VISIBLE);
        textSensorStatus.setText(R.string.sensor_not_available);
    }

    private void registerSensorListener() {
        if (activeSensor != null) {
            sensorManager.registerListener(this, activeSensor, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    private void unregisterSensorListener() {
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float value = event.values[0];
        switch (activeSensorType) {
            case Sensor.TYPE_AMBIENT_TEMPERATURE:
                textSensorValue1.setText(getString(R.string.sensor_value_celsius, value));
                float fahrenheit = (value * 9f / 5f) + 32f;
                textSensorValue2.setText(getString(R.string.sensor_value_fahrenheit, fahrenheit));
                break;
            case Sensor.TYPE_LIGHT:
                textSensorValue1.setText(getString(R.string.sensor_value_light, value));
                textSensorValue2.setText(getLightDescription(value));
                break;
            case Sensor.TYPE_PRESSURE:
                textSensorValue1.setText(getString(R.string.sensor_value_pressure, value));
                textSensorValue2.setText("≈ " + String.format(Locale.getDefault(), "%.2f atm", value / 1013.25f));
                break;
            case Sensor.TYPE_RELATIVE_HUMIDITY:
                textSensorValue1.setText(getString(R.string.sensor_value_humidity, value));
                textSensorValue2.setText(getHumidityDescription(value));
                break;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private String getLightDescription(float lux) {
        if (lux < 1) return "Gelap total";
        if (lux < 50) return "Cahaya redup";
        if (lux < 500) return "Cahaya ruangan";
        if (lux < 10000) return "Cahaya luar ruangan";
        return "Cahaya terang (sinar matahari)";
    }

    private String getHumidityDescription(float humidity) {
        if (humidity < 30) return "Kering";
        if (humidity < 60) return "Normal";
        return "Lembap";
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        switch (requestCode) {
            case REQUEST_CAMERA_PERMISSION:
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    launchCamera();
                } else {
                    Toast.makeText(this, R.string.permission_camera_denied, Toast.LENGTH_SHORT).show();
                }
                break;
            case REQUEST_LOCATION_PERMISSION:
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    locationPermissionGranted = true;
                    startLocationUpdates();
                } else {
                    locationPermissionGranted = false;
                    textGpsStatus.setText(R.string.gps_no_permission);
                    Toast.makeText(this, R.string.permission_location_denied, Toast.LENGTH_SHORT).show();
                }
                break;
        }
    }
}