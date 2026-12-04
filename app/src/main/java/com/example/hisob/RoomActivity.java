package com.example.hisob;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RoomActivity extends AppCompatActivity {
    private FirebaseManager fbManager;
    private ValueEventListener roomListener;

    private View btnBack;
    private TextView tvRoomCode, btnCopyRoomCode, btnStartGame, tvPlayersCount;
    private View btnInviteSeat, seatHost, seatGuest, emptySeatFour;
    private String roomCode = "204891";

    private boolean isHost = false;
    private boolean isMyReady = false;
    private boolean isGameStarted = false;

    public static class RoomPlayer {
        public String name;
        public String uid;
        public boolean isHost;
        public boolean isReady;
        public int seatIndex;

        public RoomPlayer(String name, String uid, boolean isHost, boolean isReady, int seatIndex) {
            this.name = name;
            this.uid = uid;
            this.isHost = isHost;
            this.isReady = isReady;
            this.seatIndex = seatIndex;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_room);

        fbManager = FirebaseManager.getInstance(this);

        if (getIntent() != null && getIntent().hasExtra("ROOM_CODE")) {
            String extraCode = getIntent().getStringExtra("ROOM_CODE");
            if (extraCode != null && !extraCode.trim().isEmpty()) {
                roomCode = extraCode;
            }
        }

        btnBack = findViewById(R.id.btnBack);
        tvRoomCode = findViewById(R.id.tvRoomCode);
        btnCopyRoomCode = findViewById(R.id.btnCopyRoomCode);
        btnStartGame = findViewById(R.id.btnStartGame);
        tvPlayersCount = findViewById(R.id.tvPlayersCount);

        btnInviteSeat = findViewById(R.id.btnInviteSeat);
        seatHost = findViewById(R.id.seatHost);
        seatGuest = findViewById(R.id.seatGuest);
        emptySeatFour = findViewById(R.id.emptySeatFour);

        if (tvRoomCode != null) {
            tvRoomCode.setText(roomCode);
        }

        String myName = fbManager.getUserName();
        if (myName == null || myName.trim().isEmpty()) myName = "Сиз";

        // Register/Join Online Room in Firebase
        final String playerName = myName;
        fbManager.joinOnlineRoom(roomCode, playerName, new FirebaseManager.OnOnlineRoomJoinedListener() {
            @Override
            public void onSuccess(String code) {
                startRoomRealtimeSync();
            }

            @Override
            public void onError(String message) {
                fbManager.createOnlineRoom(roomCode, playerName, new FirebaseManager.OnOnlineRoomCreatedListener() {
                    @Override
                    public void onSuccess(String code) {
                        isHost = true;
                        startRoomRealtimeSync();
                    }

                    @Override
                    public void onError(String msg) {
                        Toast.makeText(RoomActivity.this, "Хонага уланишда хатолик: " + msg, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                if (isHost) {
                    new AlertDialog.Builder(this)
                            .setTitle("⚠️ Хонани Ёпиш")
                            .setMessage("Хона эгаси сифатида хонани ёпмоқчимисиз? (Барча ўйинчилар чиқариб юборилади)")
                            .setPositiveButton("Ҳа, ёпиш", (d, w) -> {
                                fbManager.closeOnlineRoomByHost(roomCode);
                                finish();
                            })
                            .setNegativeButton("Йўқ", null)
                            .show();
                } else {
                    fbManager.leaveOnlineRoom(roomCode, fbManager.getUserName());
                    finish();
                }
            });
        }

        if (btnCopyRoomCode != null) {
            btnCopyRoomCode.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("RoomCode", roomCode);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(clip);
                }
                Toast.makeText(this, "Хона коди нусхаланди: " + roomCode, Toast.LENGTH_SHORT).show();
            });
        }

        if (btnInviteSeat != null) {
            btnInviteSeat.setOnClickListener(v -> {
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/plain");
                shareIntent.putExtra(Intent.EXTRA_TEXT, "🃏 \"108 Online\" ўйинига таклиф этаман! Хона коди: " + roomCode);
                startActivity(Intent.createChooser(shareIntent, "Дўстларни таклиф қилиш"));
            });
        }

        if (btnStartGame != null) {
            btnStartGame.setOnClickListener(v -> {
                if (isHost) {
                    fbManager.startOnlineGame(roomCode);
                } else {
                    isMyReady = !isMyReady;
                    fbManager.setPlayerReadyStatus(roomCode, isMyReady);
                    btnStartGame.setText(isMyReady ? "Тайёрсиз (Кутилмоқда)" : "Тайёрман");
                }
            });
        }
    }

    private void startRoomRealtimeSync() {
        roomListener = fbManager.listenToOnlineRoom(roomCode, roomSnapshot -> {
            if (!roomSnapshot.exists()) return;

            String status = roomSnapshot.child("status").getValue(String.class);

            if ("closed".equals(status)) {
                Toast.makeText(RoomActivity.this, "⚠️ Хона эгаси томонидан хона ёпилди!", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }

            if ("playing".equals(status) && !isGameStarted) {
                isGameStarted = true;
                Intent intent = new Intent(RoomActivity.this, GameActivity.class);
                intent.putExtra("ROOM_CODE", roomCode);
                intent.putExtra("IS_ONLINE", true);
                startActivity(intent);
                finish();
                return;
            }

            String myUid = fbManager.getCurrentUserId();
            String hostUid = roomSnapshot.child("hostUid").getValue(String.class);
            isHost = myUid.equals(hostUid);

            DataSnapshot playersSnap = roomSnapshot.child("players");
            List<RoomPlayer> joinedPlayers = new ArrayList<>();

            boolean allGuestsReady = true;

            for (DataSnapshot pChild : playersSnap.getChildren()) {
                String name = pChild.child("name").getValue(String.class);
                String uid = pChild.child("uid").getValue(String.class);
                Boolean pIsHost = pChild.child("isHost").getValue(Boolean.class);
                Boolean pIsReady = pChild.child("isReady").getValue(Boolean.class);
                Long seat = pChild.child("seatIndex").getValue(Long.class);

                boolean bHost = pIsHost != null && pIsHost;
                boolean bReady = pIsReady != null && pIsReady;
                int seatIdx = seat != null ? seat.intValue() : 0;

                if (uid != null && name != null) {
                    joinedPlayers.add(new RoomPlayer(name, uid, bHost, bReady, seatIdx));
                    if (!bHost && !bReady) {
                        allGuestsReady = false;
                    }
                }
            }

            if (tvPlayersCount != null) {
                tvPlayersCount.setText(joinedPlayers.size() + " / 4 жой банд");
            }

            renderSeats(joinedPlayers);

            if (btnStartGame != null) {
                if (isHost) {
                    btnStartGame.setText("Ўйинни бошлаш");
                    btnStartGame.setEnabled(!joinedPlayers.isEmpty() && allGuestsReady);
                } else {
                    RoomPlayer me = null;
                    for (RoomPlayer rp : joinedPlayers) {
                        if (rp.uid.equals(myUid)) {
                            me = rp;
                            break;
                        }
                    }
                    if (me != null) {
                        isMyReady = me.isReady;
                        btnStartGame.setText(isMyReady ? "Тайёрсиз (Кутилмоқда)" : "Тайёрман");
                    }
                }
            }
        });
    }

    private void renderSeats(List<RoomPlayer> joinedPlayers) {
        // Seat 0: Host
        RoomPlayer hostPlayer = null;
        RoomPlayer guestPlayer1 = null;
        RoomPlayer guestPlayer2 = null;

        for (RoomPlayer p : joinedPlayers) {
            if (p.isHost) {
                hostPlayer = p;
            } else if (guestPlayer1 == null) {
                guestPlayer1 = p;
            } else if (guestPlayer2 == null) {
                guestPlayer2 = p;
            }
        }

        // Render Host Seat
        if (seatHost != null) {
            TextView tvInitials = seatHost.findViewById(R.id.playerInitials);
            TextView tvName = seatHost.findViewById(R.id.playerName);
            TextView tvStatus = seatHost.findViewById(R.id.playerStatus);

            if (hostPlayer != null) {
                if (tvName != null) tvName.setText(hostPlayer.name);
                if (tvStatus != null) tvStatus.setText("● Хона эгаси");
                if (tvInitials != null) {
                    String init = hostPlayer.name.substring(0, 1).toUpperCase(Locale.getDefault());
                    if (hostPlayer.name.length() >= 2) init += hostPlayer.name.substring(1, 2).toUpperCase(Locale.getDefault());
                    tvInitials.setText(init);
                }
            }
        }

        // Render Guest 1 Seat
        if (seatGuest != null) {
            TextView tvInitials = seatGuest.findViewById(R.id.playerInitials);
            TextView tvName = seatGuest.findViewById(R.id.playerName);
            TextView tvStatus = seatGuest.findViewById(R.id.playerStatus);

            if (guestPlayer1 != null) {
                if (tvName != null) tvName.setText(guestPlayer1.name);
                if (tvStatus != null) tvStatus.setText(guestPlayer1.isReady ? "● Тайёр" : "○ Кутилмоқда");
                if (tvInitials != null) {
                    String init = guestPlayer1.name.substring(0, 1).toUpperCase(Locale.getDefault());
                    if (guestPlayer1.name.length() >= 2) init += guestPlayer1.name.substring(1, 2).toUpperCase(Locale.getDefault());
                    tvInitials.setText(init);
                }
            } else {
                if (tvName != null) tvName.setText("Бўш жой");
                if (tvStatus != null) tvStatus.setText("○ Дўстингизни таклиф қилинг");
                if (tvInitials != null) tvInitials.setText("+");
            }
        }

        // Render Guest 2 Seat inside emptySeatFour layout container if needed
        if (emptySeatFour != null) {
            TextView tvName = emptySeatFour.findViewById(R.id.playerName);
            TextView tvStatus = emptySeatFour.findViewById(R.id.playerStatus);
            if (guestPlayer2 != null) {
                if (tvName != null) tvName.setText(guestPlayer2.name);
                if (tvStatus != null) tvStatus.setText(guestPlayer2.isReady ? "● Тайёр" : "○ Кутилмоқда");
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (roomListener != null) {
            fbManager.removeOnlineRoomListener(roomCode, roomListener);
        }
    }
}
