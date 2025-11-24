package com.example.stopmap.ui.main;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;

import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stopmap.R;
import com.example.stopmap.model.Stop;
import com.example.stopmap.viewmodel.MainViewModel;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.UiSettings;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String TAG_UI     = "UI_MainActivity";
    private static final String TAG_MAP    = "Map_MainActivity";
    private static final String TAG_BOTTOM = "BottomSheet_Main";
    private static final String TAG_PERM   = "Permissions_Main";

    private GoogleMap map;
    private MainViewModel vm;
    private StopsAdapter adapter;
    private ProgressBar progressBar;
    private FusedLocationProviderClient fused;

    private BottomSheetBehavior<View> bottomSheetBehavior;
    private final Map<String, Marker> markerMap = new HashMap<>();


    private final androidx.activity.result.ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    new ActivityResultCallback<Boolean>() {
                        @Override
                        public void onActivityResult(Boolean granted) {
                            if (granted) {
                                Log.i(TAG_PERM, "Location permission granted.");
                                startLocation();
                            } else {
                                Log.w(TAG_PERM, "Location permission denied.");
                                showPermissionDenied();
                            }
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Log.d(TAG_UI, "onCreate()");

        vm = new ViewModelProvider(this).get(MainViewModel.class);

        fused = LocationServices.getFusedLocationProviderClient(this);

        progressBar = findViewById(R.id.progress);

        setupBottomSheet();

        setupRecyclerView();

        setupMap();

        observeViewModel();

        vm.fetchStops();
    }

    //  Bottom Sheet Setup
    private void setupBottomSheet() {
        View bottomSheet = findViewById(R.id.bottom_sheet);
        if (bottomSheet == null) {
            Log.e(TAG_BOTTOM, "bottom_sheet view not found in XML!");
            return;
        }

        try {
            bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet);
            Log.d(TAG_BOTTOM, "BottomSheetBehavior found in XML.");
        } catch (Exception e) {
            Log.w(TAG_BOTTOM, "Behavior not attached — attaching programmatically.");

            if (!(bottomSheet.getParent() instanceof CoordinatorLayout)) {
                Log.e(TAG_BOTTOM, "Parent is NOT CoordinatorLayout. BottomSheet cannot function.");
                return;
            }

            CoordinatorLayout.LayoutParams params = ensureBottomSheetParams(bottomSheet);
            bottomSheet.setLayoutParams(params);

            try {
                bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet);
                Log.d(TAG_BOTTOM, "Behavior attached programmatically.");
            } catch (Exception ex) {
                Log.e(TAG_BOTTOM, "Failed attaching BottomSheetBehavior.", ex);
                return;
            }
        }

        try {
            int peek = getResources().getDimensionPixelSize(R.dimen.bottom_sheet_peek);
            bottomSheetBehavior.setPeekHeight(peek, true);
            bottomSheetBehavior.setHideable(false);
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);

        } catch (Exception e) {
            Log.w(TAG_BOTTOM, "Error configuring BottomSheetBehavior: " + e.getMessage());
        }

        bottomSheet.post(() -> {
            int[] loc = new int[2];
            bottomSheet.getLocationOnScreen(loc);
            Log.d(TAG_BOTTOM, "BottomSheet Loaded: top=" + loc[1] + " height=" + bottomSheet.getHeight());
        });
    }

    private CoordinatorLayout.LayoutParams ensureBottomSheetParams(View sheet) {
        ViewGroup.LayoutParams lp = sheet.getLayoutParams();
        CoordinatorLayout.LayoutParams clp;

        if (lp instanceof CoordinatorLayout.LayoutParams) {
            clp = (CoordinatorLayout.LayoutParams) lp;
        } else {
            clp = new CoordinatorLayout.LayoutParams(lp.width, lp.height);
        }

        clp.setBehavior(new BottomSheetBehavior<>());
        return clp;
    }


    //  RecyclerView Setup
    private void setupRecyclerView() {
        RecyclerView rv = findViewById(R.id.recycler);
        adapter = new StopsAdapter(this, stop -> {
            if (map != null) {
                LatLng target = new LatLng(stop.getLat(), stop.getLng());
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 17f));
                Marker m = markerMap.get(stop.getId());
                if (m != null) m.showInfoWindow();
            }
        });

        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);
    }

    //  Map Setup
    private void setupMap() {
        SupportMapFragment frag =
                (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.map);

        if (frag == null) {
            Log.e(TAG_MAP, "SupportMapFragment not found in XML!");
            return;
        }

        frag.getMapAsync(this);
    }

    //  LiveData Observations
    private void observeViewModel() {

        vm.loading.observe(this, isLoading -> {
            if (progressBar != null) {
                progressBar.setVisibility(Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE);
            }
        });

        vm.error.observe(this, err -> {
            if (err != null) {
                Snackbar.make(findViewById(android.R.id.content), err, Snackbar.LENGTH_INDEFINITE)
                        .setAction("Retry", v -> vm.fetchStops())
                        .show();
                Log.e(TAG_UI, "ERROR: " + err);
            }
        });

        vm.warning.observe(this, warn -> {
            if (warn != null) {
                Snackbar.make(findViewById(android.R.id.content), warn, Snackbar.LENGTH_LONG).show();
                Log.w(TAG_UI, "WARNING: " + warn);
            }
        });

        vm.getVisibleStops().observe(this, stops -> {
            adapter.submitList(stops != null ? stops : new ArrayList<>());
            updateMarkers(stops != null ? stops : new ArrayList<>());
        });

        vm.allStops.observe(this, all -> {
            if (map != null && all != null && !all.isEmpty()) {
                try {
                    LatLngBounds bounds = map.getProjection().getVisibleRegion().latLngBounds;
                    vm.updateVisibleStopsByBounds(bounds);
                } catch (Exception e) {
                    Log.w(TAG_MAP, "Projection unavailable.", e);
                }
            }
        });
    }

    //  Map Ready
    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        this.map = googleMap;
        Log.d(TAG_MAP, "Google Map initialized.");

        UiSettings ui = map.getUiSettings();
        ui.setAllGesturesEnabled(true);
        ui.setZoomControlsEnabled(true);
        ui.setMyLocationButtonEnabled(true);

        LatLng delhi = new LatLng(28.6139, 77.2090);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(delhi, 12f));

        map.setOnCameraIdleListener(() -> {
            try {
                LatLngBounds bounds = map.getProjection().getVisibleRegion().latLngBounds;
                vm.updateVisibleStopsByBounds(bounds);
            } catch (Exception e) {
                Log.w(TAG_MAP, "OnCameraIdle error", e);
            }
        });

        // Request permissions
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocation();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    //  Location
    @SuppressLint("MissingPermission")
    private void startLocation() {
        try {
            if (map != null) map.setMyLocationEnabled(true);
        } catch (SecurityException e) {
            Log.e(TAG_PERM, "Failed enabling my-location", e);
        }

        fused.getLastLocation().addOnSuccessListener(loc -> {
            if (loc != null) {
                adapter.setDeviceLocation(loc.getLatitude(), loc.getLongitude());
                Log.d(TAG_PERM, "Device location updated.");
            } else {
                Log.w(TAG_PERM, "getLastLocation() returned null.");
            }
        }).addOnFailureListener(e -> Log.e(TAG_PERM, "Location fetch failed", e));
    }

    private void showPermissionDenied() {
        Snackbar.make(findViewById(android.R.id.content),
                "Location permission denied — distances disabled.",
                Snackbar.LENGTH_LONG).show();
    }

    //  Marker Rendering
    private void updateMarkers(List<Stop> visible) {
        Map<String, Marker> next = new HashMap<>();

        for (Stop s : visible) {
            if (s == null || s.getId() == null) continue;

            Marker m = markerMap.get(s.getId());
            if (m == null && map != null) {
                float hue = "metro".equalsIgnoreCase(s.getType())
                        ? BitmapDescriptorFactory.HUE_AZURE
                        : BitmapDescriptorFactory.HUE_RED;

                m = map.addMarker(new MarkerOptions()
                        .position(new LatLng(s.getLat(), s.getLng()))
                        .title(s.getName())
                        .snippet(s.getType() != null ? s.getType().toUpperCase() : "")
                        .icon(BitmapDescriptorFactory.defaultMarker(hue)));
            }
            if (m != null) next.put(s.getId(), m);
        }

        // Remove old markers
        for (String old : new ArrayList<>(markerMap.keySet())) {
            if (!next.containsKey(old)) {
                Marker m = markerMap.get(old);
                if (m != null) m.remove();
            }
        }

        markerMap.clear();
        markerMap.putAll(next);
    }
}
