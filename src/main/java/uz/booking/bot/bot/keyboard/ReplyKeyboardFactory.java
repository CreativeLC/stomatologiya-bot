package uz.booking.bot.bot.keyboard;

import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.List;

public final class ReplyKeyboardFactory {

    public static final String BTN_BOOK = "📅 Navbat olish";
    public static final String BTN_MY_BOOKINGS = "📋 Mening navbatlarim";
    public static final String BTN_SERVICES = "ℹ️ Xizmatlar va narxlar";
    public static final String BTN_CONTACT = "📞 Aloqa / Manzil";
    public static final String BTN_SHARE_PHONE = "📱 Telefon raqamimni yuborish";

    private ReplyKeyboardFactory() {
    }

    public static ReplyKeyboardMarkup mainMenu() {
        KeyboardRow row1 = new KeyboardRow();
        row1.add(BTN_BOOK);
        row1.add(BTN_MY_BOOKINGS);

        KeyboardRow row2 = new KeyboardRow();
        row2.add(BTN_SERVICES);
        row2.add(BTN_CONTACT);

        return ReplyKeyboardMarkup.builder()
                .keyboard(List.of(row1, row2))
                .resizeKeyboard(true)
                .build();
    }

    public static ReplyKeyboardMarkup requestContactKeyboard() {
        KeyboardButton phoneBtn = KeyboardButton.builder()
                .text(BTN_SHARE_PHONE)
                .requestContact(true)
                .build();

        KeyboardRow row = new KeyboardRow();
        row.add(phoneBtn);

        return ReplyKeyboardMarkup.builder()
                .keyboard(List.of(row))
                .resizeKeyboard(true)
                .oneTimeKeyboard(true)
                .build();
    }
}
