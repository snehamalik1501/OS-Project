package com.example.ransomwaredetector;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.TranslateAnimation;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DetectionAdapter extends RecyclerView.Adapter<DetectionAdapter.ViewHolder> {
    private List<EventLogger.LogEntry> entries;

    public DetectionAdapter(List<EventLogger.LogEntry> entries) {
        this.entries = entries;
    }

    public void updateEntries(List<EventLogger.LogEntry> newEntries) {
        this.entries = newEntries;
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvFileName, tvThreatType, tvTimestamp, tvResponseTime, tvEventTypeBadge, tvExtChangeBadge;
        View vSeverityStripe;
        CardView cvDetectionItem;

        public ViewHolder(View itemView) {
            super(itemView);
            vSeverityStripe = itemView.findViewById(R.id.vSeverityStripe);
            cvDetectionItem = itemView.findViewById(R.id.cvDetectionItem);
            tvEventTypeBadge = itemView.findViewById(R.id.tvEventTypeBadge);
            tvFileName = itemView.findViewById(R.id.tvFileName);
            tvResponseTime = itemView.findViewById(R.id.tvResponseTime);
            tvThreatType = itemView.findViewById(R.id.tvThreatType);
            tvTimestamp = itemView.findViewById(R.id.tvTimestamp);
            tvExtChangeBadge = itemView.findViewById(R.id.tvExtChangeBadge);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_detection, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        EventLogger.LogEntry entry = entries.get(position);
        
        holder.tvFileName.setText(entry.fileName != null ? entry.fileName : "Unknown file");
        holder.tvThreatType.setText(entry.threatType);
        holder.tvResponseTime.setText(entry.responseTime + "ms");
        
        String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(entry.timestamp));
        holder.tvTimestamp.setText(timeStr);
        
        // Event Type Badge
        int badgeBg;
        String typeLabel;
        switch (entry.type) {
            case FileOperation.TYPE_WRITE:
                badgeBg = 0xFF2980b9; // Blue
                typeLabel = "WRITE";
                break;
            case FileOperation.TYPE_RENAME:
                badgeBg = 0xFFe67e22; // Orange
                typeLabel = "RENAME";
                break;
            case FileOperation.TYPE_ACCESS:
                badgeBg = 0xFF27ae60; // Green
                typeLabel = "ACCESS";
                break;
            default:
                badgeBg = 0xFF546E7A;
                typeLabel = "UNKNOWN";
        }
        holder.tvEventTypeBadge.setBackgroundColor(badgeBg);
        holder.tvEventTypeBadge.setText(typeLabel);

        // Extension Change Badge
        if (entry.hasExtensionChange) {
            holder.tvExtChangeBadge.setVisibility(View.VISIBLE);
            holder.tvExtChangeBadge.setText("📄 ." + entry.oldExt + " → ." + entry.newExt);
        } else {
            holder.tvExtChangeBadge.setVisibility(View.GONE);
        }

        // Severity Coloring
        int stripeColor;
        int threatColor;
        if (entry.threatType.contains("Honeyfile")) {
            stripeColor = 0xFFD500F9; // Purple
            threatColor = 0xFFD500F9;
        } else if (entry.threatType.contains("Confirmed")) {
            stripeColor = 0xFFFF1744; // Critical Red
            threatColor = 0xFFFF1744;
        } else if (entry.threatType.contains("Fast")) {
            stripeColor = 0xFFFF6D00; // Dangerous Orange
            threatColor = 0xFFFF6D00;
        } else if (entry.threatType.contains("Encryption")) {
            stripeColor = 0xFFFF1744; 
            threatColor = 0xFFFF1744;
        } else if (entry.threatType.contains("Targeted")) {
            stripeColor = 0xFFD500F9;
            threatColor = 0xFFD500F9;
        } else {
            stripeColor = 0xFFFFD600; // Suspicious Amber
            threatColor = 0xFFFFD600;
        }
        
        holder.vSeverityStripe.setBackgroundColor(stripeColor);
        holder.tvThreatType.setTextColor(threatColor);

        // Slide-in animation for new items
        if (position == 0) {
            TranslateAnimation animate = new TranslateAnimation(holder.itemView.getWidth(), 0, 0, 0);
            animate.setDuration(300);
            holder.itemView.startAnimation(animate);
        }

        holder.itemView.setOnLongClickListener(v -> {
            Toast.makeText(v.getContext(), "Full path: " + entry.path, Toast.LENGTH_LONG).show();
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return entries != null ? entries.size() : 0;
    }
}
