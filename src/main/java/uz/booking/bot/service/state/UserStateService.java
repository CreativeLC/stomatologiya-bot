package uz.booking.bot.service.state;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import uz.booking.bot.config.AppProperties;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class UserStateService {

    private final AppProperties appProperties;
    private final Map<Long, UserSession> sessions = new ConcurrentHashMap<>();

    public UserSession getSession(Long telegramId) {
        UserSession session = sessions.computeIfAbsent(telegramId, id -> new UserSession());
        if (isExpired(session)) {
            UserSession fresh = new UserSession();
            sessions.put(telegramId, fresh);
            return fresh;
        }
        session.touch();
        return session;
    }

    public UserState getState(Long telegramId) {
        UserSession session = sessions.get(telegramId);
        if (session == null || isExpired(session)) {
            sessions.remove(telegramId);
            return UserState.NONE;
        }
        return session.getState();
    }

    public void setState(Long telegramId, UserState state) {
        UserSession session = getSession(telegramId);
        session.setState(state);
        session.touch();
    }

    public void reset(Long telegramId) {
        sessions.remove(telegramId);
    }

    @Scheduled(fixedDelay = 600_000)
    public void cleanupExpired() {
        sessions.entrySet().removeIf(entry -> isExpired(entry.getValue()));
    }

    private boolean isExpired(UserSession session) {
        Duration ttl = Duration.ofMinutes(appProperties.sessionTtlMinutes());
        return session.getUpdatedAt().plus(ttl).isBefore(Instant.now());
    }
}
