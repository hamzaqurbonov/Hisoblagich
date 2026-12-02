package com.example.hisob;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class StatAdapter extends RecyclerView.Adapter<StatAdapter.StatViewHolder> {
    private List<StatModel> statList;

    public StatAdapter(List<StatModel> statList) {
        this.statList = statList;
        computeTeamShares();
    }

    private void computeTeamShares() {
        if (statList == null || statList.isEmpty()) return;

        int teamTotalRankScore = 0;
        int teamTotalPoints = 0;
        int count = statList.size();

        for (StatModel s : statList) {
            teamTotalRankScore += s.getWeightedRankScore();
            teamTotalPoints += s.getTotalPoints();
        }

        double sumInvertedPointsWeights = 0.0;
        for (StatModel s : statList) {
            if (teamTotalPoints > 0 && count > 1) {
                double weight = teamTotalPoints - s.getTotalPoints();
                if (weight < 0) weight = 0;
                sumInvertedPointsWeights += weight;
            }
        }

        for (StatModel s : statList) {
            double rankShare = 0.0;
            if (teamTotalRankScore > 0) {
                rankShare = ((double) s.getWeightedRankScore() / teamTotalRankScore) * 100.0;
            }

            double scoreShare = 0.0;
            if (sumInvertedPointsWeights > 0.0) {
                double weight = teamTotalPoints - s.getTotalPoints();
                if (weight < 0) weight = 0;
                scoreShare = (weight / sumInvertedPointsWeights) * 100.0;
            }

            double totalShare;
            if (teamTotalRankScore > 0 && sumInvertedPointsWeights > 0.0) {
                totalShare = 0.5 * rankShare + 0.5 * scoreShare;
            } else if (teamTotalRankScore > 0) {
                totalShare = rankShare;
            } else if (sumInvertedPointsWeights > 0.0) {
                totalShare = scoreShare;
            } else {
                totalShare = count > 0 ? (100.0 / count) : 0.0;
            }

            s.setRankSharePercent(rankShare);
            s.setScoreSharePercent(scoreShare);
            s.setTotalTeamSharePercent(totalShare);
        }

        // Sort leaderboard by Total Team Share % descending (highest % at top)
        statList.sort((s1, s2) -> Double.compare(s2.getTotalTeamSharePercent(), s1.getTotalTeamSharePercent()));
    }

    @NonNull
    @Override
    public StatViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stat, parent, false);
        return new StatViewHolder(view);
    }

    @SuppressLint("SetTextI18n")
    @Override
    public void onBindViewHolder(@NonNull StatViewHolder holder, int position) {
        StatModel stat = statList.get(position);

        int totalPercent = (int) Math.round(stat.getTotalTeamSharePercent());
        int rankPercent = (int) Math.round(stat.getRankSharePercent());
        int scorePercent = (int) Math.round(stat.getScoreSharePercent());

        holder.tvName.setText((position + 1) + ". " + stat.getName());
        holder.tvWinRate.setText(totalPercent + "% Улуши");
        holder.tvShareBreakdown.setText("Ўрин: " + rankPercent + "% | Балл: " + scorePercent + "%");

        holder.tvGames.setText("🎮 Ўйин: " + stat.getGamesPlayed());
        holder.tvWins.setText("🏆 Ғалаба: " + stat.getWins());
        holder.tvRank.setText("🥇 Ўринлар: " + stat.getRankBreakdownStr());
        holder.tv107.setText("🌟 107: " + stat.getTimes107());
        holder.tv77.setText("💣 (7): " + stat.getTimes77());
        holder.tvPoints.setText("📊 Ҳисоб: " + stat.getTotalPoints());
    }

    @Override
    public int getItemCount() {
        return statList != null ? statList.size() : 0;
    }

    public static class StatViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvWinRate, tvShareBreakdown, tvGames, tvWins, tvRank, tv107, tv77, tvPoints;

        public StatViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvStatName);
            tvWinRate = itemView.findViewById(R.id.tvWinRate);
            tvShareBreakdown = itemView.findViewById(R.id.tvShareBreakdown);
            tvGames = itemView.findViewById(R.id.tvStatGames);
            tvWins = itemView.findViewById(R.id.tvStatWins);
            tvRank = itemView.findViewById(R.id.tvStatRank);
            tv107 = itemView.findViewById(R.id.tvStat107);
            tv77 = itemView.findViewById(R.id.tvStat77);
            tvPoints = itemView.findViewById(R.id.tvStatPoints);
        }
    }
}
