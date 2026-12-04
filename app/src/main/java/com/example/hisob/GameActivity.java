package com.example.hisob;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class GameActivity extends AppCompatActivity {
    private FirebaseManager fbManager;
    private ValueEventListener onlineMatchListener;
    private ValueEventListener roomOnlineListener;

    private View btnExitGame;
    private TextView tvGameTimer, tvTurnStatus, tvHandCardCount, tvDeckCount;
    private TextView btnDrawCard, btnPlayCard;
    private LinearLayout handCardsContainer;

    // Opponents UI
    private TextView tvTopOpponentName, tvTopOpponentCardCount, tvTopOpponentAvatar;
    private TextView tvLeftOpponentName, tvLeftOpponentCardCount, tvLeftOpponentAvatar;
    private TextView tvRightOpponentName, tvRightOpponentCardCount, tvRightOpponentAvatar;

    private CountDownTimer countDownTimer;
    private final Handler botHandler = new Handler(Looper.getMainLooper());

    private int selectedCardIndex = -1;
    private String roomCode = "204891";
    private boolean isOnlineMode = false;
    private boolean isHost = false;
    private boolean isMatchInitialized = false;

    private String currentTurnUid = "";

    public static class CardItem {
        public String rank;
        public String suit;
        public boolean isRed;
        public int pointValue;

        public CardItem(String rank, String suit, boolean isRed, int pointValue) {
            this.rank = rank;
            this.suit = suit;
            this.isRed = isRed;
            this.pointValue = pointValue;
        }

        public String getDisplayName() {
            return rank + suit;
        }

        public String serialize() {
            return rank + ":" + suit + ":" + (isRed ? "1" : "0") + ":" + pointValue;
        }

        public static CardItem deserialize(String str) {
            if (str == null || str.trim().isEmpty()) return null;
            String[] parts = str.split(":");
            if (parts.length >= 4) {
                return new CardItem(parts[0], parts[1], "1".equals(parts[2]), Integer.parseInt(parts[3]));
            }
            return null;
        }
    }

    public static class PlayerState {
        public String name;
        public String initials;
        public String uid;
        public boolean isBot;
        public List<CardItem> hand = new ArrayList<>();
        public int roundScore = 0;
        public int totalScore = 0;

        public PlayerState(String name, String initials, String uid, boolean isBot) {
            this.name = name;
            this.initials = initials;
            this.uid = uid;
            this.isBot = isBot;
        }
    }

    private final List<PlayerState> players = new ArrayList<>();
    private final List<CardItem> deck = new ArrayList<>();
    private final List<CardItem> discardPile = new ArrayList<>();

    private String activeSuit = "";
    private String activeRank = "";
    private int pendingDrawPenalty = 0;
    private boolean mustCoverEight = false;
    private boolean hasDrawnThisTurn = false;
    private int dealerIndex = 0;
    private int currentTurn = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game);

        fbManager = FirebaseManager.getInstance(this);

        if (getIntent() != null) {
            if (getIntent().hasExtra("ROOM_CODE")) {
                String extraCode = getIntent().getStringExtra("ROOM_CODE");
                if (extraCode != null && !extraCode.trim().isEmpty()) {
                    roomCode = extraCode;
                }
            }
            isOnlineMode = getIntent().getBooleanExtra("IS_ONLINE", false);
        }

        btnExitGame = findViewById(R.id.btnExitGame);
        tvGameTimer = findViewById(R.id.tvGameTimer);
        tvTurnStatus = findViewById(R.id.tvTurnStatus);
        tvHandCardCount = findViewById(R.id.tvHandCardCount);
        tvDeckCount = findViewById(R.id.tvDeckCount);
        btnDrawCard = findViewById(R.id.btnDrawCard);
        btnPlayCard = findViewById(R.id.btnPlayCard);
        handCardsContainer = findViewById(R.id.handCardsContainer);

        tvTopOpponentName = findViewById(R.id.tvTopOpponentName);
        tvTopOpponentCardCount = findViewById(R.id.tvTopOpponentCardCount);
        tvTopOpponentAvatar = findViewById(R.id.tvTopOpponentAvatar);

        tvLeftOpponentName = findViewById(R.id.tvLeftOpponentName);
        tvLeftOpponentCardCount = findViewById(R.id.tvLeftOpponentCardCount);
        tvLeftOpponentAvatar = findViewById(R.id.tvLeftOpponentAvatar);

        tvRightOpponentName = findViewById(R.id.tvRightOpponentName);
        tvRightOpponentCardCount = findViewById(R.id.tvRightOpponentCardCount);
        tvRightOpponentAvatar = findViewById(R.id.tvRightOpponentAvatar);

        initPlayers();

        if (isOnlineMode) {
            listenToOnlineRealHumanPlayers();
        } else {
            startNewRound();
        }

        if (btnExitGame != null) {
            btnExitGame.setOnClickListener(v -> {
                if (isOnlineMode) {
                    fbManager.leaveOnlineRoom(roomCode, fbManager.getUserName());
                    Toast.makeText(this, "Хонадан чиқдингиз", Toast.LENGTH_SHORT).show();
                }
                finish();
            });
        }

        if (btnDrawCard != null) {
            btnDrawCard.setOnClickListener(v -> {
                if (isOnlineMode) {
                    String myUid = fbManager.getCurrentUserId();
                    if (!myUid.equals(currentTurnUid)) {
                        Toast.makeText(this, "Ҳозир дўстингизнинг навбати!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                } else if (currentTurn != 0) {
                    Toast.makeText(this, "Ҳозир Ботнинг навбати!", Toast.LENGTH_SHORT).show();
                    return;
                }
                userDrawCardAction();
            });
        }

        if (btnPlayCard != null) {
            btnPlayCard.setOnClickListener(v -> {
                if (isOnlineMode) {
                    String myUid = fbManager.getCurrentUserId();
                    if (!myUid.equals(currentTurnUid)) {
                        Toast.makeText(this, "Ҳозир дўстингизнинг навбати!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                } else if (currentTurn != 0) {
                    Toast.makeText(this, "Ҳозир Ботнинг навбати!", Toast.LENGTH_SHORT).show();
                    return;
                }
                userPlayCardAction();
            });
        }
    }

    private void listenToOnlineRealHumanPlayers() {
        roomOnlineListener = fbManager.listenToOnlineRoom(roomCode, roomSnapshot -> {
            if (!roomSnapshot.exists()) return;

            String status = roomSnapshot.child("status").getValue(String.class);
            if ("closed".equals(status)) {
                Toast.makeText(GameActivity.this, "⚠️ Хона эгаси томонидан ўйин тугатилди!", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }

            String myUid = fbManager.getCurrentUserId();
            String hostUid = roomSnapshot.child("hostUid").getValue(String.class);
            isHost = myUid.equals(hostUid);

            DataSnapshot playersSnap = roomSnapshot.child("players");
            List<PlayerState> onlineJoined = new ArrayList<>();

            List<DataSnapshot> pList = new ArrayList<>();
            for (DataSnapshot pChild : playersSnap.getChildren()) {
                pList.add(pChild);
            }
            Collections.sort(pList, (o1, o2) -> {
                Long s1 = o1.child("seatIndex").getValue(Long.class);
                Long s2 = o2.child("seatIndex").getValue(Long.class);
                int i1 = s1 != null ? s1.intValue() : 0;
                int i2 = s2 != null ? s2.intValue() : 0;
                return Integer.compare(i1, i2);
            });

            for (DataSnapshot pChild : pList) {
                String name = pChild.child("name").getValue(String.class);
                String uid = pChild.child("uid").getValue(String.class);
                if (name != null && uid != null) {
                    String init = name.length() >= 2 ? name.substring(0, 2).toUpperCase(Locale.getDefault()) : name.substring(0, 1).toUpperCase(Locale.getDefault());
                    onlineJoined.add(new PlayerState(name, init, uid, false));
                }
            }

            if (!onlineJoined.isEmpty()) {
                int myOldIdx = getMyPlayerIndex();
                List<CardItem> savedMyHand = new ArrayList<>();
                if (myOldIdx >= 0 && myOldIdx < players.size()) {
                    savedMyHand.addAll(players.get(myOldIdx).hand);
                }

                players.clear();
                players.addAll(onlineJoined);

                int myNewIdx = getMyPlayerIndex();
                if (myNewIdx >= 0 && myNewIdx < players.size() && !savedMyHand.isEmpty()) {
                    players.get(myNewIdx).hand.clear();
                    players.get(myNewIdx).hand.addAll(savedMyHand);
                }

                // If Host and match not yet initialized in Firebase (or resetting for replay), Host deals cards deterministically!
                if (isHost && !isMatchInitialized) {
                    isMatchInitialized = true;
                    startNewRound();
                }

                renderUI();
            }
        });

        // Listen to Realtime Match Sync
        onlineMatchListener = fbManager.listenToOnlineMatchState(roomCode, matchSnapshot -> {
            if (!matchSnapshot.exists()) return;

            String matchStatus = matchSnapshot.child("matchStatus").getValue(String.class);
            if ("finished".equals(matchStatus)) {
                String winnerName = matchSnapshot.child("winnerName").getValue(String.class);
                String details = matchSnapshot.child("resultDetails").getValue(String.class);

                if (winnerName == null) winnerName = "Ғолиб";
                if (details == null) details = "";

                launchResultActivity(winnerName, details);
                return;
            }

            String activeMatchTurn = matchSnapshot.child("currentTurnUid").getValue(String.class);
            if (activeMatchTurn != null) {
                currentTurnUid = activeMatchTurn;
                for (int i = 0; i < players.size(); i++) {
                    if (players.get(i).uid.equals(currentTurnUid)) {
                        currentTurn = i;
                        break;
                    }
                }
            }

            String sSuit = matchSnapshot.child("activeSuit").getValue(String.class);
            if (sSuit != null) activeSuit = sSuit;

            String sRank = matchSnapshot.child("activeRank").getValue(String.class);
            if (sRank != null) activeRank = sRank;

            Boolean bEight = matchSnapshot.child("mustCoverEight").getValue(Boolean.class);
            if (bEight != null) mustCoverEight = bEight;

            Long lPenalty = matchSnapshot.child("pendingDrawPenalty").getValue(Long.class);
            if (lPenalty != null) pendingDrawPenalty = lPenalty.intValue();

            // Sync shared deck from Firebase
            String deckStr = matchSnapshot.child("deckSerialized").getValue(String.class);
            if (deckStr != null) {
                deck.clear();
                deck.addAll(deserializeCardList(deckStr));
            }

            // Sync top card on table
            String topRank = matchSnapshot.child("topCardRank").getValue(String.class);
            String topSuit = matchSnapshot.child("topCardSuit").getValue(String.class);
            Boolean topRed = matchSnapshot.child("topCardIsRed").getValue(Boolean.class);

            if (topRank != null && topSuit != null) {
                discardPile.clear();
                discardPile.add(new CardItem(topRank, topSuit, topRed != null && topRed, 0));
            }

            // Sync my hand cards from Firebase
            String myUid = fbManager.getCurrentUserId();
            DataSnapshot myHandSnap = matchSnapshot.child("players").child(myUid).child("handSerialized");
            if (myHandSnap.exists() && myHandSnap.getValue() != null) {
                String handStr = myHandSnap.getValue().toString();
                List<CardItem> syncedHand = deserializeCardList(handStr);
                int myIdx = getMyPlayerIndex();
                if (myIdx >= 0 && myIdx < players.size()) {
                    players.get(myIdx).hand.clear();
                    players.get(myIdx).hand.addAll(syncedHand);
                }
            }

            // Sync opponent card counts robustly
            for (int i = 0; i < players.size(); i++) {
                PlayerState opponent = players.get(i);
                if (!opponent.uid.equals(myUid)) {
                    DataSnapshot oppSnap = matchSnapshot.child("players").child(opponent.uid);
                    int c = 0;
                    if (oppSnap.hasChild("cardCount") && oppSnap.child("cardCount").getValue() != null) {
                        try {
                            c = Integer.parseInt(oppSnap.child("cardCount").getValue().toString());
                        } catch (Exception ignored) {}
                    } else if (oppSnap.hasChild("handSerialized") && oppSnap.child("handSerialized").getValue() != null) {
                        String hStr = oppSnap.child("handSerialized").getValue().toString();
                        if (hStr != null && !hStr.trim().isEmpty()) {
                            c = hStr.split(";").length;
                        }
                    }

                    if (c <= 0 && !opponent.hand.isEmpty()) {
                        c = opponent.hand.size();
                    } else if (c <= 0 && opponent.hand.isEmpty()) {
                        c = 5;
                    }

                    opponent.hand.clear();
                    for (int k = 0; k < c; k++) {
                        opponent.hand.add(new CardItem("6", "♠", false, 6));
                    }
                }
            }

            renderUI();
        });
    }

    private int getMyPlayerIndex() {
        if (!isOnlineMode) return 0;
        String myUid = fbManager.getCurrentUserId();
        for (int i = 0; i < players.size(); i++) {
            if (players.get(i).uid.equals(myUid)) {
                return i;
            }
        }
        return 0;
    }

    private void syncOnlineMatchToFirebase() {
        if (!isOnlineMode) return;
        int myIdx = getMyPlayerIndex();

        Map<String, Object> stateMap = new HashMap<>();
        stateMap.put("currentTurnUid", currentTurnUid);
        stateMap.put("activeSuit", activeSuit);
        stateMap.put("activeRank", activeRank);
        stateMap.put("mustCoverEight", mustCoverEight);
        stateMap.put("pendingDrawPenalty", pendingDrawPenalty);
        stateMap.put("deckCount", deck.size());
        stateMap.put("deckSerialized", serializeCardList(deck));

        if (!discardPile.isEmpty()) {
            CardItem top = discardPile.get(discardPile.size() - 1);
            stateMap.put("topCardRank", top.rank);
            stateMap.put("topCardSuit", top.suit);
            stateMap.put("topCardIsRed", top.isRed);
        }

        fbManager.updateOnlineMatchState(roomCode, stateMap);

        if (myIdx >= 0 && myIdx < players.size()) {
            PlayerState me = players.get(myIdx);
            fbManager.pushMyOnlineHand(roomCode, serializeCardList(me.hand), me.hand.size());
        }
    }

    private void syncInitialOnlineMatchToFirebase() {
        if (!isOnlineMode || !isHost) return;

        Map<String, Object> stateMap = new HashMap<>();
        stateMap.put("currentTurnUid", currentTurnUid);
        stateMap.put("activeSuit", activeSuit);
        stateMap.put("activeRank", activeRank);
        stateMap.put("mustCoverEight", mustCoverEight);
        stateMap.put("pendingDrawPenalty", pendingDrawPenalty);
        stateMap.put("deckCount", deck.size());
        stateMap.put("deckSerialized", serializeCardList(deck));

        if (!discardPile.isEmpty()) {
            CardItem top = discardPile.get(discardPile.size() - 1);
            stateMap.put("topCardRank", top.rank);
            stateMap.put("topCardSuit", top.suit);
            stateMap.put("topCardIsRed", top.isRed);
        }

        Map<String, Object> playersData = new HashMap<>();
        for (PlayerState p : players) {
            Map<String, Object> pMap = new HashMap<>();
            pMap.put("name", p.name);
            pMap.put("uid", p.uid);
            pMap.put("cardCount", p.hand.size());
            pMap.put("handSerialized", serializeCardList(p.hand));
            playersData.put(p.uid, pMap);
        }
        stateMap.put("players", playersData);

        fbManager.pushOnlineMatchState(roomCode, stateMap);
    }

    private static String serializeCardList(List<CardItem> list) {
        if (list == null || list.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (CardItem c : list) {
            if (sb.length() > 0) sb.append(";");
            sb.append(c.serialize());
        }
        return sb.toString();
    }

    private static List<CardItem> deserializeCardList(String str) {
        List<CardItem> list = new ArrayList<>();
        if (str == null || str.trim().isEmpty()) return list;
        String[] items = str.split(";");
        for (String item : items) {
            CardItem c = CardItem.deserialize(item);
            if (c != null) list.add(c);
        }
        return list;
    }

    private void initPlayers() {
        players.clear();
        String myName = fbManager.getUserName();
        if (myName == null || myName.trim().isEmpty()) myName = "Сиз";

        String init = "СИ";
        if (myName.length() >= 2) init = myName.substring(0, 2).toUpperCase(Locale.getDefault());

        String myUid = fbManager.getCurrentUserId();

        if (isOnlineMode) {
            // Online Mode with Real Human Players ONLY (No Bots!)
            players.add(new PlayerState(myName, init, myUid, false)); // 0: User
        } else {
            // Offline Mode with Bots
            players.add(new PlayerState(myName, init, myUid, false));    // 0: User (Bottom)
            players.add(new PlayerState("Малика", "MK", "bot_1", true)); // 1: Left Bot
            players.add(new PlayerState("Азиз", "AS", "bot_2", true));   // 2: Top Bot
            players.add(new PlayerState("Жасур", "JD", "bot_3", true));  // 3: Right Bot
        }
    }

    private void startNewRound() {
        build36Deck();
        Collections.shuffle(deck);

        int playerCount = Math.max(1, players.size());
        dealerIndex = new Random().nextInt(playerCount);
        PlayerState dealer = players.get(dealerIndex);
        Toast.makeText(this, "🎴 Карта " + dealer.name + " томонидан сузилди!", Toast.LENGTH_LONG).show();

        // Deal cards: 5 cards per player deterministically from shared deck
        for (PlayerState p : players) {
            p.hand.clear();
            for (int i = 0; i < 5; i++) {
                if (!deck.isEmpty()) {
                    p.hand.add(deck.remove(0));
                }
            }
        }

        // Flip initial center card
        discardPile.clear();
        if (!deck.isEmpty()) {
            CardItem firstCard = deck.remove(0);
            discardPile.add(firstCard);
            activeSuit = firstCard.suit;
            activeRank = firstCard.rank;

            if ("8".equals(firstCard.rank)) {
                mustCoverEight = true;
                currentTurn = dealerIndex;
                if (!players.isEmpty()) currentTurnUid = players.get(currentTurn).uid;
                Toast.makeText(this, "⚠️ Марказга 8 тушди! Карта сузувчи (" + dealer.name + ") устини ёпиши шарт!", Toast.LENGTH_LONG).show();
            } else {
                mustCoverEight = false;
                currentTurn = (dealerIndex + 1) % playerCount;
                if (!players.isEmpty()) currentTurnUid = players.get(currentTurn).uid;
            }
        }

        selectedCardIndex = -1;
        pendingDrawPenalty = 0;
        hasDrawnThisTurn = false;

        if (isOnlineMode) {
            syncInitialOnlineMatchToFirebase();
        }

        renderUI();
        startTurnTimer();
    }

    private void build36Deck() {
        deck.clear();
        String[] ranks = {"6", "7", "8", "9", "10", "J", "Q", "K", "A"};
        String[] suits = {"♠", "♥", "♦", "♣"};

        for (String s : suits) {
            boolean isRed = "♥".equals(s) || "♦".equals(s);
            for (String r : ranks) {
                int pts = 0;
                switch (r) {
                    case "A": pts = 11; break;
                    case "K": pts = 4; break;
                    case "Q": pts = 3; break;
                    case "J": pts = 2; break;
                    case "10": pts = 10; break;
                    case "9": pts = 9; break;
                    case "8": pts = 8; break;
                    case "7": pts = 7; break;
                    case "6": pts = 6; break;
                }
                deck.add(new CardItem(r, s, isRed, pts));
            }
        }
    }

    private boolean canPlayCard(CardItem card) {
        if (card == null) return false;

        if (pendingDrawPenalty > 0) {
            return "7".equals(card.rank);
        }

        if (mustCoverEight) {
            return "8".equals(card.rank) || "Q".equals(card.rank) || card.suit.equals(activeSuit);
        }

        return "Q".equals(card.rank) || card.suit.equals(activeSuit) || card.rank.equals(activeRank);
    }

    private void userDrawCardAction() {
        int myIdx = getMyPlayerIndex();

        if (pendingDrawPenalty > 0) {
            int cardsToDraw = pendingDrawPenalty;
            pendingDrawPenalty = 0;
            drawCardsForPlayer(myIdx, cardsToDraw);
            Toast.makeText(this, "Жарима! Ерга " + cardsToDraw + " та карта кўтарилди", Toast.LENGTH_SHORT).show();
            advanceTurn(1);
            return;
        }

        if (mustCoverEight) {
            drawCardsForPlayer(myIdx, 1);
            CardItem drawn = players.get(myIdx).hand.get(players.get(myIdx).hand.size() - 1);
            if (canPlayCard(drawn)) {
                Toast.makeText(this, "8 ни босадиган " + drawn.getDisplayName() + " чиқди! Уни туширинг.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "8 ни босадиган карта бўлмагунча олинади!", Toast.LENGTH_SHORT).show();
            }
            renderUI();
            if (isOnlineMode) syncOnlineMatchToFirebase();
            return;
        }

        if (hasDrawnThisTurn) {
            hasDrawnThisTurn = false;
            if (btnDrawCard != null) btnDrawCard.setText("КАРТА ОЛИШ");
            Toast.makeText(this, "Навбат қўлда ўтказилди (ПАСС)", Toast.LENGTH_SHORT).show();
            advanceTurn(1);
            return;
        }

        drawCardsForPlayer(myIdx, 1);
        hasDrawnThisTurn = true;

        if (btnDrawCard != null) {
            btnDrawCard.setText("ПАСС (Ўтказиш)");
        }

        CardItem drawn = players.get(myIdx).hand.get(players.get(myIdx).hand.size() - 1);
        if (canPlayCard(drawn)) {
            Toast.makeText(this, "Мос " + drawn.getDisplayName() + " чиқди! Юришингиз ёки ПАСС босишингиз мумкин.", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "Мос карта чиқмади. ПАСС (Ўтказиш) тугмасини босиб навбатни ўтказинг.", Toast.LENGTH_LONG).show();
        }

        renderUI();
        if (isOnlineMode) syncOnlineMatchToFirebase();
    }

    private void userPlayCardAction() {
        int myIdx = getMyPlayerIndex();

        if (selectedCardIndex < 0 || selectedCardIndex >= players.get(myIdx).hand.size()) {
            Toast.makeText(this, "Аввал юрадиган картангизни танланг!", Toast.LENGTH_SHORT).show();
            return;
        }

        CardItem card = players.get(myIdx).hand.get(selectedCardIndex);
        if (!canPlayCard(card)) {
            Toast.makeText(this, "Бу картани тушириб бўлмайди! Ранг: " + activeSuit + ", Ранги ёки рақами мос келсин.", Toast.LENGTH_SHORT).show();
            return;
        }

        players.get(myIdx).hand.remove(selectedCardIndex);
        selectedCardIndex = -1;

        executePlayCardEffects(myIdx, card);
    }

    private boolean isResultLaunched = false;

    private void launchResultActivity(String winnerName, String resultDetails) {
        if (isResultLaunched) return;
        isResultLaunched = true;

        if (countDownTimer != null) countDownTimer.cancel();

        Intent intent = new Intent(GameActivity.this, ResultActivity.class);
        intent.putExtra("ROOM_CODE", roomCode);
        intent.putExtra("IS_ONLINE", isOnlineMode);
        intent.putExtra("WINNER_NAME", winnerName);
        intent.putExtra("RESULT_DETAILS", resultDetails);
        startActivity(intent);
        finish();
    }

    private void executePlayCardEffects(int playerIdx, CardItem card) {
        discardPile.add(card);
        activeSuit = card.suit;
        activeRank = card.rank;

        if (players.get(playerIdx).hand.isEmpty()) {
            mustCoverEight = false;
            onRoundFinished(playerIdx, card);
            return;
        }

        if ("8".equals(card.rank)) {
            mustCoverEight = true;
            Toast.makeText(this, players.get(playerIdx).name + " 8 ташлади! Устини ўзи ёпиши шарт!", Toast.LENGTH_SHORT).show();
            hasDrawnThisTurn = false;
            renderUI();
            resetTurnTimer();
            if (isOnlineMode) {
                syncOnlineMatchToFirebase();
            } else if (playerIdx != 0) {
                botHandler.postDelayed(this::processBotTurn, 800);
            }
            return;
        }

        mustCoverEight = false;

        int playerCount = Math.max(1, players.size());

        if ("7".equals(card.rank)) {
            pendingDrawPenalty += 2;
            Toast.makeText(this, players.get(playerIdx).name + " 7 ташлади! (Жарима: +" + pendingDrawPenalty + " та карта)", Toast.LENGTH_SHORT).show();
            advanceTurn(1);
        } else if ("6".equals(card.rank)) {
            int prevIdx = (playerIdx + playerCount - 1) % playerCount;
            PlayerState prevPlayer = players.get(prevIdx);

            if (deck.isEmpty()) {
                recycleDiscardPileIntoDeck();
            }
            CardItem drawnCard = deck.isEmpty() ? null : deck.remove(0);

            if (isOnlineMode) {
                int myIdx = getMyPlayerIndex();
                if (prevIdx == myIdx) {
                    if (drawnCard != null) players.get(myIdx).hand.add(drawnCard);
                    fbManager.pushMyOnlineHand(roomCode, serializeCardList(players.get(myIdx).hand), players.get(myIdx).hand.size());
                } else {
                    if (drawnCard != null) {
                        fbManager.addCardToPlayerHand(roomCode, prevPlayer.uid, drawnCard.serialize());
                        prevPlayer.hand.add(new CardItem("6", "♠", false, 6));
                    }
                }
            } else {
                if (drawnCard != null) {
                    prevPlayer.hand.add(drawnCard);
                }
            }

            Toast.makeText(this, players.get(playerIdx).name + " 6 ташлади! " + prevPlayer.name + " 1 та карта олади", Toast.LENGTH_SHORT).show();
            advanceTurn(1);
        } else if ("A".equals(card.rank)) {
            int nextIdx = (playerIdx + 1) % playerCount;
            Toast.makeText(this, players.get(playerIdx).name + " Туз (A) ташлади! " + players.get(nextIdx).name + " навбати ўтказиб юборилди", Toast.LENGTH_SHORT).show();
            advanceTurn(2);
        } else if ("Q".equals(card.rank)) {
            int myIdx = getMyPlayerIndex();
            if (playerIdx == myIdx && (!isOnlineMode || fbManager.getCurrentUserId().equals(players.get(playerIdx).uid))) {
                showQueenSuitPickerDialog();
            } else {
                activeSuit = chooseBestSuitForBot(playerIdx);
                Toast.makeText(this, players.get(playerIdx).name + " Дама (Q) ташлади ва янги гулни танлади: " + activeSuit, Toast.LENGTH_SHORT).show();
                advanceTurn(1);
            }
        } else {
            advanceTurn(1);
        }
    }

    private void showQueenSuitPickerDialog() {
        String[] suits = {"♠ Пика", "♥ Чиллик", "♦ Ғишт", "♣ Каппа"};
        String[] suitSymbols = {"♠", "♥", "♦", "♣"};

        new AlertDialog.Builder(this)
                .setTitle("👑 Дама (Q) — Янги Гулни Танланг")
                .setItems(suits, (dialog, which) -> {
                    activeSuit = suitSymbols[which];
                    Toast.makeText(this, "Янги гул танланди: " + suits[which], Toast.LENGTH_SHORT).show();
                    advanceTurn(1);
                })
                .setCancelable(false)
                .show();
    }

    private String chooseBestSuitForBot(int botIdx) {
        int sp = 0, he = 0, di = 0, cl = 0;
        for (CardItem c : players.get(botIdx).hand) {
            if ("♠".equals(c.suit)) sp++;
            else if ("♥".equals(c.suit)) he++;
            else if ("♦".equals(c.suit)) di++;
            else if ("♣".equals(c.suit)) cl++;
        }
        if (sp >= he && sp >= di && sp >= cl) return "♠";
        if (he >= sp && he >= di && he >= cl) return "♥";
        if (di >= sp && di >= he && di >= cl) return "♦";
        return "♣";
    }

    private void advanceTurn(int steps) {
        hasDrawnThisTurn = false;
        if (btnDrawCard != null) btnDrawCard.setText("КАРТА ОЛИШ");

        int playerCount = Math.max(1, players.size());
        currentTurn = (currentTurn + steps) % playerCount;

        if (!players.isEmpty() && currentTurn < players.size()) {
            currentTurnUid = players.get(currentTurn).uid;
        }

        if (isOnlineMode) {
            syncOnlineMatchToFirebase();
        }

        renderUI();
        resetTurnTimer();

        int myIdx = getMyPlayerIndex();
        if (!isOnlineMode && currentTurn != myIdx && currentTurn < players.size() && players.get(currentTurn).isBot) {
            botHandler.postDelayed(this::processBotTurn, 1200);
        }
    }

    private void processBotTurn() {
        if (isFinishing() || isDestroyed() || isOnlineMode) return;

        int myIdx = getMyPlayerIndex();
        if (currentTurn == myIdx || currentTurn >= players.size()) return;

        PlayerState bot = players.get(currentTurn);

        if (bot.hand.isEmpty()) {
            onRoundFinished(currentTurn, null);
            return;
        }

        int legalCardIdx = -1;
        for (int i = 0; i < bot.hand.size(); i++) {
            if (canPlayCard(bot.hand.get(i))) {
                legalCardIdx = i;
                break;
            }
        }

        if (legalCardIdx != -1) {
            CardItem played = bot.hand.remove(legalCardIdx);
            executePlayCardEffects(currentTurn, played);
        } else {
            if (pendingDrawPenalty > 0) {
                int penalty = pendingDrawPenalty;
                pendingDrawPenalty = 0;
                drawCardsForPlayer(currentTurn, penalty);
                Toast.makeText(this, bot.name + " " + penalty + " та жарима картасини олди", Toast.LENGTH_SHORT).show();
                advanceTurn(1);
            } else if (mustCoverEight) {
                drawCardsForPlayer(currentTurn, 1);
                CardItem drawn = bot.hand.get(bot.hand.size() - 1);
                if (canPlayCard(drawn)) {
                    bot.hand.remove(bot.hand.size() - 1);
                    executePlayCardEffects(currentTurn, drawn);
                } else {
                    mustCoverEight = false;
                    advanceTurn(1);
                }
            } else {
                drawCardsForPlayer(currentTurn, 1);
                CardItem drawn = bot.hand.get(bot.hand.size() - 1);
                if (canPlayCard(drawn)) {
                    bot.hand.remove(bot.hand.size() - 1);
                    executePlayCardEffects(currentTurn, drawn);
                } else {
                    advanceTurn(1);
                }
            }
        }
    }

    private void drawCardsForPlayer(int playerIdx, int count) {
        for (int i = 0; i < count; i++) {
            if (deck.isEmpty()) {
                recycleDiscardPileIntoDeck();
            }
            if (!deck.isEmpty() && playerIdx < players.size()) {
                players.get(playerIdx).hand.add(deck.remove(0));
            }
        }
    }

    private void recycleDiscardPileIntoDeck() {
        if (discardPile.size() <= 1) return;
        CardItem topCard = discardPile.remove(discardPile.size() - 1);
        deck.addAll(discardPile);
        discardPile.clear();
        discardPile.add(topCard);
        Collections.shuffle(deck);
        Toast.makeText(this, "♻️ Ердаги карталар қайта аралаштирилди!", Toast.LENGTH_SHORT).show();
        if (isOnlineMode) {
            syncOnlineMatchToFirebase();
        }
    }

    private void onRoundFinished(int winnerIdx, CardItem lastPlayedCard) {
        if (countDownTimer != null) countDownTimer.cancel();

        PlayerState winner = players.get(winnerIdx);

        // Calculate winner bonus/discount if last played card was a Queen
        int winnerScore = 0;
        if (lastPlayedCard != null && "Q".equals(lastPlayedCard.rank)) {
            if ("♠".equals(lastPlayedCard.suit)) {
                winnerScore = -40; // ♠ Дама қарғани ташлаб чиқса -40 балл
            } else {
                winnerScore = -20; // Қолган дама гулларини ташлаб чиқса -20 балл
            }
        }

        winner.roundScore = winnerScore;
        winner.totalScore += winnerScore;

        StringBuilder resultDetails = new StringBuilder();
        resultDetails.append("🏆 Ғолиб: ").append(winner.name).append(" (").append(winnerScore).append(" балл)\n\nОчколар ҳисоботи:\n");

        for (int i = 0; i < players.size(); i++) {
            PlayerState p = players.get(i);
            if (i == winnerIdx) continue;

            int handSum = 0;
            for (CardItem c : p.hand) {
                if ("Q".equals(c.rank)) {
                    if ("♠".equals(c.suit)) {
                        handSum += 40; // Охирида битта дама қарға қолса +40
                    } else {
                        handSum += 20; // Қолган дама гулларида +20
                    }
                } else if ("A".equals(c.rank)) {
                    handSum += 11;
                } else if ("K".equals(c.rank)) {
                    handSum += 4;
                } else if ("J".equals(c.rank)) {
                    handSum += 2;
                } else {
                    handSum += c.pointValue; // 10, 9, 8, 7, 6 юз қиймати
                }
            }

            p.roundScore = handSum;
            p.totalScore += handSum;
            resultDetails.append(p.name).append(": +").append(handSum).append(" балл (Жами: ").append(p.totalScore).append(")\n");
        }

        if (isOnlineMode) {
            Map<String, Object> finishState = new HashMap<>();
            finishState.put("matchStatus", "finished");
            finishState.put("winnerName", winner.name);
            finishState.put("winnerUid", winner.uid);
            finishState.put("resultDetails", resultDetails.toString());

            fbManager.updateOnlineMatchState(roomCode, finishState);
        }

        launchResultActivity(winner.name, resultDetails.toString());
    }

    private void renderUI() {
        if (players.isEmpty()) return;

        View topOpponent = findViewById(R.id.topOpponent);
        View leftOpponent = findViewById(R.id.leftOpponent);
        View rightOpponent = findViewById(R.id.rightOpponent);

        int total = players.size();
        int myIdx = getMyPlayerIndex();
        String myUid = fbManager.getCurrentUserId();

        boolean isMyTurn = (isOnlineMode && myUid.equals(currentTurnUid)) || (!isOnlineMode && currentTurn == 0);

        if (tvTurnStatus != null) {
            String activeName = currentTurn < players.size() ? players.get(currentTurn).name : "";
            if (isMyTurn) {
                tvTurnStatus.setText("🎯 СИЗНИНГ НАВБАТИНГИЗ (Гул: " + activeSuit + ")");
                tvTurnStatus.setTextColor(Color.parseColor("#F0DDA9"));
            } else {
                tvTurnStatus.setText("🎯 " + activeName.toUpperCase(Locale.getDefault()) + " НАВБАТИ (Гул: " + activeSuit + ")");
                tvTurnStatus.setTextColor(Color.parseColor("#A8B9AE"));
            }
        }

        if (tvDeckCount != null) {
            tvDeckCount.setText(deck.size() + " та карта");
        }

        View tableDeckCard = findViewById(R.id.tableDeckCard);
        if (tableDeckCard != null) {
            TextView tvCardBackCount = tableDeckCard.findViewById(R.id.tvCardBackCount);
            if (tvCardBackCount != null) {
                tvCardBackCount.setText(deck.size() + " та");
            }
        }

        if (!isOnlineMode) {
            if (topOpponent != null) topOpponent.setVisibility(View.VISIBLE);
            if (leftOpponent != null) leftOpponent.setVisibility(View.VISIBLE);
            if (rightOpponent != null) rightOpponent.setVisibility(View.VISIBLE);

            if (total > 1 && tvTopOpponentName != null) {
                PlayerState p1 = players.get(1);
                boolean isP1Turn = currentTurn == 1;
                String prefix = (dealerIndex == 1 ? "🎴 " : "") + (isP1Turn ? "🎯 " : "");
                tvTopOpponentName.setText(prefix + p1.name);
                if (tvTopOpponentCardCount != null) {
                    tvTopOpponentCardCount.setVisibility(View.VISIBLE);
                    tvTopOpponentCardCount.setText("🃏 " + p1.hand.size() + " та карта");
                }
                if (tvTopOpponentAvatar != null) tvTopOpponentAvatar.setText(isP1Turn ? "🎯" : p1.initials);
            }
            if (total > 2 && tvLeftOpponentName != null) {
                PlayerState p2 = players.get(2);
                boolean isP2Turn = currentTurn == 2;
                String prefix = (dealerIndex == 2 ? "🎴 " : "") + (isP2Turn ? "🎯 " : "");
                tvLeftOpponentName.setText(prefix + p2.name);
                if (tvLeftOpponentCardCount != null) {
                    tvLeftOpponentCardCount.setVisibility(View.VISIBLE);
                    tvLeftOpponentCardCount.setText("🃏 " + p2.hand.size() + " та карта");
                }
                if (tvLeftOpponentAvatar != null) tvLeftOpponentAvatar.setText(isP2Turn ? "🎯" : p2.initials);
            }
            if (total > 3 && tvRightOpponentName != null) {
                PlayerState p3 = players.get(3);
                boolean isP3Turn = currentTurn == 3;
                String prefix = (dealerIndex == 3 ? "🎴 " : "") + (isP3Turn ? "🎯 " : "");
                tvRightOpponentName.setText(prefix + p3.name);
                if (tvRightOpponentCardCount != null) {
                    tvRightOpponentCardCount.setVisibility(View.VISIBLE);
                    tvRightOpponentCardCount.setText("🃏 " + p3.hand.size() + " та карта");
                }
                if (tvRightOpponentAvatar != null) tvRightOpponentAvatar.setText(isP3Turn ? "🎯" : p3.initials);
            }
        } else {
            // Online Mode Seat Mapping relative to myIdx
            int topIdx = -1, leftIdx = -1, rightIdx = -1;

            if (total == 2) {
                topIdx = (myIdx + 1) % 2;
            } else if (total == 3) {
                leftIdx = (myIdx + 1) % 3;
                topIdx = (myIdx + 2) % 3;
            } else if (total >= 4) {
                leftIdx = (myIdx + 1) % 4;
                topIdx = (myIdx + 2) % 4;
                rightIdx = (myIdx + 3) % 4;
            }

            if (topOpponent != null) {
                if (topIdx >= 0 && topIdx < total) {
                    topOpponent.setVisibility(View.VISIBLE);
                    PlayerState pTop = players.get(topIdx);
                    boolean isTurn = pTop.uid.equals(currentTurnUid);
                    String prefix = (dealerIndex == topIdx ? "🎴 " : "") + (isTurn ? "🎯 " : "");
                    tvTopOpponentName.setText(prefix + pTop.name);
                    if (tvTopOpponentCardCount != null) {
                        tvTopOpponentCardCount.setVisibility(View.VISIBLE);
                        tvTopOpponentCardCount.setText("🃏 " + pTop.hand.size() + " та карта");
                    }
                    if (tvTopOpponentAvatar != null) tvTopOpponentAvatar.setText(isTurn ? "🎯" : pTop.initials);
                } else {
                    topOpponent.setVisibility(View.GONE);
                }
            }

            if (leftOpponent != null) {
                if (leftIdx >= 0 && leftIdx < total) {
                    leftOpponent.setVisibility(View.VISIBLE);
                    PlayerState pLeft = players.get(leftIdx);
                    boolean isTurn = pLeft.uid.equals(currentTurnUid);
                    String prefix = (dealerIndex == leftIdx ? "🎴 " : "") + (isTurn ? "🎯 " : "");
                    tvLeftOpponentName.setText(prefix + pLeft.name);
                    if (tvLeftOpponentCardCount != null) {
                        tvLeftOpponentCardCount.setVisibility(View.VISIBLE);
                        tvLeftOpponentCardCount.setText("🃏 " + pLeft.hand.size() + " та карта");
                    }
                    if (tvLeftOpponentAvatar != null) tvLeftOpponentAvatar.setText(isTurn ? "🎯" : pLeft.initials);
                } else {
                    leftOpponent.setVisibility(View.GONE);
                }
            }

            if (rightOpponent != null) {
                if (rightIdx >= 0 && rightIdx < total) {
                    rightOpponent.setVisibility(View.VISIBLE);
                    PlayerState pRight = players.get(rightIdx);
                    boolean isTurn = pRight.uid.equals(currentTurnUid);
                    String prefix = (dealerIndex == rightIdx ? "🎴 " : "") + (isTurn ? "🎯 " : "");
                    tvRightOpponentName.setText(prefix + pRight.name);
                    if (tvRightOpponentCardCount != null) {
                        tvRightOpponentCardCount.setVisibility(View.VISIBLE);
                        tvRightOpponentCardCount.setText("🃏 " + pRight.hand.size() + " та карта");
                    }
                    if (tvRightOpponentAvatar != null) tvRightOpponentAvatar.setText(isTurn ? "🎯" : pRight.initials);
                } else {
                    rightOpponent.setVisibility(View.GONE);
                }
            }
        }

        renderTablePlayedCard();
        renderUserHandCards();
    }

    private void renderTablePlayedCard() {
        View tablePlayedCard = findViewById(R.id.tablePlayedCard);
        if (tablePlayedCard == null || discardPile.isEmpty()) return;

        CardItem topCard = discardPile.get(discardPile.size() - 1);

        TextView tvTop = tablePlayedCard.findViewById(R.id.cardRankTop);
        TextView tvCenter = tablePlayedCard.findViewById(R.id.cardSuitCenter);
        TextView tvBottom = tablePlayedCard.findViewById(R.id.cardRankBottom);

        if (tvTop != null) tvTop.setText(topCard.rank);
        if (tvCenter != null) tvCenter.setText(topCard.suit);
        if (tvBottom != null) tvBottom.setText(topCard.rank);

        int color = topCard.isRed ? Color.parseColor("#D85E59") : Color.parseColor("#122019");
        if (tvTop != null) tvTop.setTextColor(color);
        if (tvCenter != null) tvCenter.setTextColor(color);
        if (tvBottom != null) tvBottom.setTextColor(color);
    }

    private void renderUserHandCards() {
        if (handCardsContainer == null || players.isEmpty()) return;
        handCardsContainer.removeAllViews();

        int myIdx = getMyPlayerIndex();
        if (myIdx < 0 || myIdx >= players.size()) return;

        List<CardItem> hand = players.get(myIdx).hand;

        if (tvHandCardCount != null) {
            tvHandCardCount.setText(hand.size() + " та карта");
        }

        for (int i = 0; i < hand.size(); i++) {
            final int cardIdx = i;
            CardItem item = hand.get(i);

            View cardView = LayoutInflater.from(this).inflate(R.layout.item_playing_card, handCardsContainer, false);

            TextView tvTop = cardView.findViewById(R.id.cardRankTop);
            TextView tvCenter = cardView.findViewById(R.id.cardSuitCenter);
            TextView tvBottom = cardView.findViewById(R.id.cardRankBottom);

            if (tvTop != null) tvTop.setText(item.rank);
            if (tvCenter != null) tvCenter.setText(item.suit);
            if (tvBottom != null) tvBottom.setText(item.rank);

            int color = item.isRed ? Color.parseColor("#D85E59") : Color.parseColor("#122019");
            if (tvTop != null) tvTop.setTextColor(color);
            if (tvCenter != null) tvCenter.setTextColor(color);
            if (tvBottom != null) tvBottom.setTextColor(color);

            if (selectedCardIndex == cardIdx) {
                cardView.setTranslationY(-22f);
            } else {
                cardView.setTranslationY(0f);
            }

            cardView.setOnClickListener(v -> {
                if (selectedCardIndex == cardIdx) {
                    selectedCardIndex = -1;
                } else {
                    selectedCardIndex = cardIdx;
                }
                renderUserHandCards();
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    (int) (58 * getResources().getDisplayMetrics().density),
                    (int) (82 * getResources().getDisplayMetrics().density)
            );
            params.setMargins(0, 0, (int) (8 * getResources().getDisplayMetrics().density), 0);
            cardView.setLayoutParams(params);

            handCardsContainer.addView(cardView);
        }
    }

    private void startTurnTimer() {
        resetTurnTimer();
    }

    private void resetTurnTimer() {
        if (countDownTimer != null) countDownTimer.cancel();
        countDownTimer = new CountDownTimer(30000, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                long sec = millisUntilFinished / 1000;
                if (tvGameTimer != null) {
                    tvGameTimer.setText(String.format(Locale.US, "00:%02d", sec));
                }
            }

            @Override
            public void onFinish() {
                if (tvGameTimer != null) tvGameTimer.setText("00:00");
                String myUid = fbManager.getCurrentUserId();
                boolean isMyTurn = (isOnlineMode && myUid.equals(currentTurnUid)) || (!isOnlineMode && currentTurn == 0);

                if (isMyTurn) {
                    Toast.makeText(GameActivity.this, "⚠️ Вақтингиз тугади! Илтимос, картангизни юринг ёки колодадан олиб устини босинг!", Toast.LENGTH_LONG).show();
                } else if (!isOnlineMode) {
                    if (isFinishing() || isDestroyed()) return;
                    processBotTurn();
                }
            }
        }.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        botHandler.removeCallbacksAndMessages(null);
        if (roomOnlineListener != null) {
            fbManager.removeOnlineRoomListener(roomCode, roomOnlineListener);
        }
        if (onlineMatchListener != null) {
            fbManager.removeOnlineRoomListener(roomCode, onlineMatchListener);
        }
        if (countDownTimer != null) countDownTimer.cancel();
    }
}
