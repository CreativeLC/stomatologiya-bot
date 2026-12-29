package uz.booking.bot.bot;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.objects.Update;
import uz.booking.bot.bot.handler.UpdateHandler;
import uz.booking.bot.config.BotProperties;

@Slf4j
@Component
public class BookingTelegramBot extends TelegramLongPollingBot {

    private final BotProperties botProperties;
    private final UpdateHandler updateHandler;

    public BookingTelegramBot(BotProperties botProperties, UpdateHandler updateHandler) {
        super(botProperties.token());
        this.botProperties = botProperties;
        this.updateHandler = updateHandler;
    }

    @Override
    public String getBotUsername() {
        return botProperties.username();
    }

    @Override
    public void onUpdateReceived(Update update) {
        log.info("Update qabul qilindi: updateId={}, hasMessage={}, hasCallback={}",
                update != null ? update.getUpdateId() : null,
                update != null && update.hasMessage(),
                update != null && update.hasCallbackQuery());
        updateHandler.handle(update);
    }
}
