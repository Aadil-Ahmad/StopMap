package com.example.stopmap.ui.main;


import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.view.View;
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
import com.google.android.gms.maps.model.LatLng;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private GoogleMap map;
    private MainViewModel vm;
    private StopsAdapter adapter;
    private ProgressBar progressBar;
    private BottomSheetBehavior<View> bottomSheetBehavior;
    private FusedLocationProviderClient fused;
    private Location deviceLocation;
    private final Map<String, Marker> markerMap = new HashMap<>();

    private final androidx.activity.result.ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), new ActivityResultCallback<Boolean>() {
                @Override public void onActivityResult(Boolean isGranted) {
                    if (isGranted) startLocationUpdates();
                    else showPermissionDenied();
                }
            });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        vm = new ViewModelProvider(this).get(MainViewModel.class);
        fused = LocationServices.getFusedLocationProviderClient(this);

        progressBar = findViewById(R.id.progress);

        // IMPORTANT: bottom_sheet is a View (MaterialCardView in layout). Don't cast to CoordinatorLayout.
        View bottomSheet = findViewById(R.id.bottom_sheet);
        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet);
        // set a nice peek height and state (collapsed)
        int peek = getResources().getDimensionPixelSize(R.dimen.bottom_sheet_peek); // ensure exists in dimens.xml, e.g. 72dp
        bottomSheetBehavior.setPeekHeight(peek);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        bottomSheet.setVisibility(View.VISIBLE);

        RecyclerView rv = findViewById(R.id.recycler);
        adapter = new StopsAdapter(this, stop -> {
            if (map != null) {
                LatLng pos = new LatLng(stop.getLat(), stop.getLng());
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(pos, 17f));
                Marker m = markerMap.get(stop.getId());
                if (m != null) m.showInfoWindow();
            }
        });
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);

        // safe null-check for fragment
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        } else {
            // Log/warn - layout id may be wrong
            // Optionally show an error UI
        }

        observeViewModel();
        vm.fetchStops();
    }

/*    private void observeViewModel() {
        vm.loading.observe(this, loading -> {
            progressBar.setVisibility(loading != null && loading ? View.VISIBLE : View.GONE);
        });

        vm.error.observe(this, err -> {
            if (err != null) {
                Snackbar.make(findViewById(android.R.id.content), err, Snackbar.LENGTH_INDEFINITE)
                        .setAction("Retry", v -> vm.fetchStops()).show();
            }
        });

        vm.getVisibleStops().observe(this, stops -> {
            // Null-safety
            adapter.submitList(stops != null ? stops : new ArrayList<>());
            updateMarkers(stops);
        });

        vm.allStops.observe(this, all -> {
            // initial markers not set until camera idle; but you can pre-populate if desired
        });
    }*/
private Snackbar currentErrorSnackbar;

    private void observeViewModel() {
        vm.loading.observe(this, loading -> {
            progressBar.setVisibility(loading != null && loading ? View.VISIBLE : View.GONE);
        });

        vm.error.observe(this, err -> {
            if (err != null) {
                // show indefinite retry snackbar
                currentErrorSnackbar = Snackbar.make(findViewById(android.R.id.content), err, Snackbar.LENGTH_INDEFINITE)
                        .setAction("Retry", v -> vm.fetchStops());
                currentErrorSnackbar.show();
            } else {
                if (currentErrorSnackbar != null) {
                    currentErrorSnackbar.dismiss();
                    currentErrorSnackbar = null;
                }
            }
        });

        // Observe warning for partial loads (non-blocking)
        vm.warning.observe(this, w -> {
            if (w != null) {
                Snackbar.make(findViewById(android.R.id.content), w, Snackbar.LENGTH_LONG)
                        .setAction("Retry", v -> vm.fetchStops()).show();
            }
        });

        vm.getVisibleStops().observe(this, stops -> {
            // Null-safety
            adapter.submitList(stops != null ? stops : new ArrayList<>());
            updateMarkers(stops);
        });

        // When allStops (full combined list) is loaded, ensure visibleStops is calculated for current camera
        vm.allStops.observe(this, all -> {
            if (map != null && map.getCameraPosition() != null && all != null && !all.isEmpty()) {
                LatLng center = map.getCameraPosition().target;
                float zoom = map.getCameraPosition().zoom;
                double radiusMeters;
                int fallbackN = 25;
                if (zoom >= 15f) radiusMeters = 2000;
                else if (zoom >= 13f) radiusMeters = 5000;
                else if (zoom >= 11f) radiusMeters = 10000;
                else radiusMeters = -1;
                vm.updateVisibleStops(center.latitude, center.longitude, radiusMeters, fallbackN);
            }
        });

        vm.allStops.observe(this, all -> {
            // you can keep this empty or use for debugging / UI counts
        });
    }


    @Override public void onMapReady(@NonNull GoogleMap googleMap) {
        this.map = googleMap;
        LatLng defaultCenter = new LatLng(28.6139, 77.2090);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultCenter, 12f));

        map.setOnCameraIdleListener(() -> {
            LatLng center = map.getCameraPosition().target;
            float zoom = map.getCameraPosition().zoom;
            double radiusMeters;
            int fallbackN = 25;
            if (zoom >= 15f) radiusMeters = 2000;
            else if (zoom >= 13f) radiusMeters = 5000;
            else if (zoom >= 11f) radiusMeters = 10000;
            else radiusMeters = -1;
            vm.updateVisibleStops(center.latitude, center.longitude, radiusMeters, fallbackN);
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        map.setOnInfoWindowClickListener(marker -> {
            // handle info window click if needed
        });
    }

/*    private void startLocationUpdates() {
        try {
            if (map != null) map.setMyLocationEnabled(true);
        } catch (SecurityException se) { *//* ignore — permission check already done *//* }

        fused.getLastLocation().addOnSuccessListener(location -> {
            if (location != null) {
                deviceLocation = location;
                adapter.setDeviceLocation(location.getLatitude(), location.getLongitude());
            }
        }).addOnFailureListener(e -> {
            // consider logging here
        });
    }*/
private void startLocationUpdates() {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
        return;
    }

    try {
        if (map != null) map.setMyLocationEnabled(true);
    } catch (SecurityException se) {
        return;
    }

    fused.getLastLocation()
            .addOnSuccessListener(location -> {
                if (location != null) {
                    deviceLocation = location;
                    adapter.setDeviceLocation(location.getLatitude(), location.getLongitude());
                } else {
                    // fallback: request a single current location
                    fused.getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, null)
                            .addOnSuccessListener(curr -> {
                                if (curr != null) {
                                    deviceLocation = curr;
                                    adapter.setDeviceLocation(curr.getLatitude(), curr.getLongitude());
                                }
                            });
                }
            })
            .addOnFailureListener(e -> {
                // optional logging
            });
}



    private void showPermissionDenied() {
        Snackbar.make(findViewById(android.R.id.content),
                "Location permission denied. Distances from device will be unavailable.",
                Snackbar.LENGTH_LONG).show();
    }

    private void updateMarkers(List<Stop> visible) {
        if (visible == null) visible = new ArrayList<>();
        Map<String, Marker> newMap = new HashMap<>();
        for (Stop s : visible) {
            if (s == null || s.getId() == null) continue;
            Marker m = markerMap.get(s.getId());
            if (m == null && map != null) {
                MarkerOptions opts = new MarkerOptions()
                        .position(new LatLng(s.getLat(), s.getLng()))
                        .title(s.getName())
                        .snippet(s.getType() != null ? s.getType().toUpperCase() : "");
                m = map.addMarker(opts);
            }
            if (m != null) newMap.put(s.getId(), m);
        }
        // remove old ones
        for (String id : new ArrayList<>(markerMap.keySet())) {
            if (!newMap.containsKey(id)) {
                Marker old = markerMap.get(id);
                if (old != null) old.remove();
            }
        }
        markerMap.clear();
        markerMap.putAll(newMap);
    }
}
