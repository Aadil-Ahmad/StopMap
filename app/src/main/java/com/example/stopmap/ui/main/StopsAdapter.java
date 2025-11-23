package com.example.stopmap.ui.main;


import android.content.Context;
import android.location.Location;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;


import com.example.stopmap.R;
import com.example.stopmap.model.Stop;

import java.util.ArrayList;
import java.util.List;

public class StopsAdapter extends RecyclerView.Adapter<StopsAdapter.VH> {

    public interface OnItemClick { void onClick(Stop stop); }

    private final List<Stop> items = new ArrayList<>();
    private final OnItemClick listener;
    private final Context ctx;
    private double deviceLat = Double.NaN, deviceLng = Double.NaN;

    public StopsAdapter(Context ctx, OnItemClick listener) {
        this.ctx = ctx;
        this.listener = listener;
    }

    public void setDeviceLocation(double lat, double lng) {
        this.deviceLat = lat; this.deviceLng = lng;
        notifyDataSetChanged();
    }

    public void submitList(List<Stop> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stop, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Stop s = items.get(position);
        holder.tvName.setText(s.getName());
        holder.tvType.setText(s.getType() == null ? "UNKNOWN" : s.getType().toUpperCase());
        // distance: use device if available; else show dash
        if (!Double.isNaN(deviceLat)) {
            float[] r = new float[1];
            Location.distanceBetween(deviceLat, deviceLng, s.getLat(), s.getLng(), r);
            holder.tvDistance.setText(formatDistance(r[0]));
        } else {
            holder.tvDistance.setText("--");
        }
        // icon by type
        if ("metro".equalsIgnoreCase(s.getType())) {
            holder.ivIcon.setImageResource(R.drawable.ic_metro);
        } else {
            holder.ivIcon.setImageResource(R.drawable.ic_bus);
        }
        holder.itemView.setOnClickListener(v -> listener.onClick(s));
    }

    @Override public int getItemCount() { return items.size(); }

    private String formatDistance(float meters) {
        if (meters < 1000) return Math.round(meters) + " m";
        float km = meters / 1000f;
        return String.format("%.2f km", km);
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName, tvType, tvDistance;
        ImageView ivIcon;
        VH(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvName);
            tvType = itemView.findViewById(R.id.tvType);
            tvDistance = itemView.findViewById(R.id.tvDistance);
            ivIcon = itemView.findViewById(R.id.ivIcon);
        }
    }

}