package com.example.ransomwaredetector;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class ProcessAdapter extends RecyclerView.Adapter<ProcessAdapter.ViewHolder> {
    private List<ProcessProfile> profiles;

    public ProcessAdapter(List<ProcessProfile> profiles) {
        this.profiles = profiles;
    }

    public void update(List<ProcessProfile> newProfiles) {
        this.profiles = newProfiles;
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvPid, tvRiskLevel, tvWriteCount, tvRenameCount,
                 tvSensitiveAccess, tvTrustScore, tvOsLabel;
        View vRiskStripe;

        public ViewHolder(View itemView) {
            super(itemView);
            tvPid = itemView.findViewById(R.id.tvProcessPid);
            tvRiskLevel = itemView.findViewById(R.id.tvProcessRisk);
            tvWriteCount = itemView.findViewById(R.id.tvProcessWrites);
            tvRenameCount = itemView.findViewById(R.id.tvProcessRenames);
            tvSensitiveAccess = itemView.findViewById(R.id.tvProcessSensitive);
            tvTrustScore = itemView.findViewById(R.id.tvProcessTrustScore);
            tvOsLabel = itemView.findViewById(R.id.tvProcessOsLabel);
            vRiskStripe = itemView.findViewById(R.id.vProcessRiskStripe);
        }
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_process, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        ProcessProfile p = profiles.get(position);
        h.tvPid.setText("PID: " + p.pid + "  " + p.processName);
        h.tvRiskLevel.setText(p.riskLevel);
        h.tvWriteCount.setText("W:" + p.writeCount);
        h.tvRenameCount.setText("R:" + p.renameCount);
        h.tvSensitiveAccess.setText("Sens:" + p.sensitiveAccess);
        h.tvTrustScore.setText("Score: " + (int)p.trustScore);
        h.tvOsLabel.setText("OS: Process Management · Trust Score Engine");

        int stripeColor;
        switch (p.riskLevel) {
            case "CRITICAL":   stripeColor = 0xFFFF1744; break;
            case "DANGEROUS":  stripeColor = 0xFFFF5722; break;
            case "SUSPICIOUS": stripeColor = 0xFFFFB300; break;
            default:           stripeColor = 0xFF00F5A0; break;
        }
        h.vRiskStripe.setBackgroundColor(stripeColor);
        h.tvRiskLevel.setTextColor(stripeColor);
    }

    @Override public int getItemCount() { return profiles != null ? profiles.size() : 0; }
}
