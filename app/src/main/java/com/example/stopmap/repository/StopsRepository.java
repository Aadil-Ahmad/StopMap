package com.example.stopmap.repository;

import android.util.Log;

import androidx.annotation.NonNull;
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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;


public final class StopsRepository {

    private static final String TAG = "aadar";
    private static final int RAW_LOG_TRIM = 1600;
    private static final int PARSE_THREAD_POOL = 1;

    private static volatile StopsRepository instance;

    private final MutableLiveData<List<Stop>> stopsLive = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>(null);
    private final MutableLiveData<String> warning = new MutableLiveData<>(null);

    private final ExecutorService parserExecutor = Executors.newFixedThreadPool(PARSE_THREAD_POOL);
    private final ApiService api;

    private List<Stop> cachedStops = new ArrayList<>();

    private StopsRepository() {
        api = ApiClient.getApiService();
    }

    public static StopsRepository getInstance() {
        if (instance == null) {
            synchronized (StopsRepository.class) {
                if (instance == null) instance = new StopsRepository();
            }
        }
        return instance;
    }

    public MutableLiveData<List<Stop>> getStopsLive() { return stopsLive; }
    public MutableLiveData<Boolean> getLoading() { return loading; }
    public MutableLiveData<String> getError() { return error; }
    public MutableLiveData<String> getWarning() { return warning; }


    public void fetchStops() {
        if (!cachedStops.isEmpty()) {
            Log.d(TAG, "Returning cached stops size=" + cachedStops.size());
            stopsLive.postValue(new ArrayList<>(cachedStops));
            return;
        }
        fetchStopsForced();
    }


    public void fetchStopsForced() {
        loading.postValue(true);
        error.postValue(null);
        warning.postValue(null);

        final List<Stop> combined = Collections.synchronizedList(new ArrayList<>());
        final boolean[] done = {false, false};
        final boolean[] failed = {false, false};

        // BUS
        Log.d(TAG, "Requesting BUS stops...");
        api.getBusStopsRaw().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call, @NonNull Response<ResponseBody> response) {
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) {
                        failed[0] = true;
                        Log.e(TAG, "BUS response unsuccessful, code=" + response.code());
                    } else {
                        String raw = body.string();
                        Log.d(TAG, "BUS RAW length=" + raw.length());
                        if (raw.length() > RAW_LOG_TRIM) {
                            Log.d(TAG, "BUS RAW PREVIEW:\n" + raw.substring(0, RAW_LOG_TRIM) + "\n...<truncated>");
                        } else {
                            Log.d(TAG, "BUS RAW:\n" + raw);
                        }

                        parserExecutor.execute(() -> {
                            try {
                                List<Stop> parsed = parseWithRecovery(raw, "BUS");
                                combined.addAll(parsed);
                                Log.d(TAG, "BUS parsed=" + parsed.size());
                            } catch (Exception ex) {
                                failed[0] = true;
                                Log.e(TAG, "BUS parsing error", ex);
                            } finally {
                                done[0] = true;
                                if (done[1]) finalizeFetch(combined, failed);
                            }
                        });
                    }
                } catch (IOException e) {
                    failed[0] = true;
                    Log.e(TAG, "BUS read error", e);
                } catch (Exception e) {
                    failed[0] = true;
                    Log.e(TAG, "BUS unexpected error", e);
                } finally {
                    // if parsing wasn't scheduled (e.g., body null) fallback finalize here
                    done[0] = true;
                    if (done[1]) finalizeFetch(combined, failed);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call, @NonNull Throwable t) {
                failed[0] = true;
                done[0] = true;
                Log.e(TAG, "BUS fetch failed", t);
                if (done[1]) finalizeFetch(combined, failed);
            }
        });

        // METRO
        Log.d(TAG, "Requesting METRO stops...");
        api.getMetroStopsRaw().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call, @NonNull Response<ResponseBody> response) {
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) {
                        failed[1] = true;
                        Log.e(TAG, "METRO response unsuccessful, code=" + response.code());
                    } else {
                        String raw = body.string();
                        Log.d(TAG, "METRO RAW length=" + raw.length());
                        if (raw.length() > RAW_LOG_TRIM) {
                            Log.d(TAG, "METRO RAW PREVIEW:\n" + raw.substring(0, RAW_LOG_TRIM) + "\n...<truncated>");
                        } else {
                            Log.d(TAG, "METRO RAW:\n" + raw);
                        }

                        parserExecutor.execute(() -> {
                            try {
                                List<Stop> parsed = parseWithRecovery(raw, "METRO");
                                combined.addAll(parsed);
                                Log.d(TAG, "METRO parsed=" + parsed.size());
                            } catch (Exception ex) {
                                failed[1] = true;
                                Log.e(TAG, "METRO parsing error", ex);
                            } finally {
                                done[1] = true;
                                if (done[0]) finalizeFetch(combined, failed);
                            }
                        });
                    }
                } catch (IOException e) {
                    failed[1] = true;
                    Log.e(TAG, "METRO read error", e);
                } catch (Exception e) {
                    failed[1] = true;
                    Log.e(TAG, "METRO unexpected error", e);
                } finally {
                    done[1] = true;
                    if (done[0]) finalizeFetch(combined, failed);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call, @NonNull Throwable t) {
                failed[1] = true;
                done[1] = true;
                Log.e(TAG, "METRO fetch failed", t);
                if (done[0]) finalizeFetch(combined, failed);
            }
        });
    }

    private List<Stop> parseWithRecovery(@NonNull String rawJson, @NonNull String tag) {
        List<Stop> result = new ArrayList<>();

        // 1) Try strict parse (fast if valid)
        try {
            result = parseStrict(rawJson);
            Log.d(TAG, tag + " strict parse successful parsed=" + result.size());
            return result;
        } catch (Exception ex) {
            Log.w(TAG, tag + " strict parse failed: " + ex.getMessage());
        }

        // 2) Try lenient per-element parse (useful if stops array exists but some elements are bad)
        try {
            result = parseStopsArrayLenient(rawJson);
            Log.d(TAG, tag + " lenient array parse parsed=" + result.size());
            if (!result.isEmpty()) return result;
        } catch (Exception ex) {
            Log.w(TAG, tag + " lenient array parse failed: " + ex.getMessage());
        }

        try {
            result = extractObjectsAndParse(rawJson);
            Log.d(TAG, tag + " fallback extraction parsed=" + result.size());
            return result;
        } catch (Exception ex) {
            Log.e(TAG, tag + " fallback parse failed", ex);
        }

        return result;
    }

    private List<Stop> parseStrict(@NonNull String rawJson) {
        List<Stop> out = new ArrayList<>();
        Gson gson = new Gson();
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        JsonArray arr = root.getAsJsonArray("stops");
        if (arr == null) throw new IllegalStateException("'stops' array missing");
        for (JsonElement e : arr) {
            Stop s = gson.fromJson(e, Stop.class);
            if (s != null) {
                ensureId(s);
                out.add(s);
            }
        }
        return out;
    }

    private List<Stop> parseStopsArrayLenient(@NonNull String rawJson) {
        List<Stop> out = new ArrayList<>();
        Gson gson = new Gson();
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        JsonArray arr = root.getAsJsonArray("stops");
        if (arr == null) return out;
        int skipped = 0;
        for (JsonElement e : arr) {
            try {
                Stop s = gson.fromJson(e, Stop.class);
                if (s != null) {
                    ensureId(s);
                    out.add(s);
                }
            } catch (Exception ex) {
                skipped++;
                Log.w(TAG, "Skipping malformed item index? (lenient) -> " + ex.getMessage());
            }
        }
        Log.d(TAG, "lenient parse summary parsed=" + out.size() + " skipped=" + skipped);
        return out;
    }

    private List<Stop> extractObjectsAndParse(@NonNull String rawJson) {
        List<Stop> out = new ArrayList<>();
        Gson gson = new Gson();

        // crude but effective pattern for JSON objects - will match {...}
        Pattern p = Pattern.compile("\\{[^\\{\\}]*\\}");
        Matcher m = p.matcher(rawJson);

        int parsed = 0;
        int skipped = 0;
        while (m.find()) {
            String objText = m.group();
            try {
                JsonElement je = JsonParser.parseString(objText);
                if (!je.isJsonObject()) {
                    skipped++;
                    continue;
                }
                Stop s = gson.fromJson(je, Stop.class);
                if (s != null) {
                    ensureId(s);
                    out.add(s);
                    parsed++;
                }
            } catch (Exception ex) {
                skipped++;
            }
        }
        Log.d(TAG, "extraction parse summary parsed=" + parsed + " skipped=" + skipped);
        return out;
    }

    private void ensureId(@NonNull Stop s) {
        if (s.getId() == null || s.getId().trim().isEmpty()) {
            String fallback = (s.getType() == null ? "stop" : s.getType()) + "_" + s.getLat() + "_" + s.getLng();
            s.setId(fallback);
        }
    }

    private void finalizeFetch(List<Stop> combined, boolean[] failed) {
        loading.postValue(false);

        boolean busFailed = failed[0];
        boolean metroFailed = failed[1];

        Log.d(TAG, "FINALIZE: busFailed=" + busFailed + " metroFailed=" + metroFailed + " total=" + combined.size());

        if (busFailed && metroFailed) {
            error.postValue("Failed to fetch stops from both endpoints.");
            return;
        }

        // Replace cache atomically
        cachedStops = new ArrayList<>(combined);
        stopsLive.postValue(new ArrayList<>(cachedStops));

        if (busFailed || metroFailed) {
            warning.postValue("Partial data loaded (one endpoint failed).");
        } else {
            warning.postValue(null);
        }
    }

    public void clearCache() {
        cachedStops.clear();
        stopsLive.postValue(new ArrayList<>());
    }

    public void shutdown() {
        try {
            parserExecutor.shutdownNow();
        } catch (Exception ignored) {}
    }

    public List<Stop> getCachedStops() {
        return new ArrayList<>(cachedStops);
    }
}
