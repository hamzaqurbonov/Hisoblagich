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

    private TextView btnPlayNow;
    private View btnCreateRoom, btnJoinByCode, btnAllRooms, room204Row;
    private View navHome, navRating, navProfile;
    private TextView tvProfileInitials;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_play_main);

        fbManager = FirebaseManager.getInstance(this);

        btnPlayNow = findViewById(R.id.btnPlayNow);
        btnCreateRoom = findViewById(R.id.btnCreateRoom);
        btnJoinByCode = findViewById(R.id.btnJoinByCode);
        btnAllRooms = findViewById(R.id.btnAllRooms);
        room204Row = findViewById(R.id.room204Row);

        navHome = findViewById(R.id.navHome);
        navRating = findViewById(R.id.navRating);
        navProfile = findViewById(R.id.navProfile);
        tvProfileInitials = findViewById(R.id.tvProfileInitials);

        String userName = fbManager.getUserName();
        if (userName != null && !userName.trim().isEmpty()) {
            String initial = userName.substring(0, 1).toUpperCase(Locale.getDefault());
            if (userName.length() >= 2) {
                initial += userName.substring(1, 2).toUpperCase(Locale.getDefault());
            }
            if (tvProfileInitials != null) tvProfileInitials.setText(initial);
        }

        View btnPlayBots = findViewById(R.id.btnPlayBots);

        if (btnPlayNow != null) {
            btnPlayNow.setOnClickListener(v -> createNewRoomAndLaunch());
        }

        if (btnPlayBots != null) {
            btnPlayBots.setOnClickListener(v -> {
                Intent intent = new Intent(PlayMainActivity.this, GameActivity.class);
                intent.putExtra("IS_ONLINE", false);
                startActivity(intent);
            });
        }

        if (btnCreateRoom != null) {
            btnCreateRoom.setOnClickListener(v -> createNewRoomAndLaunch());
        }

        if (btnJoinByCode != null) {
            btnJoinByCode.setOnClickListener(v -> showJoinByCodeDialog());
        }

        if (room204Row != null) {
            room204Row.setOnClickListener(v -> launchRoomWithCode("204891"));
        }

        if (btnAllRooms != null) {
            btnAllRooms.setOnClickListener(v -> showJoinByCodeDialog());
        }

        if (navHome != null) {
            navHome.setOnClickListener(v -> finish());
        }

        if (navRating != null) {
            navRating.setOnClickListener(v -> {
                finish();
            });
        }
    }

    private void createNewRoomAndLaunch() {
        String randomCode = String.format(Locale.US, "%06d", new Random().nextInt(1000000));
        launchRoomWithCode(randomCode);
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
