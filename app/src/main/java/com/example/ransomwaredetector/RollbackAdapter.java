package com.example.ransomwaredetector;

import android.view.*;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.*;
import java.util.List;

public class RollbackAdapter extends RecyclerView.Adapter<RollbackAdapter.ViewHolder> {
    private List<String> entries;

    public RollbackAdapter(List<String> entries) { this.entries = entries; }

    public void update(List<String> newEntries) {
        this.entries = newEntries;
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvEntry;
        public ViewHolder(View v) {
            super(v);
            tvEntry = v.findViewById(android.R.id.text1);
        }
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_1, parent, false);
        TextView tv = v.findViewById(android.R.id.text1);
        tv.setTextColor(0xFF00F5A0);
        tv.setTextSize(11);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int pos) {
        h.tvEntry.setText(entries.get(pos));
    }

    @Override public int getItemCount() { return entries != null ? entries.size() : 0; }
}
