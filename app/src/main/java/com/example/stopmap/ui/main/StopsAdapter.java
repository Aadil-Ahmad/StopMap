package com.example.stopmap.ui.main;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stopmap.R;
import com.example.stopmap.model.Stop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class StopsAdapter extends RecyclerView.Adapter<StopsAdapter.VH> {

    private static final String TAG = "Adapter_Stops";

    public interface OnItemClick {
        void onClick(@NonNull Stop stop);
    }

    private final List<Stop> items = new ArrayList<>();
    private final OnItemClick listener;
    private final Context ctx;
    private double deviceLat = Double.NaN;
    private double deviceLng = Double.NaN;

    public StopsAdapter(@NonNull Context ctx, OnItemClick listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitList(final List<Stop> newList) {
        final List<Stop> safeNew = newList == null ? new ArrayList<>() : new ArrayList<>(newList);

        if (items.isEmpty() && safeNew.isEmpty()) return;

        final List<Stop> old = new ArrayList<>(items);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return old.size(); }
            @Override public int getNewListSize() { return safeNew.size(); }

            @Override public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                Stop a = old.get(oldItemPosition);
                Stop b = safeNew.get(newItemPosition);
                if (a == null || b == null) return false;
                String ida = a.getId();
                String idb = b.getId();
                return ida != null && idb != null && ida.equals(idb);
            }

            @Override public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                Stop a = old.get(oldItemPosition);
                Stop b = safeNew.get(newItemPosition);
                if (a == null || b == null) return false;
                return safeEquals(a.getName(), b.getName())
                        && Double.compare(a.getLat(), b.getLat()) == 0
                        && Double.compare(a.getLng(), b.getLng()) == 0
                        && safeEquals(a.getType(), b.getType());
//                        && safeEquals(a.getNextStop(), b.getNextStop());
            }

            @Override public Object getChangePayload(int oldItemPosition, int newItemPosition) {
                return null;
            }
        });

        // Apply
        items.clear();
        items.addAll(safeNew);
        diff.dispatchUpdatesTo(this);

        Log.d(TAG, "submitList -> newSize=" + items.size());
    }

    @SuppressLint("NotifyDataSetChanged")
    public void setDeviceLocation(double lat, double lng) {
        this.deviceLat = lat;
        this.deviceLng = lng;
        notifyDataSetChanged();
        Log.d(TAG, "Device location set: " + lat + "," + lng);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void clearDeviceLocation() {
        this.deviceLat = Double.NaN;
        this.deviceLng = Double.NaN;
        notifyDataSetChanged();
    }

    public void clear() {
        if (!items.isEmpty()) {
            int old = items.size();
            items.clear();
            notifyItemRangeRemoved(0, old);
            Log.d(TAG, "Cleared adapter items");
        }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stop, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        // Defensive indexing
        if (position < 0 || position >= items.size()) {
            Log.w(TAG, "onBindViewHolder: invalid position " + position);
            return;
        }

        final Stop s = items.get(position);
        if (s == null) {
            holder.bindEmpty();
            return;
        }

        try {
            holder.tvName.setText(s.getName() != null ? s.getName() : "Unknown");
            holder.tvType.setText(s.getType() != null ? s.getType().toUpperCase(Locale.US) : "UNKNOWN");

            // Distance: use device if available; else show dash
            if (!Double.isNaN(deviceLat) && !Double.isNaN(deviceLng)) {
                float[] r = new float[1];
                Location.distanceBetween(deviceLat, deviceLng, s.getLat(), s.getLng(), r);
                holder.tvDistance.setText(formatDistance(r[0]));
            } else {
                holder.tvDistance.setText("--");
            }

            // Icon by type (fallbacks)
            if ("metro".equalsIgnoreCase(s.getType())) {
                holder.ivIcon.setImageResource(R.drawable.ic_metro);
            } else {
                holder.ivIcon.setImageResource(R.drawable.ic_bus);
            }

            // Click handling - guard against null listener
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    try {
                        listener.onClick(s);
                    } catch (Exception ex) {
                        Log.e(TAG, "OnItemClick threw", ex);
                    }
                }
            });

        } catch (Exception ex) {
            Log.e(TAG, "Error binding view at pos " + position, ex);
            holder.bindEmpty();
        }
    }

    @Override public int getItemCount() { return items.size(); }

    @Override public long getItemId(int position) {
        // Provide stable ids based on Stop.id if available; fallback to position-derived id
        if (position < 0 || position >= items.size()) return RecyclerView.NO_ID;
        Stop s = items.get(position);
        if (s == null || s.getId() == null) return position;
        // Hash id string to a long (stable for this run)
        return s.getId().hashCode();
    }

    // ---------- Helpers ----------

    private static boolean safeEquals(CharSequence a, CharSequence b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.toString().equals(b.toString());
    }

    private static String formatDistance(float meters) {
        if (meters < 1000) return Math.round(meters) + " m";
        float km = meters / 1000f;
        return String.format(Locale.US, "%.2f km", km);
    }

    // ---------- ViewHolder ----------
    static class VH extends RecyclerView.ViewHolder {
        final TextView tvName, tvType, tvDistance;
        final ImageView ivIcon;

        VH(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvName);
            tvType = itemView.findViewById(R.id.tvType);
            tvDistance = itemView.findViewById(R.id.tvDistance);
            ivIcon = itemView.findViewById(R.id.ivIcon);
        }

        void bindEmpty() {
            try {
//                tvName.setText(R.string.unknown_stop);
                tvType.setText("");
                tvDistance.setText("--");
                ivIcon.setImageResource(R.drawable.ic_bus);
            } catch (Exception ignored) {}
        }
    }
}
