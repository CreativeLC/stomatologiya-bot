package uz.booking.bot.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "telegram.bot")
public record BotProperties(
        @NotBlank(message = "BOT_TOKEN muhit o'zgaruvchisi kiritilishi shart")
        String token,
        @NotBlank(message = "BOT_USERNAME muhit o'zgaruvchisi kiritilishi shart")
        String username,
        long adminId
) {
    public boolean isAdmin(Long telegramId) {
        return telegramId != null && adminId > 0 && telegramId == adminId;
    }
}
