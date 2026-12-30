package uz.booking.bot.bot.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Contact;
import org.telegram.telegrambots.meta.api.objects.Message;
import uz.booking.bot.bot.MessageFormatter;
import uz.booking.bot.bot.TelegramSender;
import uz.booking.bot.bot.keyboard.InlineKeyboardFactory;
import uz.booking.bot.bot.keyboard.ReplyKeyboardFactory;
import uz.booking.bot.config.AppProperties;
import uz.booking.bot.config.BotProperties;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.entity.User;
import uz.booking.bot.entity.WorkingHours;
import uz.booking.bot.service.BookingConflictException;
import uz.booking.bot.service.BookingService;
import uz.booking.bot.service.ServiceCatalogService;
import uz.booking.bot.service.UserService;
import uz.booking.bot.service.WorkingHoursService;
import uz.booking.bot.service.state.UserState;
import uz.booking.bot.service.state.UserStateService;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ClientHandler {

    private final UserService userService;
    private final ServiceCatalogService serviceCatalogService;
    private final WorkingHoursService workingHoursService;
    private final BookingService bookingService;
    private final BookingFlowHandler bookingFlowHandler;
    private final UserStateService stateService;
    private final TelegramSender sender;
    private final AppProperties appProperties;
    private final BotProperties botProperties;

    public void handleStart(Message message) {
        org.telegram.telegrambots.meta.api.objects.User tgUser = message.getFrom();
        if (tgUser == null) {
            log.warn("/start xabarida getFrom() null keldi (chatId={})", message.getChatId());
            return;
        }
        String fullName = buildFullName(tgUser);
        Long chatId = message.getChatId();
        log.info("/start bosildi: telegramId={}, chatId={}, fullName='{}'", tgUser.getId(), chatId, fullName);

        try {
            stateService.reset(tgUser.getId());
            User user = userService.registerOrUpdate(tgUser.getId(), fullName);
            log.info("Foydalanuvchi bazada saqlandi/yangilandi: id={}, telegramId={}, role={}, hasPhone={}",
                    user.getId(), user.getTelegramId(), user.getRole(), user.hasPhoneNumber());

            if (!user.hasPhoneNumber()) {
                stateService.setState(tgUser.getId(), UserState.AWAITING_PHONE);
                String askPhone = "Assalomu alaykum, <b>" + MessageFormatter.escapeHtml(user.getFullName()) + "</b>! 👋\n\n"
                        + "🦷 <b>" + MessageFormatter.escapeHtml(appProperties.clinic().name()) + "</b> navbat botiga xush kelibsiz!\n\n"
                        + "Davom etish uchun iltimos, telefon raqamingizni quyidagi tugma orqali yuboring 👇";
                sender.sendHtml(chatId, askPhone, ReplyKeyboardFactory.requestContactKeyboard());
                return;
            }

            sendWelcomeMainMenu(chatId, user.getFullName());
        } catch (Exception ex) {
            log.error("/start buyrug'ini qayta ishlashda xatolik: telegramId={}, chatId={}", tgUser.getId(), chatId, ex);
            sender.sendHtml(chatId, "⚠️ Ro'yxatdan o'tishda xatolik yuz berdi. Iltimos, birozdan so'ng qayta urinib ko'ring.");
        }
    }

    public void handleCancelCommand(Message message) {
        stateService.reset(message.getFrom().getId());
        sender.sendHtml(
                message.getChatId(),
                "🔄 Jarayon bekor qilindi. Asosiy menyudan kerakli bo'limni tanlang:",
                ReplyKeyboardFactory.mainMenu(appProperties.webappUrl())
        );
    }

    public void handleContact(Message message) {
        Contact contact = message.getContact();
        Long telegramId = message.getFrom().getId();
        Long chatId = message.getChatId();

        if (contact == null || contact.getPhoneNumber() == null) {
            return;
        }
        if (contact.getUserId() != null && !contact.getUserId().equals(telegramId)) {
            sender.sendHtml(
                    chatId,
                    "⚠️ Iltimos, o'zingizning telefon raqamingizni tugma orqali yuboring.",
                    ReplyKeyboardFactory.requestContactKeyboard()
            );
            return;
        }

        String fullName = buildFullName(message.getFrom());
        userService.registerOrUpdate(telegramId, fullName);
        try {
            User updated = userService.updatePhoneNumber(telegramId, contact.getPhoneNumber());
            stateService.reset(telegramId);
            sender.sendHtml(
                    chatId,
                    "✅ Telefon raqamingiz saqlandi: <b>" + MessageFormatter.escapeHtml(updated.getPhoneNumber()) + "</b>",
                    ReplyKeyboardFactory.mainMenu(appProperties.webappUrl())
            );
            sendWelcomeMainMenu(chatId, updated.getFullName());
        } catch (IllegalArgumentException ex) {
            sender.sendHtml(
                    chatId,
                    "⚠️ Telefon raqam formati noto'g'ri. Iltimos, qayta urinib ko'ring.",
                    ReplyKeyboardFactory.requestContactKeyboard()
            );
        }
    }

    public boolean handleMenuText(Message message) {
        String text = message.getText();
        Long chatId = message.getChatId();
        Long telegramId = message.getFrom().getId();

        // Ro'yxatdan o'tmagan bo'lsa avtomatik saqlab qo'yamiz
        userService.registerOrUpdate(telegramId, buildFullName(message.getFrom()));

        return switch (text) {
            case ReplyKeyboardFactory.BTN_BOOK -> {
                bookingFlowHandler.startBooking(chatId, telegramId, null, null);
                yield true;
            }
            case ReplyKeyboardFactory.BTN_MY_BOOKINGS -> {
                stateService.reset(telegramId);
                showMyBookings(chatId, telegramId);
                yield true;
            }
            case ReplyKeyboardFactory.BTN_SERVICES -> {
                stateService.reset(telegramId);
                showServices(chatId);
                yield true;
            }
            case ReplyKeyboardFactory.BTN_CONTACT -> {
                stateService.reset(telegramId);
                showContact(chatId);
                yield true;
            }
            default -> false;
        };
    }

    public void handleCallback(CallbackQuery cb) {
        String data = cb.getData();
        Long chatId = cb.getMessage().getChatId();
        Integer messageId = cb.getMessage().getMessageId();
        Long telegramId = cb.getFrom().getId();
        String cbId = cb.getId();

        if (!data.startsWith("my:cancel:")) {
            sender.answerCallback(cbId);
            return;
        }

        Long bookingId;
        try {
            bookingId = Long.parseLong(data.substring("my:cancel:".length()));
        } catch (NumberFormatException e) {
            sender.answerCallback(cbId, "Noto'g'ri navbat raqami", true);
            return;
        }

        try {
            Booking cancelled = bookingService.cancelByUser(bookingId, telegramId);
            sender.answerCallback(cbId, "Navbat #" + bookingId + " bekor qilindi", false);
            sender.editHtml(chatId, messageId, MessageFormatter.clientBookingCard(cancelled), null);

            if (botProperties.adminId() > 0) {
                String notify = "⚠️ <b>Mijoz navbatni bekor qildi!</b>\n\n"
                        + "🎫 <b>Navbat:</b> #" + cancelled.getId() + "\n"
                        + "👤 <b>Mijoz:</b> " + MessageFormatter.escapeHtml(cancelled.getUser().getFullName()) + "\n"
                        + "📞 <b>Telefon:</b> " + MessageFormatter.escapeHtml(
                        cancelled.getUser().hasPhoneNumber() ? cancelled.getUser().getPhoneNumber() : "yo'q") + "\n"
                        + "🦷 <b>Xizmat:</b> " + MessageFormatter.escapeHtml(cancelled.getService().getName()) + "\n"
                        + "📅 <b>Sana:</b> " + MessageFormatter.formatDate(cancelled.getBookingDate()) + "\n"
                        + "🕐 <b>Vaqt:</b> " + MessageFormatter.formatTime(cancelled.getStartTime())
                        + " – " + MessageFormatter.formatTime(cancelled.getEndTime());
                sender.sendHtml(botProperties.adminId(), notify);
            }
        } catch (BookingConflictException | SecurityException | IllegalArgumentException ex) {
            sender.answerCallback(cbId, ex.getMessage(), true);
        }
    }

    private void showMyBookings(Long chatId, Long telegramId) {
        List<Booking> bookings = bookingService.getUpcomingBookingsForUser(telegramId);
        if (bookings.isEmpty()) {
            sender.sendHtml(
                    chatId,
                    "📋 Sizda hozircha faol navbatlar mavjud emas.\n\nYangi navbat olish uchun quyidagi tugmani bosing 👇",
                    InlineKeyboardFactory.startBookingShortcut(appProperties.webappUrl())
            );
            return;
        }

        sender.sendHtml(chatId, "📋 <b>Sizning faol navbatlaringiz (" + bookings.size() + " ta):</b>");
        for (Booking booking : bookings) {
            sender.sendHtml(
                    chatId,
                    MessageFormatter.clientBookingCard(booking),
                    InlineKeyboardFactory.cancelMyBooking(booking.getId())
            );
        }
    }

    private void showServices(Long chatId) {
        List<ServiceEntity> services = serviceCatalogService.getActiveServices();
        sender.sendHtml(
                chatId,
                MessageFormatter.servicesListMessage(appProperties.clinic().name(), services),
                InlineKeyboardFactory.startBookingShortcut(appProperties.webappUrl())
        );
    }

    private void showContact(Long chatId) {
        List<WorkingHours> hours = workingHoursService.getAll();
        sender.sendHtml(
                chatId,
                MessageFormatter.contactMessage(appProperties.clinic(), hours),
                ReplyKeyboardFactory.mainMenu(appProperties.webappUrl())
        );
    }

    private void sendWelcomeMainMenu(Long chatId, String fullName) {
        String text = "Xush kelibsiz, <b>" + MessageFormatter.escapeHtml(fullName) + "</b>! 😊\n\n"
                + "Kerakli bo'limni tanlang — <b>Mini App</b> orqali tezroq va qulayroq navbat olishingiz mumkin:";
        sender.sendHtml(chatId, text, ReplyKeyboardFactory.mainMenu(appProperties.webappUrl()));
    }

    public static String buildFullName(org.telegram.telegrambots.meta.api.objects.User tgUser) {
        if (tgUser == null) {
            return "Foydalanuvchi";
        }
        String first = tgUser.getFirstName() != null ? tgUser.getFirstName().trim() : "";
        String last = tgUser.getLastName() != null ? tgUser.getLastName().trim() : "";
        String full = (first + " " + last).trim();
        return full.isEmpty() ? "Foydalanuvchi" : full;
    }
}
