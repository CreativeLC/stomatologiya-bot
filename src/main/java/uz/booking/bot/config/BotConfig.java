package uz.booking.bot.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;
import uz.booking.bot.bot.BookingTelegramBot;

import java.time.Clock;

@Slf4j
@Configuration
public class BotConfig {

    @Bean
    public Clock appClock(AppProperties appProperties) {
        return Clock.system(appProperties.zoneId());
    }

    @Bean
    @ConditionalOnProperty(prefix = "telegram.bot", name = "enabled", havingValue = "true", matchIfMissing = true)
    public TelegramBotsApi telegramBotsApi(BookingTelegramBot bot, BotProperties botProperties) throws TelegramApiException {
        log.info("Bot konfiguratsiyasi o'qildi: username=@{}, tokenLength={}, adminId={}",
                botProperties.username(),
                botProperties.token() != null ? botProperties.token().length() : 0,
                botProperties.adminId());
        TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
        api.registerBot(bot);
        log.info("Telegram bot Long Polling rejimida muvaffaqiyatli ishga tushdi: @{}", bot.getBotUsername());
        return api;
    }
}
