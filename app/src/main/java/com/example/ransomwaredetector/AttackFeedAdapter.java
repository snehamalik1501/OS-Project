package com.example.ransomwaredetector;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class AttackFeedAdapter extends RecyclerView.Adapter<AttackFeedAdapter.ViewHolder> {
    private final List<String> entries;

    public AttackFeedAdapter(List<String> entries) {
        this.entries = entries;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvEntry;
        public ViewHolder(View v) {
            super(v);
            tvEntry = v.findViewById(R.id.tvAttackEntry);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_attack_feed, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        String entry = entries.get(position);
        holder.tvEntry.setText(entry);
        
        if (entry.contains("Score=")) {
            holder.tvEntry.setTextColor(0xFFFFB300); // Amber
        } else if (entry.contains("Phase")) {
            holder.tvEntry.setTextColor(0xFF00E5FF); // Cyan
        } else if (entry.contains("HONEYFILE")) {
            holder.tvEntry.setTextColor(0xFFFF1744); // Red
        } else {
            holder.tvEntry.setTextColor(0xFF7B8FA6); // Gray
        }
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }
}
