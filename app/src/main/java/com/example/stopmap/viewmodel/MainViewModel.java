package com.example.stopmap.viewmodel;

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

public class MainViewModel extends ViewModel {
    private final StopsRepository repo = StopsRepository.getInstance();

    public LiveData<List<Stop>> allStops = repo.getStopsLive();
    public LiveData<Boolean> loading = repo.getLoading();
    public LiveData<String> error = repo.getError();
    public LiveData<String> warning = repo.getWarning(); // partial load warning

    private final MutableLiveData<List<Stop>> visibleStops = new MutableLiveData<>(new ArrayList<>());
    public LiveData<List<Stop>> getVisibleStops() { return visibleStops; }

    public void fetchStops() { repo.fetchStops(); }

    /**
     * Filter stops based on camera center and radius.
     * If radius <= 0, use the 'closest N' approach: return N nearest stops to center.
     */
    public void updateVisibleStops(double centerLat, double centerLng, double radiusMeters, int fallbackClosestN) {
        List<Stop> cached = repo.getCachedStops();
        if (cached == null) {
            visibleStops.postValue(new ArrayList<>());
            return;
        }
        List<Stop> result = new ArrayList<>();
        if (radiusMeters > 0) {
            float[] res = new float[1];
            for (Stop s : cached) {
                android.location.Location.distanceBetween(centerLat, centerLng, s.getLat(), s.getLng(), res);
                if (res[0] <= radiusMeters) result.add(s);
            }
        } else {
            // compute distance to each and sort then take N
            List<StopDistance> list = new ArrayList<>();
            float[] res = new float[1];
            for (Stop s : cached) {
                android.location.Location.distanceBetween(centerLat, centerLng, s.getLat(), s.getLng(), res);
                list.add(new StopDistance(s, (double) res[0]));
            }
            Collections.sort(list, new Comparator<StopDistance>() {
                @Override public int compare(StopDistance a, StopDistance b) {
                    return Double.compare(a.distance, b.distance);
                }
            });
            for (int i = 0; i < Math.min(fallbackClosestN, list.size()); i++) {
                result.add(list.get(i).stop);
            }
        }
        visibleStops.postValue(result);
    }

    /**
     * New: filter using map visible LatLngBounds (preferred — matches what the user sees)
     */
    public void updateVisibleStopsByBounds(LatLngBounds bounds) {
        if (bounds == null) {
            visibleStops.postValue(new ArrayList<>());
            return;
        }
        List<Stop> cached = repo.getCachedStops();
        if (cached == null) {
            visibleStops.postValue(new ArrayList<>());
            return;
        }
        List<Stop> result = new ArrayList<>();
        for (Stop s : cached) {
            if (s == null) continue;
            LatLng p = new LatLng(s.getLat(), s.getLng());
            if (bounds.contains(p)) result.add(s);
        }
        visibleStops.postValue(result);
    }

    private static class StopDistance {
        Stop stop;
        double distance;
        StopDistance(Stop s, double d){stop=s;distance=d;}
    }
}
