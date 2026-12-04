package com.rtca.service;

import com.rtca.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserPresenceService {

    private static final long DB_SYNC_THROTTLE_MS = 20_000L;
    private static final long ONLINE_WINDOW_SECONDS = 65L;

    // Maps userId -> Set of STOMP Session IDs (local instance)
    private final ConcurrentHashMap<Long, Set<String>> userSessions = new ConcurrentHashMap<>();
    // Maps userId -> Last DB heartbeat timestamp in epoch ms
    private final ConcurrentHashMap<Long, Long> lastDbHeartbeatMs = new ConcurrentHashMap<>();

    private final UserRepository userRepository;

    @Autowired
    public UserPresenceService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public boolean userConnected(Long userId, String sessionId) {
        userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(sessionId);
        touchUserPresence(userId, true);
        return userSessions.get(userId).size() == 1;
    }

    @Transactional
    public boolean userDisconnected(Long userId, String sessionId) {
        Set<String> sessions = userSessions.get(userId);
        if (sessions != null) {
            sessions.remove(sessionId);
            if (sessions.isEmpty()) {
                userSessions.remove(userId);
                lastDbHeartbeatMs.remove(userId);
                userRepository.updateLastSeenAt(userId, LocalDateTime.now().minusMinutes(5));
                return true; // User is now fully offline across all tabs
            }
        }
        return false;
    }

    @Transactional
    public void touchUserPresence(Long userId, boolean force) {
        if (userId == null) return;
        long now = System.currentTimeMillis();
        Long lastSync = lastDbHeartbeatMs.get(userId);
        if (force || lastSync == null || (now - lastSync) >= DB_SYNC_THROTTLE_MS) {
            lastDbHeartbeatMs.put(userId, now);
            userRepository.updateLastSeenAt(userId, LocalDateTime.now());
        }
    }

    public boolean isUserOnline(Long userId) {
        Set<String> sessions = userSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    @Transactional(readOnly = true)
    public Set<Long> getOnlineUserIds() {
        Set<Long> online = new HashSet<>(userSessions.keySet());
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(ONLINE_WINDOW_SECONDS);
        online.addAll(userRepository.findIdsSeenSince(cutoff));
        return online;
    }
}
