package uz.booking.bot.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.booking.bot.config.BotProperties;
import uz.booking.bot.entity.Role;
import uz.booking.bot.entity.User;
import uz.booking.bot.repository.UserRepository;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final BotProperties botProperties;

    @Transactional
    public User registerOrUpdate(Long telegramId, String fullName) {
        String safeName = (fullName == null || fullName.isBlank()) ? "Foydalanuvchi" : fullName.trim();
        if (safeName.length() > 255) {
            safeName = safeName.substring(0, 255);
        }
        final String finalName = safeName;
        Role expectedRole = botProperties.isAdmin(telegramId) ? Role.ADMIN : Role.USER;

        return userRepository.findByTelegramId(telegramId)
                .map(existing -> {
                    boolean changed = false;
                    if (!finalName.equals(existing.getFullName())) {
                        existing.setFullName(finalName);
                        changed = true;
                    }
                    if (existing.getRole() != expectedRole) {
                        existing.setRole(expectedRole);
                        changed = true;
                    }
                    return changed ? userRepository.save(existing) : existing;
                })
                .orElseGet(() -> userRepository.save(User.builder()
                        .telegramId(telegramId)
                        .fullName(finalName)
                        .role(expectedRole)
                        .build()));
    }

    @Transactional
    public User updatePhoneNumber(Long telegramId, String rawPhone) {
        User user = userRepository.findByTelegramId(telegramId)
                .orElseThrow(() -> new IllegalStateException("Foydalanuvchi topilmadi: " + telegramId));
        String normalized = normalizePhone(rawPhone);
        user.setPhoneNumber(normalized);
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public Optional<User> findByTelegramId(Long telegramId) {
        return userRepository.findByTelegramId(telegramId);
    }

    public static String normalizePhone(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new IllegalArgumentException("Telefon raqam bo'sh bo'lishi mumkin emas");
        }
        String digits = rawPhone.replaceAll("[^\\d]", "");
        if (digits.length() < 9 || digits.length() > 15) {
            throw new IllegalArgumentException("Telefon raqam formati noto'g'ri");
        }
        return "+" + digits;
    }
}
