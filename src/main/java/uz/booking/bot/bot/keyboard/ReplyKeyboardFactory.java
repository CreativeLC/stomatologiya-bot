package uz.booking.bot.bot.keyboard;

import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;

import java.util.ArrayList;
import java.util.List;

public final class ReplyKeyboardFactory {

    public static final String BTN_WEBAPP = "🌐 Mini App (Onlayn bron)";
    public static final String BTN_BOOK = "📅 Navbat olish";
    public static final String BTN_MY_BOOKINGS = "📋 Mening navbatlarim";
    public static final String BTN_SERVICES = "ℹ️ Xizmatlar va narxlar";
    public static final String BTN_CONTACT = "📞 Aloqa / Manzil";
    public static final String BTN_SHARE_PHONE = "📱 Telefon raqamimni yuborish";

    private ReplyKeyboardFactory() {
    }

    public static ReplyKeyboardMarkup mainMenu() {
        return mainMenu(null);
    }

    public static ReplyKeyboardMarkup mainMenu(String webappUrl) {
        List<KeyboardRow> rows = new ArrayList<>();
        if (webappUrl != null && webappUrl.startsWith("https://")) {
            KeyboardButton webAppBtn = KeyboardButton.builder()
                    .text(BTN_WEBAPP)
                    .webApp(new WebAppInfo(webappUrl))
                    .build();
            KeyboardRow webRow = new KeyboardRow();
            webRow.add(webAppBtn);
            rows.add(webRow);
        }

        KeyboardRow row1 = new KeyboardRow();
        row1.add(BTN_BOOK);
        row1.add(BTN_MY_BOOKINGS);
        rows.add(row1);

        KeyboardRow row2 = new KeyboardRow();
        row2.add(BTN_SERVICES);
        row2.add(BTN_CONTACT);
        rows.add(row2);

        return ReplyKeyboardMarkup.builder()
                .keyboard(rows)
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
