package com.example.hisob;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class ResultActivity extends AppCompatActivity {
    private FirebaseManager fbManager;

    private View btnCloseResult;
    private TextView tvMyScore, tvWinnerName;
    private TextView btnReplay, btnBackHome;

    private String roomCode = "204891";
    private boolean isOnlineMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);

        fbManager = FirebaseManager.getInstance(this);

        String winnerName = "Ғолиб";
        String resultDetails = "";

        if (getIntent() != null) {
            if (getIntent().hasExtra("ROOM_CODE")) {
                String extraCode = getIntent().getStringExtra("ROOM_CODE");
                if (extraCode != null && !extraCode.trim().isEmpty()) {
                    roomCode = extraCode;
                }
            }
            isOnlineMode = getIntent().getBooleanExtra("IS_ONLINE", false);
            if (getIntent().hasExtra("WINNER_NAME")) {
                String wName = getIntent().getStringExtra("WINNER_NAME");
                if (wName != null && !wName.isEmpty()) winnerName = wName;
            }
            if (getIntent().hasExtra("RESULT_DETAILS")) {
                String details = getIntent().getStringExtra("RESULT_DETAILS");
                if (details != null) resultDetails = details;
            }
        }

        btnCloseResult = findViewById(R.id.btnCloseResult);
        tvMyScore = findViewById(R.id.tvMyScore);
        tvWinnerName = findViewById(R.id.tvWinnerName);

        btnReplay = findViewById(R.id.btnReplay);
        btnBackHome = findViewById(R.id.btnBackHome);

        if (tvWinnerName != null) {
            tvWinnerName.setText(winnerName);
        }

        if (tvMyScore != null && !resultDetails.isEmpty()) {
            tvMyScore.setTextSize(14);
            tvMyScore.setText(resultDetails);
        }

        if (btnCloseResult != null) {
            btnCloseResult.setOnClickListener(v -> finish());
        }

        if (btnBackHome != null) {
            btnBackHome.setOnClickListener(v -> finish());
        }

        if (btnReplay != null) {
            btnReplay.setOnClickListener(v -> {
                Intent intent = new Intent(ResultActivity.this, GameActivity.class);
                intent.putExtra("ROOM_CODE", roomCode);
                intent.putExtra("IS_ONLINE", isOnlineMode);
                startActivity(intent);
                finish();
            });
        }
    }
}
