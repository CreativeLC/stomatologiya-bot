package uz.booking.bot.bot;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.DefaultAbsSender;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageReplyMarkup;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboard;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import uz.booking.bot.config.BotProperties;

@Slf4j
@Component
public class TelegramSender {

    private final DefaultAbsSender sender;

    public TelegramSender(BotProperties botProperties) {
        this.sender = new DefaultAbsSender(new DefaultBotOptions(), botProperties.token()) {
        };
    }

    public void sendHtml(Long chatId, String html) {
        sendHtml(chatId, html, null);
    }

    public void sendHtml(Long chatId, String html, ReplyKeyboard replyMarkup) {
        SendMessage msg = SendMessage.builder()
                .chatId(String.valueOf(chatId))
                .text(html)
                .parseMode("HTML")
                .disableWebPagePreview(true)
                .replyMarkup(replyMarkup)
                .build();
        try {
            sender.execute(msg);
            log.info("Xabar yuborildi (chatId={})", chatId);
        } catch (TelegramApiException e) {
            log.error("Xabar yuborishda xatolik (chatId={}): {}", chatId, e.getMessage(), e);
        }
    }

    public void editHtml(Long chatId, Integer messageId, String html, InlineKeyboardMarkup replyMarkup) {
        EditMessageText edit = EditMessageText.builder()
                .chatId(String.valueOf(chatId))
                .messageId(messageId)
                .text(html)
                .parseMode("HTML")
                .disableWebPagePreview(true)
                .replyMarkup(replyMarkup)
                .build();
        try {
            sender.execute(edit);
        } catch (TelegramApiException e) {
            String err = e.getMessage() == null ? "" : e.getMessage();
            if (err.contains("message is not modified")) {
                return;
            }
            log.warn("Xabarni tahrirlashda xatolik (chatId={}, msgId={}): {}", chatId, messageId, err);
        }
    }

    public void editReplyMarkup(Long chatId, Integer messageId, InlineKeyboardMarkup replyMarkup) {
        EditMessageReplyMarkup edit = EditMessageReplyMarkup.builder()
                .chatId(String.valueOf(chatId))
                .messageId(messageId)
                .replyMarkup(replyMarkup)
                .build();
        try {
            sender.execute(edit);
        } catch (TelegramApiException e) {
            String err = e.getMessage() == null ? "" : e.getMessage();
            if (!err.contains("message is not modified")) {
                log.warn("Tugmalarni yangilashda xatolik (chatId={}, msgId={}): {}", chatId, messageId, err);
            }
        }
    }

    public void answerCallback(String callbackQueryId, String text, boolean alert) {
        AnswerCallbackQuery answer = AnswerCallbackQuery.builder()
                .callbackQueryId(callbackQueryId)
                .text(text)
                .showAlert(alert)
                .build();
        try {
            sender.execute(answer);
        } catch (TelegramApiException e) {
            log.debug("Callback javob berishda xatolik: {}", e.getMessage());
        }
    }

    public void answerCallback(String callbackQueryId) {
        answerCallback(callbackQueryId, null, false);
    }
}
