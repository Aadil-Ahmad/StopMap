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

/**
 * MainActivity — corrected to properly show/hide ProgressBar while loading.
 */
public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String TAG = "MainActivity";
    private static final String DBG = "DBG_BOTTOM";

    private GoogleMap map;
    private MainViewModel vm;
    private StopsAdapter adapter;
    private ProgressBar progressBar;
    private FusedLocationProviderClient fused;
    private final Map<String, Marker> markerMap = new HashMap<>();

    private final androidx.activity.result.ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    new ActivityResultCallback<Boolean>() {
                        @Override
                        public void onActivityResult(Boolean granted) {
                            if (granted) startLocation();
                            else showPermissionDenied();
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        vm = new ViewModelProvider(this).get(MainViewModel.class);
        fused = LocationServices.getFusedLocationProviderClient(this);

        // IMPORTANT: restore progress bar reference and ensure it exists in activity_main.xml
        progressBar = findViewById(R.id.progress);

        // === BOTTOM SHEET: robustly obtain or attach behavior ===
        View bottomSheet = findViewById(R.id.bottom_sheet);
        if (bottomSheet == null) {
            Log.e(DBG, "bottom_sheet view not found in layout (id mismatch?)");
        } else {
            // Try to obtain existing behavior
            BottomSheetBehavior<View> bottomSheetBehavior;
            try {
                bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet);
            } catch (Exception e) {
                bottomSheetBehavior = null;
            }

            if (bottomSheetBehavior == null) {
                // Attempt to attach a BottomSheetBehavior programmatically
                Log.w(DBG, "BottomSheetBehavior was null — attaching programmatically.");
                if (bottomSheet.getParent() instanceof CoordinatorLayout) {
                    CoordinatorLayout.LayoutParams clp = getLayoutParams(bottomSheet);
                    bottomSheet.setLayoutParams(clp);
                    try {
                        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheet);
                        Log.d(DBG, "Programmatic BottomSheetBehavior attached successfully.");
                    } catch (Exception ex) {
                        Log.e(DBG, "Failed to attach BottomSheetBehavior programmatically", ex);
                    }
                } else {
                    Log.e(DBG, "bottom_sheet parent is NOT CoordinatorLayout — cannot attach behavior programmatically.");
                }
            }

            if (bottomSheetBehavior != null) {
                int peek = getResources().getDimensionPixelSize(R.dimen.bottom_sheet_peek);
                try {
                    bottomSheetBehavior.setPeekHeight(peek, true);
                    bottomSheetBehavior.setHideable(false);
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                } catch (Exception ex) {
                    Log.w(DBG, "Error configuring bottom sheet behavior: " + ex.getMessage());
                }
                bottomSheet.bringToFront();
                bottomSheet.requestLayout();
                bottomSheet.post(() -> {
                    int[] loc = new int[2];
                    bottomSheet.getLocationOnScreen(loc);
                    Log.d(DBG, "bottomSheet screenTop=" + loc[1] + " height=" + bottomSheet.getHeight()
                            + " visibility=" + bottomSheet.getVisibility());
                });
            } else {
                Log.e(DBG, "bottomSheetBehavior still null after attempts. Check layout xml.");
            }
        }

        // RecyclerView + adapter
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

        // MAP fragment
        SupportMapFragment frag = (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.map);
        if (frag != null) frag.getMapAsync(this);
        else Log.e(TAG, "SupportMapFragment not found (check layout id).");

        observeViewModel();
        vm.fetchStops();
    }

    private static CoordinatorLayout.LayoutParams getLayoutParams(View bottomSheet) {
        CoordinatorLayout parent = (CoordinatorLayout) bottomSheet.getParent();
        ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
        CoordinatorLayout.LayoutParams clp;
        if (lp instanceof CoordinatorLayout.LayoutParams) {
            clp = (CoordinatorLayout.LayoutParams) lp;
        } else {
            clp = new CoordinatorLayout.LayoutParams(lp.width, lp.height);
        }
        BottomSheetBehavior<View> behavior = new BottomSheetBehavior<>();
        clp.setBehavior(behavior);
        return clp;
    }

    private void observeViewModel() {
        // Properly wire progress bar to loading LiveData
        vm.loading.observe(this, loading -> {
            if (progressBar != null) {
                progressBar.setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE);
            } else {
                // fallback log to help debugging
                Log.d(TAG, "progressBar is null when updating loading state.");
            }
        });

        vm.error.observe(this, err -> {
            if (err != null) {
                Snackbar s = Snackbar.make(findViewById(android.R.id.content), err, Snackbar.LENGTH_INDEFINITE)
                        .setAction("Retry", v -> vm.fetchStops());
                s.show();
            }
        });

        vm.warning.observe(this, w -> {
            if (w != null) Snackbar.make(findViewById(android.R.id.content), w, Snackbar.LENGTH_LONG).show();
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
                    Log.w(TAG, "Failed to compute visible region when allStops arrived", e);
                }
            }
        });
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        this.map = googleMap;

        UiSettings ui = map.getUiSettings();
        ui.setZoomControlsEnabled(true);
        ui.setMyLocationButtonEnabled(true);
        ui.setAllGesturesEnabled(true);

        LatLng defaultCenter = new LatLng(28.6139, 77.2090);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultCenter, 12f));

        map.setOnCameraIdleListener(() -> {
            try {
                LatLngBounds bounds = map.getProjection().getVisibleRegion().latLngBounds;
                vm.updateVisibleStopsByBounds(bounds);
            } catch (Exception ex) {
                Log.w(TAG, "onCameraIdle: projection not ready", ex);
            }
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocation();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    @SuppressLint("MissingPermission")
    private void startLocation() {
        try {
            if (map != null) map.setMyLocationEnabled(true);
        } catch (SecurityException se) {
            Log.w(TAG, "SecurityException enabling my-location", se);
        }

        fused.getLastLocation().addOnSuccessListener(location -> {
            if (location != null) {
                adapter.setDeviceLocation(location.getLatitude(), location.getLongitude());
            }
        }).addOnFailureListener(e -> Log.w(TAG, "getLastLocation failed", e));
    }

    private void showPermissionDenied() {
        Snackbar.make(findViewById(android.R.id.content),
                "Location permission denied — distances will be unavailable.",
                Snackbar.LENGTH_LONG).show();
    }

    private void updateMarkers(List<Stop> visible) {
        Map<String, Marker> next = new HashMap<>();
        for (Stop s : visible) {
            if (s == null || s.getId() == null) continue;
            Marker existing = markerMap.get(s.getId());
            if (existing == null && map != null) {
                float hue = "metro".equalsIgnoreCase(s.getType()) ? BitmapDescriptorFactory.HUE_AZURE : BitmapDescriptorFactory.HUE_RED;
                MarkerOptions opts = new MarkerOptions()
                        .position(new LatLng(s.getLat(), s.getLng()))
                        .title(s.getName())
                        .snippet(s.getType() != null ? s.getType().toUpperCase() : "")
                        .icon(BitmapDescriptorFactory.defaultMarker(hue));
                existing = map.addMarker(opts);
            }
            if (existing != null) next.put(s.getId(), existing);
        }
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
