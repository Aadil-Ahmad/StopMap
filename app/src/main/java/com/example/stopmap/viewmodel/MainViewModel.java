package com.example.stopmap.viewmodel;

import android.location.Location;
import android.util.Log;

import androidx.lifecycle.*;

import com.example.stopmap.model.Stop;
import com.example.stopmap.repository.StopsRepository;
import com.google.android.gms.maps.model.*;

import java.util.*;
import java.util.concurrent.*;

public class MainViewModel extends ViewModel {
    private static final String TAG = "VM_Main";

    private final StopsRepository repo = StopsRepository.getInstance();
    public final LiveData<List<Stop>> allStops = repo.getStopsLive();
    public final LiveData<Boolean> loading = repo.getLoading();
    public final LiveData<String> error = repo.getError();
    public final LiveData<String> warning = repo.getWarning();

    private final MutableLiveData<List<Stop>> visibleStops = new MutableLiveData<>(new ArrayList<>());
    public LiveData<List<Stop>> getVisibleStops() { return visibleStops; }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    //  Public API
    public void fetchStops() {
        repo.fetchStops();
    }

    public void updateVisibleStops(final double centerLat,
                                   final double centerLng,
                                   final double radiusMeters,
                                   final int fallbackClosestN) {
        executor.execute(() -> {
            List<Stop> cached = repo.getCachedStops();
            if (cached.isEmpty()) {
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
                distances.sort(Comparator.comparingDouble(a -> a.distance));
                int take = Math.min(fallbackClosestN, distances.size());
                for (int i = 0; i < take; i++) result.add(distances.get(i).stop);
                Log.d(TAG, "updateVisibleStops: fallbackNearest N=" + take);
            }

            visibleStops.postValue(result);
        });
    }

    public void updateVisibleStopsByBounds(final LatLngBounds bounds) {
        if (bounds == null) {
            visibleStops.postValue(new ArrayList<>());
            Log.w(TAG, "updateVisibleStopsByBounds: bounds is null");
            return;
        }

        executor.execute(() -> {
            List<Stop> cached = repo.getCachedStops();
            if (cached.isEmpty()) {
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

    public List<Stop> getCachedStops() {
        return repo.getCachedStops();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        try {
            executor.shutdownNow();
        } catch (Exception ex) {
            Log.w(TAG, "onCleared: executor shutdown error", ex);
        }
    }

    private static class StopDistance {
        final Stop stop;
        final double distance;
        StopDistance(Stop s, double d) { stop = s; distance = d; }
    }
}
