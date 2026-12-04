package com.example.hisob;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class FirebaseManager {
    private static FirebaseManager instance;
    private DatabaseReference mDatabase;
    private FirebaseAuth mAuth;
    private Context context;

    private static final String PREF_NAME = "HisobFirebasePrefs";
    private static final String KEY_TEAM_CODE = "current_team_code";
    private static final String KEY_TEAM_NAME = "current_team_name";
    private static final String KEY_USER_NAME = "user_display_name";
    private static final String DB_URL = "https://hisoblagich-108-app-default-rtdb.firebaseio.com";

    public static class SavedTeamItem {
        public String code;
        public String name;
        public String createdBy;
        public boolean isCreator;

        public SavedTeamItem(String code, String name, String createdBy, boolean isCreator) {
            this.code = code;
            this.name = name;
            this.createdBy = createdBy != null ? createdBy : "";
            this.isCreator = isCreator;
        }
    }

    public interface OnTeamCreatedListener {
        void onSuccess(String teamCode, String teamName);
        void onError(String message);
    }

    public interface OnTeamJoinedListener {
        void onSuccess(String teamCode, String teamName);
        void onError(String message);
    }

    public interface OnGameDataListener {
        void onDataChanged(List<ItemModel> activePlayers);
    }

    public interface OnStatsDataListener {
        void onStatsLoaded(List<StatModel> statList);
    }

    public interface OnCategorizedStatsDataListener {
        void onStatsLoaded(List<StatModel> activeStats, List<StatModel> trashStats);
    }

    public interface OnHistoryDataListener {
        void onHistoryLoaded(List<GameHistoryModel> historyList);
    }

    public interface OnPlayerListListener {
        void onPlayerListLoaded(List<String> activeList, List<String> trashList);
    }

    public interface OnScorekeeperListener {
        void onScorekeeperChanged(String uid, String name);
    }

    public interface OnOnlineRoomListener {
        void onRoomDataChanged(DataSnapshot roomSnapshot);
    }

    public interface OnOnlineRoomCreatedListener {
        void onSuccess(String roomCode);
        void onError(String message);
    }

    public interface OnOnlineRoomJoinedListener {
        void onSuccess(String roomCode);
        void onError(String message);
    }

    private FirebaseManager(Context context) {
        this.context = context.getApplicationContext();
        try {
            FirebaseDatabase.getInstance(DB_URL).setPersistenceEnabled(true);
        } catch (Exception ignored) {}
        mDatabase = FirebaseDatabase.getInstance(DB_URL).getReference();
        mAuth = FirebaseAuth.getInstance();
        ensureAuth();
    }

    public static synchronized FirebaseManager getInstance(Context context) {
        if (instance == null) {
            instance = new FirebaseManager(context);
        }
        return instance;
    }

    private void ensureAuth() {
        if (mAuth.getCurrentUser() == null) {
            mAuth.signInAnonymously();
        }
    }

    public String getCurrentUserId() {
        FirebaseUser user = mAuth.getCurrentUser();
        return user != null ? user.getUid() : "anonymous";
    }

    public void forceSyncNetwork(String teamCode, Runnable onComplete) {
        try {
            FirebaseDatabase db = FirebaseDatabase.getInstance(DB_URL);
            db.goOffline();
            db.goOnline();
            if (teamCode != null && !teamCode.isEmpty()) {
                mDatabase.child("teams").child(teamCode).child("activeGame").keepSynced(true);
                mDatabase.child("teams").child(teamCode).child("playerList").keepSynced(true);
                mDatabase.child("teams").child(teamCode).child("activeGame").child("players")
                        .addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot snapshot) {
                                if (onComplete != null) onComplete.run();
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {
                                if (onComplete != null) onComplete.run();
                            }
                        });
            } else {
                if (onComplete != null) onComplete.run();
            }
        } catch (Exception ignored) {
            if (onComplete != null) onComplete.run();
        }
    }

    // SharedPreferences Helpers
    public void saveCurrentTeam(String teamCode, String teamName) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_TEAM_CODE, teamCode).putString(KEY_TEAM_NAME, teamName).apply();
    }

    public String getCurrentTeamCode() {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_TEAM_CODE, "");
    }

    public String getCurrentTeamName() {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_TEAM_NAME, "");
    }

    public void saveUserName(String userName) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_USER_NAME, userName).apply();
    }

    public String getUserName() {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_USER_NAME, "Иномжон");
    }

    // --- Scorekeeper Sync ---

    public void setScorekeeper(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty()) return;
        Map<String, Object> data = new HashMap<>();
        data.put("uid", getCurrentUserId());
        data.put("name", playerName);
        data.put("timestamp", System.currentTimeMillis());
        mDatabase.child("teams").child(teamCode).child("activeGame").child("scorekeeper").setValue(data);
    }

    public void listenToScorekeeper(String teamCode, OnScorekeeperListener listener) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference skRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("scorekeeper");
        skRef.keepSynced(true);
        skRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String uid = snapshot.child("uid").getValue(String.class);
                    String name = snapshot.child("name").getValue(String.class);
                    listener.onScorekeeperChanged(uid != null ? uid : "", name != null ? name : "");
                } else {
                    listener.onScorekeeperChanged("", "");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    // --- Saved Teams Manager ---

    public void addTeamToSavedList(String teamCode, String teamName, String createdBy) {
        if (teamCode == null || teamCode.isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String currentSaved = prefs.getString("saved_teams_json", "");

        Map<String, SavedTeamItem> map = parseSavedTeamsMap(currentSaved);
        String myUid = getCurrentUserId();
        String creator = createdBy != null ? createdBy : "";
        boolean isCreator = !creator.isEmpty() && creator.equals(myUid);

        map.put(teamCode, new SavedTeamItem(teamCode, teamName != null ? teamName : "Жамоа " + teamCode, creator, isCreator));

        prefs.edit().putString("saved_teams_json", serializeSavedTeamsMap(map)).apply();
    }

    public void addTeamToSavedList(String teamCode, String teamName) {
        addTeamToSavedList(teamCode, teamName, getCurrentUserId());
    }

    public List<SavedTeamItem> getSavedTeamsList() {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String currentSaved = prefs.getString("saved_teams_json", "");
        Map<String, SavedTeamItem> map = parseSavedTeamsMap(currentSaved);

        return new ArrayList<>(map.values());
    }

    public void removeTeamFromSavedList(String teamCode) {
        if (teamCode == null || teamCode.isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String currentSaved = prefs.getString("saved_teams_json", "");
        Map<String, SavedTeamItem> map = parseSavedTeamsMap(currentSaved);
        map.remove(teamCode);
        prefs.edit().putString("saved_teams_json", serializeSavedTeamsMap(map)).apply();
    }

    public void deleteEntireTeamFromFirebase(String teamCode) {
        if (teamCode == null || teamCode.isEmpty()) return;

        // 1. Delete the entire team node in Firebase
        mDatabase.child("teams").child(teamCode).removeValue();

        // 2. Remove team from local saved list
        removeTeamFromSavedList(teamCode);

        // 3. Reset active team if it was selected
        if (teamCode.equals(getCurrentTeamCode())) {
            saveCurrentTeam("", "");
        }
    }

    public void removeUserFromTeamAndSaved(String teamCode, String userName) {
        if (teamCode == null || teamCode.isEmpty()) return;

        // 1. Remove user from team members in Firebase
        if (userName != null && !userName.trim().isEmpty()) {
            mDatabase.child("teams").child(teamCode).child("members").child(userName.trim()).removeValue();
        }

        // 2. Remove team from local saved list
        removeTeamFromSavedList(teamCode);

        // 3. Reset active team if it was selected
        if (teamCode.equals(getCurrentTeamCode())) {
            saveCurrentTeam("", "");
        }
    }

    private Map<String, SavedTeamItem> parseSavedTeamsMap(String str) {
        Map<String, SavedTeamItem> map = new HashMap<>();
        if (str == null || str.trim().isEmpty()) return map;
        String myUid = getCurrentUserId();
        String[] pairs = str.split(";");
        for (String pair : pairs) {
            String[] kv = pair.split("::");
            if (kv.length >= 2) {
                String code = kv[0];
                String name = kv[1];
                String createdBy = kv.length >= 3 ? kv[2] : "";
                boolean isCreator = !createdBy.isEmpty() && createdBy.equals(myUid);
                map.put(code, new SavedTeamItem(code, name, createdBy, isCreator));
            }
        }
        return map;
    }

    private String serializeSavedTeamsMap(Map<String, SavedTeamItem> map) {
        if (map == null || map.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (SavedTeamItem item : map.values()) {
            if (sb.length() > 0) sb.append(";");
            sb.append(item.code).append("::").append(item.name).append("::").append(item.createdBy);
        }
        return sb.toString();
    }

    // --- REALTIME ONLINE MULTIPLAYER ROOMS (REAL HUMAN PLAYERS ONLY, NO BOTS) ---

    public void createOnlineRoom(String roomCode, String hostName, OnOnlineRoomCreatedListener listener) {
        ensureAuth();
        String myUid = getCurrentUserId();
        DatabaseReference roomRef = mDatabase.child("online_rooms").child(roomCode);

        Map<String, Object> roomData = new HashMap<>();
        roomData.put("code", roomCode);
        roomData.put("hostUid", myUid);
        roomData.put("hostName", hostName);
        roomData.put("status", "waiting");
        roomData.put("createdAt", System.currentTimeMillis());

        roomRef.setValue(roomData).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                Map<String, Object> playerMap = new HashMap<>();
                playerMap.put("name", hostName);
                playerMap.put("uid", myUid);
                playerMap.put("isHost", true);
                playerMap.put("isReady", true);
                playerMap.put("seatIndex", 0);

                roomRef.child("players").child(myUid).setValue(playerMap);
                listener.onSuccess(roomCode);
            } else {
                listener.onError(task.getException() != null ? task.getException().getMessage() : "Хона яратишда хатолик");
            }
        });
    }

    public void joinOnlineRoom(String roomCode, String playerName, OnOnlineRoomJoinedListener listener) {
        ensureAuth();
        String myUid = getCurrentUserId();
        DatabaseReference roomRef = mDatabase.child("online_rooms").child(roomCode);

        roomRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    DataSnapshot playersSnap = snapshot.child("players");
                    if (playersSnap.hasChild(myUid)) {
                        listener.onSuccess(roomCode);
                        return;
                    }

                    long count = playersSnap.getChildrenCount();
                    if (count >= 4) {
                        listener.onError("Хонада бўш жой қолмади! (Максимум 4 та)");
                        return;
                    }

                    int seatIndex = (int) count;
                    Map<String, Object> playerMap = new HashMap<>();
                    playerMap.put("name", playerName);
                    playerMap.put("uid", myUid);
                    playerMap.put("isHost", false);
                    playerMap.put("isReady", false);
                    playerMap.put("seatIndex", seatIndex);

                    roomRef.child("players").child(myUid).setValue(playerMap).addOnCompleteListener(t -> {
                        if (t.isSuccessful()) {
                            listener.onSuccess(roomCode);
                        } else {
                            listener.onError("Хонага қўшилишда хатолик");
                        }
                    });
                } else {
                    listener.onError("Хона коди топилмади: " + roomCode);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error.getMessage());
            }
        });
    }

    public ValueEventListener listenToOnlineRoom(String roomCode, OnOnlineRoomListener listener) {
        if (roomCode == null || roomCode.isEmpty()) return null;
        DatabaseReference roomRef = mDatabase.child("online_rooms").child(roomCode);
        roomRef.keepSynced(true);

        ValueEventListener valListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onRoomDataChanged(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        roomRef.addValueEventListener(valListener);
        return valListener;
    }

    public void removeOnlineRoomListener(String roomCode, ValueEventListener listener) {
        if (roomCode != null && !roomCode.isEmpty() && listener != null) {
            mDatabase.child("online_rooms").child(roomCode).removeEventListener(listener);
        }
    }

    public void setPlayerReadyStatus(String roomCode, boolean isReady) {
        if (roomCode == null || roomCode.isEmpty()) return;
        String myUid = getCurrentUserId();
        mDatabase.child("online_rooms").child(roomCode).child("players").child(myUid).child("isReady").setValue(isReady);
    }

    public void startOnlineGame(String roomCode) {
        if (roomCode == null || roomCode.isEmpty()) return;
        mDatabase.child("online_rooms").child(roomCode).child("status").setValue("playing");
    }

    public void leaveOnlineRoom(String roomCode, String playerName) {
        if (roomCode == null || roomCode.isEmpty()) return;
        String myUid = getCurrentUserId();
        DatabaseReference roomRef = mDatabase.child("online_rooms").child(roomCode);

        roomRef.child("players").child(myUid).removeValue();
        roomRef.child("players").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                    roomRef.removeValue();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void closeOnlineRoomByHost(String roomCode) {
        if (roomCode == null || roomCode.isEmpty()) return;
        DatabaseReference roomRef = mDatabase.child("online_rooms").child(roomCode);
        roomRef.child("status").setValue("closed");
        roomRef.removeValue();
    }

    public void pushOnlineMatchState(String roomCode, Map<String, Object> matchState) {
        if (roomCode == null || roomCode.isEmpty()) return;
        mDatabase.child("online_rooms").child(roomCode).child("activeMatch").setValue(matchState);
    }

    public void updateOnlineMatchState(String roomCode, Map<String, Object> updates) {
        if (roomCode == null || roomCode.isEmpty() || updates == null || updates.isEmpty()) return;
        mDatabase.child("online_rooms").child(roomCode).child("activeMatch").updateChildren(updates);
    }

    public void pushMyOnlineHand(String roomCode, String handSerialized, int cardCount) {
        if (roomCode == null || roomCode.isEmpty()) return;
        String myUid = getCurrentUserId();
        pushPlayerHandByUid(roomCode, myUid, handSerialized, cardCount);
    }

    public void pushPlayerHandByUid(String roomCode, String targetUid, String handSerialized, int cardCount) {
        if (roomCode == null || roomCode.isEmpty() || targetUid == null || targetUid.isEmpty()) return;
        DatabaseReference pRef = mDatabase.child("online_rooms").child(roomCode).child("activeMatch").child("players").child(targetUid);
        Map<String, Object> pMap = new HashMap<>();
        pMap.put("handSerialized", handSerialized != null ? handSerialized : "");
        pMap.put("cardCount", cardCount);
        pRef.updateChildren(pMap);
    }

    public void addCardToPlayerHand(String roomCode, String targetUid, String cardSerialized) {
        if (roomCode == null || roomCode.isEmpty() || targetUid == null || targetUid.isEmpty() || cardSerialized == null) return;
        DatabaseReference pRef = mDatabase.child("online_rooms").child(roomCode).child("activeMatch").child("players").child(targetUid);
        pRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;
                String handStr = snapshot.child("handSerialized").getValue(String.class);
                if (handStr == null || handStr.trim().isEmpty()) {
                    handStr = cardSerialized;
                } else {
                    handStr = handStr + ";" + cardSerialized;
                }
                int newCount = 0;
                if (!handStr.isEmpty()) {
                    newCount = handStr.split(";").length;
                }
                Map<String, Object> updates = new HashMap<>();
                updates.put("handSerialized", handStr);
                updates.put("cardCount", newCount);
                pRef.updateChildren(updates);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public ValueEventListener listenToOnlineMatchState(String roomCode, OnOnlineRoomListener listener) {
        if (roomCode == null || roomCode.isEmpty()) return null;
        DatabaseReference matchRef = mDatabase.child("online_rooms").child(roomCode).child("activeMatch");
        matchRef.keepSynced(true);

        ValueEventListener valListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onRoomDataChanged(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        matchRef.addValueEventListener(valListener);
        return valListener;
    }

    // --- Team Operations ---

    public void createTeam(String teamName, String creatorName, OnTeamCreatedListener listener) {
        ensureAuth();
        String teamCode = String.format(Locale.US, "%06d", new Random().nextInt(1000000));
        String myUid = getCurrentUserId();

        DatabaseReference teamRef = mDatabase.child("teams").child(teamCode);
        Map<String, Object> teamData = new HashMap<>();
        teamData.put("name", teamName);
        teamData.put("code", teamCode);
        teamData.put("createdBy", myUid);
        teamData.put("createdAt", System.currentTimeMillis());

        teamRef.setValue(teamData).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                teamRef.child("members").child(creatorName).setValue(true);
                addPlayerToTeamList(teamCode, creatorName);
                saveCurrentTeam(teamCode, teamName);
                addTeamToSavedList(teamCode, teamName, myUid);
                saveUserName(creatorName);
                setScorekeeper(teamCode, creatorName);
                listener.onSuccess(teamCode, teamName);
            } else {
                listener.onError(task.getException() != null ? task.getException().getMessage() : "Хатолик юз берди");
            }
        });
    }

    public void joinTeam(String teamCode, String playerName, OnTeamJoinedListener listener) {
        ensureAuth();
        DatabaseReference teamRef = mDatabase.child("teams").child(teamCode);

        teamRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String teamName = snapshot.child("name").getValue(String.class);
                    if (teamName == null) teamName = "Жамоа " + teamCode;

                    String createdBy = snapshot.child("createdBy").getValue(String.class);

                    teamRef.child("members").child(playerName).setValue(true);
                    addPlayerToTeamList(teamCode, playerName);
                    saveCurrentTeam(teamCode, teamName);
                    addTeamToSavedList(teamCode, teamName, createdBy != null ? createdBy : "");
                    saveUserName(playerName);

                    // Set scorekeeper if none exists
                    DatabaseReference skRef = teamRef.child("activeGame").child("scorekeeper");
                    skRef.addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot skSnap) {
                            if (!skSnap.exists()) {
                                setScorekeeper(teamCode, playerName);
                            }
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {}
                    });

                    listener.onSuccess(teamCode, teamName);
                } else {
                    listener.onError("Жамоа коди топилмади: " + teamCode);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error.getMessage());
            }
        });
    }

    // --- Custom Team Player List Management ---

    public void listenToTeamPlayerList(String teamCode, OnPlayerListListener listener) {
        if (teamCode == null || teamCode.isEmpty()) return;

        DatabaseReference plRef = mDatabase.child("teams").child(teamCode).child("playerList");
        plRef.keepSynced(true);
        plRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<String> activeList = new ArrayList<>();
                List<String> trashList = new ArrayList<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    String name = child.getKey();
                    Object statusObj = child.getValue();
                    String status = statusObj != null ? statusObj.toString() : "active";

                    if (name != null) {
                        if ("archived".equals(status)) {
                            trashList.add(name);
                        } else {
                            activeList.add(name);
                        }
                    }
                }
                listener.onPlayerListLoaded(activeList, trashList);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void addPlayerToTeamList(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty() || playerName == null || playerName.trim().isEmpty()) return;
        mDatabase.child("teams").child(teamCode).child("playerList").child(playerName.trim()).setValue("active");
    }

    public void deletePlayerFromTeamList(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty() || playerName == null) return;
        // Soft delete (moves to Trash Bin, preserves stats and history!)
        mDatabase.child("teams").child(teamCode).child("playerList").child(playerName).setValue("archived");
    }

    public void restorePlayerInTeamList(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty() || playerName == null) return;
        mDatabase.child("teams").child(teamCode).child("playerList").child(playerName).setValue("active");
    }

    public void renamePlayerInTeam(String teamCode, String oldName, String newName) {
        if (teamCode == null || teamCode.isEmpty() || oldName == null || newName == null) return;
        String cleanNew = newName.trim();
        if (cleanNew.isEmpty() || cleanNew.equals(oldName)) return;

        mDatabase.child("teams").child(teamCode).child("playerList").child(oldName).removeValue();
        mDatabase.child("teams").child(teamCode).child("playerList").child(cleanNew).setValue("active");

        DatabaseReference oldStatRef = mDatabase.child("teams").child(teamCode).child("stats").child(oldName);
        DatabaseReference newStatRef = mDatabase.child("teams").child(teamCode).child("stats").child(cleanNew);

        oldStatRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    newStatRef.setValue(snapshot.getValue()).addOnCompleteListener(task -> oldStatRef.removeValue());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    // --- Realtime Game State ---

    public ValueEventListener listenToActiveGame(String teamCode, OnGameDataListener listener) {
        if (teamCode == null || teamCode.isEmpty()) return null;

        DatabaseReference gameRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players");
        gameRef.keepSynced(true);

        ValueEventListener valListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ItemModel> list = new ArrayList<>();
                int idCounter = 1;
                for (DataSnapshot child : snapshot.getChildren()) {
                    String name = child.child("name").getValue(String.class);
                    String amount = child.child("amount").getValue(String.class);
                    String amountplus = child.child("amountplus").getValue(String.class);
                    Long orderVal = child.child("order").getValue(Long.class);
                    int order = orderVal != null ? orderVal.intValue() : idCounter;

                    if (name != null) {
                        if (amount == null) amount = "0";
                        if (amountplus == null) amountplus = "0";
                        list.add(new ItemModel(idCounter++, name, amount, amountplus, order));
                    }
                }
                list.sort(Comparator.comparingInt(ItemModel::getOrder));
                listener.onDataChanged(list);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        gameRef.addValueEventListener(valListener);
        return valListener;
    }

    public void removeGameListener(String teamCode, ValueEventListener listener) {
        if (teamCode != null && !teamCode.isEmpty() && listener != null) {
            mDatabase.child("teams").child(teamCode).child("activeGame").child("players").removeEventListener(listener);
        }
    }

    public void addPlayerToGameWithOrder(String teamCode, String playerName, int order) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference pRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players").child(playerName);

        Map<String, Object> data = new HashMap<>();
        data.put("name", playerName);
        data.put("amount", "0");
        data.put("amountplus", "0");
        data.put("elim_order", 0);
        data.put("order", order);
        pRef.setValue(data);

        addPlayerToTeamList(teamCode, playerName);
    }

    public void addPlayerToGame(String teamCode, String playerName) {
        addPlayerToGameWithOrder(teamCode, playerName, 999);
    }

    public void removePlayerFromGame(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty()) return;
        mDatabase.child("teams").child(teamCode).child("activeGame").child("players").child(playerName).removeValue();
    }

    public void resetPlayerScoreInFirebase(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference pRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players").child(playerName);
        Map<String, Object> updates = new HashMap<>();
        updates.put("amount", "0");
        updates.put("amountplus", "0");
        pRef.updateChildren(updates);
    }

    public void handle107ResetInFirebase(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference pRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players").child(playerName);

        pRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String amountStr = snapshot.child("amount").getValue(String.class);
                    String amountPlusStr = snapshot.child("amountplus").getValue(String.class);

                    int currentAmount = 0;
                    try { currentAmount = Integer.parseInt(amountStr); } catch (Exception ignored) {}

                    if (currentAmount == 107) {
                        if (amountPlusStr == null) amountPlusStr = "";
                        String newAmountPlus;
                        int equalIndex = amountPlusStr.lastIndexOf("=");
                        if (equalIndex != -1) {
                            newAmountPlus = amountPlusStr.substring(0, equalIndex).trim() + "-107=0";
                        } else if (!amountPlusStr.isEmpty()) {
                            newAmountPlus = amountPlusStr + "-107=0";
                        } else {
                            newAmountPlus = "107-107=0";
                        }

                        Map<String, Object> updates = new HashMap<>();
                        updates.put("amount", "0");
                        updates.put("amountplus", newAmountPlus);
                        pRef.updateChildren(updates);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void recordFirebasePlayerElimination(String teamCode, String playerName) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference playersRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players");

        playersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int maxOrder = 0;
                for (DataSnapshot child : snapshot.getChildren()) {
                    Long orderVal = child.child("elim_order").getValue(Long.class);
                    if (orderVal != null && orderVal.intValue() > maxOrder) {
                        maxOrder = orderVal.intValue();
                    }
                }
                DataSnapshot pChild = snapshot.child(playerName);
                Long currentOrder = pChild.child("elim_order").getValue(Long.class);
                if (currentOrder == null || currentOrder.intValue() == 0) {
                    playersRef.child(playerName).child("elim_order").setValue(maxOrder + 1);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void updateCourseInFirebase(String teamCode, String playerName, int addedAmount) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference pRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players").child(playerName);

        pRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String amountStr = snapshot.child("amount").getValue(String.class);
                    String amountPlusStr = snapshot.child("amountplus").getValue(String.class);

                    int currentAmount = 0;
                    try { currentAmount = Integer.parseInt(amountStr); } catch (Exception ignored) {}

                    if (addedAmount == -77) {
                        if (amountPlusStr == null) amountPlusStr = "";
                        if (!amountPlusStr.contains("(7)")) {
                            String newPlus = amountPlusStr.isEmpty() ? "(7)" : amountPlusStr + " (7)";
                            pRef.child("amountplus").setValue(newPlus);
                            recordFirebasePlayerElimination(teamCode, playerName);
                            incrementTeamStat(teamCode, playerName, "times_77");
                        }
                        return;
                    }

                    int newAmount = currentAmount + addedAmount;
                    String newAmountPlus;

                    if (amountPlusStr == null || amountPlusStr.isEmpty()) {
                        newAmountPlus = String.valueOf(addedAmount);
                    } else {
                        int equalIndex = amountPlusStr.lastIndexOf("=");
                        if (equalIndex != -1) {
                            newAmountPlus = amountPlusStr.substring(0, equalIndex).trim() + "+" + addedAmount;
                        } else {
                            newAmountPlus = amountPlusStr + "+" + addedAmount;
                        }
                    }
                    newAmountPlus += "=" + newAmount;

                    Map<String, Object> updates = new HashMap<>();
                    updates.put("amount", String.valueOf(newAmount));
                    updates.put("amountplus", newAmountPlus);
                    pRef.updateChildren(updates);

                    if (newAmount >= 108 && currentAmount < 108) {
                        recordFirebasePlayerElimination(teamCode, playerName);
                    }

                    if (newAmount == 107) {
                        incrementTeamStat(teamCode, playerName, "times_107");
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void clearActiveGameInFirebase(String teamCode) {
        if (teamCode == null || teamCode.isEmpty()) return;
        mDatabase.child("teams").child(teamCode).child("activeGame").removeValue();
    }

    public void finishGameAndRecordStatsInFirebase(String teamCode, List<ItemModel> currentPlayers) {
        if (teamCode == null || teamCode.isEmpty()) return;

        DatabaseReference gameRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players");
        gameRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<DbSQL.PlayerGameStatus> statuses = new ArrayList<>();
                if (snapshot.exists()) {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        String name = child.child("name").getValue(String.class);
                        String amtStr = child.child("amount").getValue(String.class);
                        String amtPlusStr = child.child("amountplus").getValue(String.class);
                        Long orderVal = child.child("elim_order").getValue(Long.class);

                        int amt = 0;
                        try { amt = Integer.parseInt(amtStr); } catch (Exception ignored) {}
                        if (amtPlusStr == null) amtPlusStr = "";
                        int order = orderVal != null ? orderVal.intValue() : 0;

                        if (name != null) {
                            statuses.add(new DbSQL.PlayerGameStatus(name, amt, amtPlusStr, order));
                        }
                    }
                }

                if (statuses.isEmpty() && currentPlayers != null) {
                    for (ItemModel item : currentPlayers) {
                        int amt = 0;
                        try { amt = Integer.parseInt(item.getAmount()); } catch (Exception ignored) {}
                        String plus = item.getAmountplus() != null ? item.getAmountplus() : "";
                        statuses.add(new DbSQL.PlayerGameStatus(item.getName(), amt, plus, 0));
                    }
                }

                if (statuses.isEmpty()) return;

                // Zero-Sum Guardrail: If all player scores are 0, skip recording duplicate empty games!
                boolean isAllZeros = true;
                for (DbSQL.PlayerGameStatus p : statuses) {
                    if (p.amount > 0 || p.amountPlus.contains("(7)")) {
                        isAllZeros = false;
                        break;
                    }
                }
                if (isAllZeros) return;

                List<DbSQL.PlayerGameStatus> activePlayers = new ArrayList<>();
                List<DbSQL.PlayerGameStatus> eliminatedPlayers = new ArrayList<>();

                for (DbSQL.PlayerGameStatus p : statuses) {
                    boolean is77 = p.amountPlus.contains("(7)");
                    boolean isOut = (p.amount >= 108 || is77 || p.elimOrder > 0);
                    if (!isOut) {
                        activePlayers.add(p);
                    } else {
                        eliminatedPlayers.add(p);
                    }
                }

                // Active players: lowest score first (winner, 1st place)
                activePlayers.sort(Comparator.comparingInt(p -> p.amount));

                // Eliminated players: player eliminated LAST gets BETTER rank (e.g. 2nd place)
                eliminatedPlayers.sort((p1, p2) -> {
                    int order1 = p1.elimOrder;
                    int order2 = p2.elimOrder;

                    if (order1 != order2) {
                        if (order1 == 0) order1 = 999;
                        if (order2 == 0) order2 = 999;
                        if (order1 != order2) {
                            return Integer.compare(order2, order1);
                        }
                    }
                    return Integer.compare(p1.amount, p2.amount);
                });

                int currentRank = 1;
                String winnerName = "Аниқланмади";

                for (DbSQL.PlayerGameStatus p : activePlayers) {
                    p.computedRank = currentRank++;
                    if (p.computedRank == 1) {
                        winnerName = p.name;
                    }
                }

                for (DbSQL.PlayerGameStatus p : eliminatedPlayers) {
                    p.computedRank = currentRank++;
                    if (winnerName.equals("Аниқланмади") && p.computedRank == 1) {
                        winnerName = p.name;
                    }
                }

                // Sort statuses by computedRank ascending (1-ўрин first at top)
                statuses.sort(Comparator.comparingInt(p -> p.computedRank));

                // History details
                String dateStr = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date());
                StringBuilder detailsBuilder = new StringBuilder();

                for (DbSQL.PlayerGameStatus p : statuses) {
                    boolean is77 = p.amountPlus.contains("(7)");
                    boolean is107 = (p.amount == 107 || p.amountPlus.contains("-107") || p.amountPlus.contains("107"));

                    detailsBuilder.append(p.name).append(": ").append(p.amount);
                    if (is77) {
                        detailsBuilder.append(" (7)");
                    }
                    if (is107) {
                        detailsBuilder.append(" (107)");
                    }
                    detailsBuilder.append(" (").append(p.computedRank).append("-ўрин)");
                    detailsBuilder.append("\n");
                }

                String currentScorekeeper = getUserName();
                detailsBuilder.append("✍️ Ҳисобчи: ").append(currentScorekeeper);

                // Save to Firebase History
                DatabaseReference histRef = mDatabase.child("teams").child(teamCode).child("history").push();
                Map<String, Object> histData = new HashMap<>();
                histData.put("dateStr", dateStr);
                histData.put("winnerName", winnerName);
                histData.put("details", detailsBuilder.toString().trim());
                histRef.setValue(histData);

                // Reset active game scores to 0 for new match, and set 1st place winner to order = 1 (position 0 / Card Dealer 🎴)
                DatabaseReference activePlayersRef = mDatabase.child("teams").child(teamCode).child("activeGame").child("players");
                activePlayersRef.addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot activeSnap) {
                        int defaultOrder = 2;
                        for (DataSnapshot pChild : activeSnap.getChildren()) {
                            String pName = pChild.getKey();
                            if (pName == null) continue;

                            int assignedOrder = defaultOrder++;
                            for (DbSQL.PlayerGameStatus pStatus : statuses) {
                                if (pStatus.name.equals(pName) && pStatus.computedRank == 1) {
                                    assignedOrder = 1; // 1st place winner gets position 0 / Card Dealer 🎴!
                                    break;
                                }
                            }

                            Map<String, Object> resetData = new HashMap<>();
                            resetData.put("amount", "0");
                            resetData.put("amountplus", "0");
                            resetData.put("elim_order", 0);
                            resetData.put("order", assignedOrder);

                            activePlayersRef.child(pName).updateChildren(resetData);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void incrementTeamStat(String teamCode, String playerName, String statField) {
        if (teamCode == null || teamCode.isEmpty()) return;
        DatabaseReference statRef = mDatabase.child("teams").child(teamCode).child("stats").child(playerName).child(statField);
        statRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                long current = 0;
                if (snapshot.exists() && snapshot.getValue(Long.class) != null) {
                    current = snapshot.getValue(Long.class);
                }
                statRef.setValue(current + 1);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    // --- Dynamic Stats Derived From Match History (Своди) ---

    public static List<StatModel> deriveStatsFromHistory(List<GameHistoryModel> historyList) {
        if (historyList == null || historyList.isEmpty()) {
            return new ArrayList<>();
        }

        Map<String, StatBuilder> map = new HashMap<>();

        for (GameHistoryModel game : historyList) {
            String details = game.getDetails();
            if (details == null || details.isEmpty()) continue;

            String[] lines = details.split("\n");
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("✍️")) continue;

                int colonIdx = line.indexOf(":");
                if (colonIdx == -1) continue;

                String name = line.substring(0, colonIdx).trim();
                String rest = line.substring(colonIdx + 1).trim();

                int spaceIdx = rest.indexOf(" ");
                int amount = 0;
                if (spaceIdx != -1) {
                    try { amount = Integer.parseInt(rest.substring(0, spaceIdx).trim()); } catch (Exception ignored) {}
                }

                int rank = 0;
                int rankStart = rest.indexOf("(");
                int rankEnd = rest.indexOf("-ўрин)");
                if (rankStart != -1 && rankEnd != -1 && rankEnd > rankStart) {
                    try { rank = Integer.parseInt(rest.substring(rankStart + 1, rankEnd).trim()); } catch (Exception ignored) {}
                }

                boolean is77 = rest.contains("(7)") || rest.contains("[Бахтсиз -77]");
                boolean is107 = rest.contains("(107)") || rest.contains("[Омадли 107]");

                StatBuilder builder = map.computeIfAbsent(name, StatBuilder::new);
                builder.gamesPlayed++;
                builder.totalPoints += amount;
                if (rank > 0) {
                    builder.rankSum += rank;
                    builder.rankCountsMap.put(rank, builder.rankCountsMap.getOrDefault(rank, 0) + 1);
                    if (rank == 1) {
                        builder.wins++;
                    } else {
                        builder.losses++;
                    }
                }
                if (is77) builder.times77++;
                if (is107) builder.times107++;
            }
        }

        List<StatModel> statList = new ArrayList<>();
        for (StatBuilder b : map.values()) {
            statList.add(b.build());
        }

        statList.sort((s1, s2) -> Integer.compare(s2.getWins(), s1.getWins()));
        return statList;
    }

    private static class StatBuilder {
        String name;
        int wins = 0;
        int losses = 0;
        int gamesPlayed = 0;
        int times107 = 0;
        int times77 = 0;
        int totalPoints = 0;
        int rankSum = 0;
        Map<Integer, Integer> rankCountsMap = new HashMap<>();

        StatBuilder(String name) {
            this.name = name;
        }

        StatModel build() {
            return new StatModel(name, wins, losses, gamesPlayed, times107, times77, totalPoints, rankSum, rankCountsMap);
        }
    }

    // --- Team Isolated Stats and History ---

    public void listenToTeamStatsCategorized(String teamCode, OnCategorizedStatsDataListener listener) {
        if (teamCode == null || teamCode.isEmpty()) return;

        mDatabase.child("teams").child(teamCode).addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot teamSnapshot) {
                DataSnapshot historySnap = teamSnapshot.child("history");
                DataSnapshot playerListSnap = teamSnapshot.child("playerList");

                Map<String, String> playerStatusMap = new HashMap<>();
                for (DataSnapshot pChild : playerListSnap.getChildren()) {
                    if (pChild.getKey() != null) {
                        Object val = pChild.getValue();
                        playerStatusMap.put(pChild.getKey(), val != null ? val.toString() : "active");
                    }
                }

                List<GameHistoryModel> historyList = new ArrayList<>();
                int idCounter = 1;
                for (DataSnapshot child : historySnap.getChildren()) {
                    String dateStr = child.child("dateStr").getValue(String.class);
                    String winnerName = child.child("winnerName").getValue(String.class);
                    String details = child.child("details").getValue(String.class);
                    historyList.add(new GameHistoryModel(idCounter++, dateStr != null ? dateStr : "", winnerName != null ? winnerName : "", details != null ? details : ""));
                }

                List<StatModel> allDerivedStats = deriveStatsFromHistory(historyList);

                List<StatModel> activeStats = new ArrayList<>();
                List<StatModel> trashStats = new ArrayList<>();

                for (StatModel statModel : allDerivedStats) {
                    String status = playerStatusMap.getOrDefault(statModel.getName(), "active");
                    if ("archived".equals(status)) {
                        trashStats.add(statModel);
                    } else {
                        activeStats.add(statModel);
                    }
                }

                listener.onStatsLoaded(activeStats, trashStats);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void listenToTeamStats(String teamCode, OnStatsDataListener listener) {
        if (teamCode == null || teamCode.isEmpty()) return;

        mDatabase.child("teams").child(teamCode).child("history").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<GameHistoryModel> historyList = new ArrayList<>();
                int idCounter = 1;
                for (DataSnapshot child : snapshot.getChildren()) {
                    String dateStr = child.child("dateStr").getValue(String.class);
                    String winnerName = child.child("winnerName").getValue(String.class);
                    String details = child.child("details").getValue(String.class);
                    historyList.add(new GameHistoryModel(idCounter++, dateStr != null ? dateStr : "", winnerName != null ? winnerName : "", details != null ? details : ""));
                }

                List<StatModel> statList = deriveStatsFromHistory(historyList);
                listener.onStatsLoaded(statList);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void listenToTeamHistory(String teamCode, OnHistoryDataListener listener) {
        if (teamCode == null || teamCode.isEmpty()) return;

        mDatabase.child("teams").child(teamCode).child("history").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<GameHistoryModel> list = new ArrayList<>();
                int idCounter = 1;
                for (DataSnapshot child : snapshot.getChildren()) {
                    String dateStr = child.child("dateStr").getValue(String.class);
                    String winnerName = child.child("winnerName").getValue(String.class);
                    String details = child.child("details").getValue(String.class);

                    list.add(new GameHistoryModel(idCounter++, dateStr != null ? dateStr : "", winnerName != null ? winnerName : "", details != null ? details : ""));
                }
                Collections.reverse(list); // Reverse so newest games appear FIRST at the top!
                listener.onHistoryLoaded(list);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private int getIntVal(DataSnapshot snap) {
        if (snap.exists() && snap.getValue() != null) {
            try { return Integer.parseInt(snap.getValue().toString()); } catch (Exception ignored) {}
        }
        return 0;
    }
}
