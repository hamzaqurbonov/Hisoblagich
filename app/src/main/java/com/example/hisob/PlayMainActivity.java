package com.example.hisob;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;
import java.util.Random;

public class PlayMainActivity extends AppCompatActivity {
    private FirebaseManager fbManager;

    private View btnPlayBots;
    private View btnJoinByCode;
    private View navHome;
    private TextView tvProfileInitials;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_play_main);

        fbManager = FirebaseManager.getInstance(this);

        btnPlayBots = findViewById(R.id.btnPlayBots);
        btnJoinByCode = findViewById(R.id.btnJoinByCode);
        navHome = findViewById(R.id.navHome);
        tvProfileInitials = findViewById(R.id.tvProfileInitials);

        String userName = fbManager.getUserName();
        if (userName != null && !userName.trim().isEmpty()) {
            String initial = userName.substring(0, 1).toUpperCase(Locale.getDefault());
            if (userName.length() >= 2) {
                initial += userName.substring(1, 2).toUpperCase(Locale.getDefault());
            }
            if (tvProfileInitials != null) tvProfileInitials.setText(initial);
        }

        // 1. Ботлар билан ўйнаш (Оффлайн)
        if (btnPlayBots != null) {
            btnPlayBots.setOnClickListener(v -> {
                Intent intent = new Intent(PlayMainActivity.this, GameActivity.class);
                intent.putExtra("IS_ONLINE", false);
                startActivity(intent);
            });
        }

        // 2. Онлайн (Код орқали хона яратиш ёки қўшилиш)
        if (btnJoinByCode != null) {
            btnJoinByCode.setOnClickListener(v -> showOnlineOptionsDialog());
        }

        if (navHome != null) {
            navHome.setOnClickListener(v -> finish());
        }
    }

    private void showOnlineOptionsDialog() {
        String[] options = {"✨ Янги хона яратиш", "🔑 Код киритиб қўшилиш"};
        new AlertDialog.Builder(this)
                .setTitle("🌐 Онлайн Мультиплеер")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        String randomCode = String.format(Locale.US, "%06d", new Random().nextInt(1000000));
                        launchRoomWithCode(randomCode);
                    } else {
                        showJoinByCodeDialog();
                    }
                })
                .setNegativeButton("Бекор қилиш", null)
                .show();
    }

    private void launchRoomWithCode(String roomCode) {
        Intent intent = new Intent(PlayMainActivity.this, RoomActivity.class);
        intent.putExtra("ROOM_CODE", roomCode);
        startActivity(intent);
    }

    private void showJoinByCodeDialog() {
        EditText input = new EditText(this);
        input.setHint("6 хонали код (масалан: 204891)");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setPadding(32, 24, 32, 24);

        new AlertDialog.Builder(this)
                .setTitle("🔑 Хонага Қўшилиш")
                .setMessage("Хона кодини киритинг:")
                .setView(input)
                .setPositiveButton("Қўшилиш", (dialog, which) -> {
                    String code = input.getText().toString().trim();
                    if (code.length() == 6) {
                        launchRoomWithCode(code);
                    } else {
                        Toast.makeText(this, "6 хонали код киритинг!", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Бекор қилиш", null)
                .show();
    }
}
