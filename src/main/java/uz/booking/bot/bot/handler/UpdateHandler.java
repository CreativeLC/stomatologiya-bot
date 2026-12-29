package uz.booking.bot.bot.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import uz.booking.bot.bot.TelegramSender;
import uz.booking.bot.bot.keyboard.ReplyKeyboardFactory;
import uz.booking.bot.service.state.UserState;
import uz.booking.bot.service.state.UserStateService;

@Slf4j
@Component
@RequiredArgsConstructor
public class UpdateHandler {

    private final ClientHandler clientHandler;
    private final BookingFlowHandler bookingFlowHandler;
    private final AdminHandler adminHandler;
    private final UserStateService stateService;
    private final TelegramSender sender;

    public void handle(Update update) {
        try {
            if (update.hasCallbackQuery()) {
                routeCallback(update.getCallbackQuery());
            } else if (update.hasMessage()) {
                routeMessage(update.getMessage());
            }
        } catch (Exception ex) {
            log.error("Update qayta ishlashda kutilmagan xatolik", ex);
            Long chatId = extractChatId(update);
            if (chatId != null) {
                sender.sendHtml(
                        chatId,
                        "⚠️ Kutilmagan xatolik yuz berdi. Iltimos, birozdan so'ng qayta urinib ko'ring yoki /start ni bosing.",
                        ReplyKeyboardFactory.mainMenu()
                );
            }
        }
    }

    private void routeCallback(CallbackQuery cb) {
        String data = cb.getData();
        if (data == null) {
            sender.answerCallback(cb.getId());
            return;
        }
        if (data.startsWith("bk:")) {
            bookingFlowHandler.handleCallback(cb);
        } else if (data.startsWith("my:")) {
            clientHandler.handleCallback(cb);
        } else if (data.startsWith("adm:")) {
            adminHandler.handleCallback(cb);
        } else {
            sender.answerCallback(cb.getId());
        }
    }

    private void routeMessage(Message message) {
        if (message.getFrom() == null) {
            log.warn("Message.getFrom() null keldi (chatId={}), o'tkazib yuborildi", message.getChatId());
            return;
        }
        if (message.hasContact()) {
            log.info("Kontakt keldi: userId={}, chatId={}", message.getFrom().getId(), message.getChatId());
            clientHandler.handleContact(message);
            return;
        }
        if (!message.hasText()) {
            return;
        }

        String text = message.getText().trim();
        Long userId = message.getFrom().getId();
        log.info("Matnli xabar: userId={}, chatId={}, text='{}'", userId, message.getChatId(), text);

        // Buyruqlar har doim birinchi navbatda ishlaydi (/start va /start@bot_username ham)
        if (text.equals("/start") || text.startsWith("/start ") || text.startsWith("/start@")) {
            clientHandler.handleStart(message);
            return;
        }
        if (text.equals("/admin") || text.startsWith("/admin@")) {
            adminHandler.handleAdminCommand(message);
            return;
        }
        if (text.equals("/cancel") || text.startsWith("/cancel@")) {
            clientHandler.handleCancelCommand(message);
            return;
        }

        // Asosiy menyu tugmalari (agar bosilsa, faol admin/bron input holatini tozalaydi)
        if (clientHandler.handleMenuText(message)) {
            return;
        }

        // Holatga bog'liq matn kiritish
        UserState state = stateService.getState(userId);
        if (state == UserState.AWAITING_PHONE) {
            sender.sendHtml(
                    message.getChatId(),
                    "📱 Iltimos, quyidagi tugmani bosib telefon raqamingizni yuboring 👇",
                    ReplyKeyboardFactory.requestContactKeyboard()
            );
            return;
        }

        if (state.name().startsWith("ADMIN_")) {
            adminHandler.handleStateInput(message, state);
            return;
        }

        sender.sendHtml(
                message.getChatId(),
                "Asosiy menyudan kerakli bo'limni tanlang 👇",
                ReplyKeyboardFactory.mainMenu()
        );
    }

    private Long extractChatId(Update update) {
        if (update.hasMessage()) {
            return update.getMessage().getChatId();
        }
        if (update.hasCallbackQuery() && update.getCallbackQuery().getMessage() != null) {
            return update.getCallbackQuery().getMessage().getChatId();
        }
        return null;
    }
}
