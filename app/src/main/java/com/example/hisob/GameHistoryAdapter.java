package com.example.hisob;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class GameHistoryAdapter extends RecyclerView.Adapter<GameHistoryAdapter.HistoryViewHolder> {
    private final List<GameHistoryModel> originalList;
    private final List<GameHistoryModel> filteredList;

    public static final int PAGE_SIZE = 10;
    private int currentPage = 1;

    public interface OnPageChangeListener {
        void onPageChanged(int currentPage, int totalPages);
    }

    private OnPageChangeListener pageChangeListener;

    public void setOnPageChangeListener(OnPageChangeListener listener) {
        this.pageChangeListener = listener;
        notifyPageChanged();
    }

    public GameHistoryAdapter(List<GameHistoryModel> historyList) {
        this.originalList = historyList != null ? new ArrayList<>(historyList) : new ArrayList<>();
        this.filteredList = historyList != null ? new ArrayList<>(historyList) : new ArrayList<>();
        this.currentPage = 1;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getTotalPages() {
        if (filteredList.isEmpty()) return 1;
        return (int) Math.ceil((double) filteredList.size() / PAGE_SIZE);
    }

    public boolean setPage(int page) {
        int total = getTotalPages();
        if (page >= 1 && page <= total && page != currentPage) {
            currentPage = page;
            notifyDataSetChanged();
            notifyPageChanged();
            return true;
        }
        return false;
    }

    public boolean nextPage() {
        if (currentPage < getTotalPages()) {
            currentPage++;
            notifyDataSetChanged();
            notifyPageChanged();
            return true;
        }
        return false;
    }

    public boolean prevPage() {
        if (currentPage > 1) {
            currentPage--;
            notifyDataSetChanged();
            notifyPageChanged();
            return true;
        }
        return false;
    }

    private void notifyPageChanged() {
        if (pageChangeListener != null) {
            pageChangeListener.onPageChanged(currentPage, getTotalPages());
        }
    }

    public void filter(String query, String timeFilter) {
        filteredList.clear();
        String cleanQuery = query != null ? query.trim().toLowerCase(Locale.getDefault()) : "";

        String todayStr = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date());
        String monthStr = new SimpleDateFormat(".MM.yyyy", Locale.getDefault()).format(new Date());

        for (GameHistoryModel item : originalList) {
            boolean matchesTime = true;
            if ("today".equals(timeFilter)) {
                matchesTime = item.getDateStr() != null && item.getDateStr().contains(todayStr);
            } else if ("month".equals(timeFilter)) {
                matchesTime = item.getDateStr() != null && item.getDateStr().contains(monthStr);
            }

            if (!matchesTime) continue;

            if (cleanQuery.isEmpty()) {
                filteredList.add(item);
            } else {
                String date = item.getDateStr() != null ? item.getDateStr().toLowerCase(Locale.getDefault()) : "";
                String winner = item.getWinnerName() != null ? item.getWinnerName().toLowerCase(Locale.getDefault()) : "";
                String details = item.getDetails() != null ? item.getDetails().toLowerCase(Locale.getDefault()) : "";

                if (date.contains(cleanQuery) || winner.contains(cleanQuery) || details.contains(cleanQuery)) {
                    filteredList.add(item);
                }
            }
        }

        currentPage = 1;
        notifyDataSetChanged();
        notifyPageChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_game_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @SuppressLint("SetTextI18n")
    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        int startIndex = (currentPage - 1) * PAGE_SIZE;
        int actualIndex = startIndex + position;

        if (actualIndex < filteredList.size()) {
            GameHistoryModel item = filteredList.get(actualIndex);
            holder.tvHistDate.setText(item.getDateStr());
            holder.tvHistWinner.setText("Ғолиб: " + item.getWinnerName());
            holder.tvHistDetails.setText(item.getDetails());
        }
    }

    @Override
    public int getItemCount() {
        if (filteredList.isEmpty()) return 0;
        int startIndex = (currentPage - 1) * PAGE_SIZE;
        int remaining = filteredList.size() - startIndex;
        return Math.max(0, Math.min(PAGE_SIZE, remaining));
    }

    public static class HistoryViewHolder extends RecyclerView.ViewHolder {
        TextView tvHistDate, tvHistWinner, tvHistDetails;

        public HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvHistDate = itemView.findViewById(R.id.tvHistDate);
            tvHistWinner = itemView.findViewById(R.id.tvHistWinner);
            tvHistDetails = itemView.findViewById(R.id.tvHistDetails);
        }
    }
}
