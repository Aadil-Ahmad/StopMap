package com.example.stopmap.viewmodel;

import android.location.Location;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.stopmap.model.Stop;
import com.example.stopmap.repository.StopsRepository;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * MainViewModel — clean, defensive MVVM ViewModel for stops.
 *
 * Responsibilities:
 *  - expose repository LiveData (allStops, loading, error, warning)
 *  - provide visibleStops LiveData that the UI observes
 *  - compute filtering (by radius or by visible LatLngBounds) off the main thread
 *  - expose bus/metro counts for diagnostics
 *  - ensure executor shutdown in onCleared()
 */
public class MainViewModel extends ViewModel {
    private static final String TAG = "VM_Main";

    private final StopsRepository repo = StopsRepository.getInstance();

    // Repository-provided LiveData (read-only in VM)
    public final LiveData<List<Stop>> allStops = repo.getStopsLive();
    public final LiveData<Boolean> loading = repo.getLoading();
    public final LiveData<String> error = repo.getError();
    public final LiveData<String> warning = repo.getWarning();

    // Diagnostics: individual counts (useful for UI/debug)
//    public final LiveData<Integer> busCount = repo.getBusCountLive();
//    public final LiveData<Integer> metroCount = repo.getMetroCountLive();

    // Visible stops shown in bottom sheet (UI observes this)
    private final MutableLiveData<List<Stop>> visibleStops = new MutableLiveData<>(new ArrayList<>());
    public LiveData<List<Stop>> getVisibleStops() { return visibleStops; }

    // Background executor for filtering / sorting (single-threaded)
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    // ----- Public API -----
    public void fetchStops() {
        repo.fetchStops();
    }

    /**
     * Update visible stops by center+radius (meters). If radiusMeters <= 0 then uses
     * fallbackClosestN (closest N items).
     *
     * Heavy work runs on background executor; result posted to visibleStops.
     */
    public void updateVisibleStops(final double centerLat,
                                   final double centerLng,
                                   final double radiusMeters,
                                   final int fallbackClosestN) {
        executor.execute(() -> {
            List<Stop> cached = repo.getCachedStops();
            if (cached == null || cached.isEmpty()) {
                visibleStops.postValue(new ArrayList<>());
                Log.d(TAG, "updateVisibleStops: no cached stops");
                return;
            }

            List<Stop> result = new ArrayList<>();
            if (radiusMeters > 0) {
                float[] distanceHolder = new float[1];
                for (Stop s : cached) {
                    if (s == null) continue;
                    Location.distanceBetween(centerLat, centerLng, s.getLat(), s.getLng(), distanceHolder);
                    if (distanceHolder[0] <= radiusMeters) result.add(s);
                }
                Log.d(TAG, "updateVisibleStops: radius=" + radiusMeters + " matched=" + result.size());
            } else {
                // fallback: nearest N
                List<StopDistance> distances = new ArrayList<>(cached.size());
                float[] distanceHolder = new float[1];
                for (Stop s : cached) {
                    if (s == null) continue;
                    Location.distanceBetween(centerLat, centerLng, s.getLat(), s.getLng(), distanceHolder);
                    distances.add(new StopDistance(s, distanceHolder[0]));
                }
                Collections.sort(distances, new Comparator<StopDistance>() {
                    @Override public int compare(StopDistance a, StopDistance b) {
                        return Double.compare(a.distance, b.distance);
                    }
                });
                int take = Math.min(fallbackClosestN, distances.size());
                for (int i = 0; i < take; i++) result.add(distances.get(i).stop);
                Log.d(TAG, "updateVisibleStops: fallbackNearest N=" + take);
            }

            visibleStops.postValue(result);
        });
    }

    /**
     * Preferred approach: update visible stops using map visible bounds.
     * This matches what the user actually sees.
     */
    public void updateVisibleStopsByBounds(final LatLngBounds bounds) {
        if (bounds == null) {
            visibleStops.postValue(new ArrayList<>());
            Log.w(TAG, "updateVisibleStopsByBounds: bounds is null");
            return;
        }

        executor.execute(() -> {
            List<Stop> cached = repo.getCachedStops();
            if (cached == null || cached.isEmpty()) {
                visibleStops.postValue(new ArrayList<>());
                Log.d(TAG, "updateVisibleStopsByBounds: no cached stops");
                return;
            }

            List<Stop> result = new ArrayList<>();
            for (Stop s : cached) {
                if (s == null) continue;
                LatLng p = new LatLng(s.getLat(), s.getLng());
                if (bounds.contains(p)) result.add(s);
            }

            visibleStops.postValue(result);
            Log.d(TAG, "updateVisibleStopsByBounds: matched=" + result.size());
        });
    }

    /**
     * Convenience: return cached stops copy (synchronous).
     * Useful for unit tests or quick UI queries.
     */
    public List<Stop> getCachedStops() {
        return repo.getCachedStops();
    }

    // Called when ViewModel is destroyed
    @Override
    protected void onCleared() {
        super.onCleared();
        try {
            executor.shutdownNow();
        } catch (Exception ex) {
            Log.w(TAG, "onCleared: executor shutdown error", ex);
        }
    }

    // ----- Private helpers -----
    private static class StopDistance {
        final Stop stop;
        final double distance;
        StopDistance(Stop s, double d) { stop = s; distance = d; }
    }
}
