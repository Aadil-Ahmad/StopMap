package com.example.stopmap.repository;

import android.util.Log;

import androidx.lifecycle.MutableLiveData;

import com.example.stopmap.model.Stop;
import com.example.stopmap.network.ApiClient;
import com.example.stopmap.network.ApiService;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class StopsRepository {
    private static final String TAG = "StopsRepository";
    private static StopsRepository instance;
    private final MutableLiveData<List<Stop>> stopsLive = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>(null);
    // optional warning live data for partial loads
    private final MutableLiveData<String> warning = new MutableLiveData<>(null);

    private List<Stop> cachedStops = new ArrayList<>();

    private StopsRepository() {}

    public static StopsRepository getInstance() {
        if (instance == null) instance = new StopsRepository();
        return instance;
    }

    public MutableLiveData<List<Stop>> getStopsLive() { return stopsLive; }
    public MutableLiveData<Boolean> getLoading() { return loading; }
    public MutableLiveData<String> getError() { return error; }
    public MutableLiveData<String> getWarning() { return warning; }

    public void fetchStops() {
        // if cached, expose cache immediately
        if (!cachedStops.isEmpty()) {
            stopsLive.postValue(new ArrayList<>(cachedStops));
            return;
        }

        loading.postValue(true);
        error.postValue(null);
        warning.postValue(null);

        final List<Stop> combined = new ArrayList<>();
        final boolean[] done = {false, false}; // [busDone, metroDone]
        final boolean[] failed = {false, false};

        ApiService api = ApiClient.getApiService();

        // BUS
        api.getBusStopsRaw().enqueue(new Callback<ResponseBody>() {
            @Override public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                try {
                    if (response.isSuccessful() && response.body() != null) {
                        String body = response.body().string();
                        List<Stop> parsed = parseStopsLenient(body);
                        combined.addAll(parsed);
                        Log.i(TAG, "Parsed bus stops: " + parsed.size());
                    } else {
                        failed[0] = true;
                        Log.w(TAG, "Bus response unsuccessful");
                    }
                } catch (IOException ioe) {
                    failed[0] = true;
                    Log.e(TAG, "Bus read error", ioe);
                } finally {
                    done[0] = true;
                    if (done[1]) finalizeFetch(combined, failed);
                }
            }

            @Override public void onFailure(Call<ResponseBody> call, Throwable t) {
                done[0] = true; failed[0] = true;
                Log.e(TAG, "Bus fetch failed", t);
                if (done[1]) finalizeFetch(combined, failed);
            }
        });

        // METRO
        api.getMetroStopsRaw().enqueue(new Callback<ResponseBody>() {
            @Override public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                try {
                    if (response.isSuccessful() && response.body() != null) {
                        String body = response.body().string();
                        List<Stop> parsed = parseStopsLenient(body);
                        combined.addAll(parsed);
                        Log.i(TAG, "Parsed metro stops: " + parsed.size());
                    } else {
                        failed[1] = true;
                        Log.w(TAG, "Metro response unsuccessful");
                    }
                } catch (IOException ioe) {
                    failed[1] = true;
                    Log.e(TAG, "Metro read error", ioe);
                } finally {
                    done[1] = true;
                    if (done[0]) finalizeFetch(combined, failed);
                }
            }

            @Override public void onFailure(Call<ResponseBody> call, Throwable t) {
                done[1] = true; failed[1] = true;
                Log.e(TAG, "Metro fetch failed", t);
                if (done[0]) finalizeFetch(combined, failed);
            }
        });
    }

    // Parse body leniently: iterate over stops array and parse each element individually.
    private List<Stop> parseStopsLenient(String body) {
        List<Stop> out = new ArrayList<>();
        Gson gson = new Gson();
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            JsonElement stopsEl = root.get("stops");
            if (stopsEl != null && stopsEl.isJsonArray()) {
                JsonArray arr = stopsEl.getAsJsonArray();
                for (JsonElement e : arr) {
                    try {
                        // Try parse this element into Stop, if it fails skip it
                        Stop s = gson.fromJson(e, Stop.class);
                        if (s != null) {
                            // ensure ID exists; if missing, fabricate a stable id
                            if (s.getId() == null || s.getId().trim().isEmpty()) {
                                String fallbackId = s.getType() + "_" + s.getLat() + "_" + s.getLng();
                                s.setId(fallbackId);
                            }
                            out.add(s);
                        }
                    } catch (Exception ex) {
                        // Skip malformed element but log for diagnostics
                        Log.w(TAG, "Skipping malformed stop element: " + ex.getMessage());
                    }
                }
            } else {
                Log.w(TAG, "No stops array found in response");
            }
        } catch (Exception e) {
            Log.e(TAG, "Top-level JSON parse failed", e);
            // nothing to add
        }
        return out;
    }

    private void finalizeFetch(List<Stop> combined, boolean[] failed) {
        loading.postValue(false);
        boolean busFailed = failed[0];
        boolean metroFailed = failed[1];
        if (busFailed && metroFailed) {
            error.postValue("Failed to fetch stops. Please check your connection.");
            return;
        }
        // cache & post
        cachedStops = combined;
        stopsLive.postValue(new ArrayList<>(cachedStops));
        if (busFailed || metroFailed) {
            warning.postValue("Partial data loaded (one endpoint failed). You can retry.");
        } else {
            warning.postValue(null);
        }
    }

    public List<Stop> getCachedStops() {
        return new ArrayList<>(cachedStops);
    }

    public void clearCache() {
        cachedStops.clear();
    }
}
