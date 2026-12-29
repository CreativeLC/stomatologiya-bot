package uz.booking.bot.bot.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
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
import uz.booking.bot.service.state.UserSession;
import uz.booking.bot.service.state.UserState;
import uz.booking.bot.service.state.UserStateService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class BookingFlowHandler {

    private final UserService userService;
    private final ServiceCatalogService serviceCatalogService;
    private final WorkingHoursService workingHoursService;
    private final BookingService bookingService;
    private final UserStateService stateService;
    private final TelegramSender sender;
    private final AppProperties appProperties;
    private final BotProperties botProperties;
    private final Clock clock;

    public void startBooking(Long chatId, Long telegramId, Integer editMessageId, String callbackId) {
        Optional<User> userOpt = userService.findByTelegramId(telegramId);
        if (userOpt.isEmpty() || !userOpt.get().hasPhoneNumber()) {
            if (callbackId != null) {
                sender.answerCallback(callbackId, "Avval telefon raqamingizni yuboring", true);
            }
            stateService.setState(telegramId, UserState.AWAITING_PHONE);
            sender.sendHtml(
                    chatId,
                    "📱 Navbat olishdan oldin telefon raqamingizni yuboring.\nQuyidagi tugmani bosing 👇",
                    ReplyKeyboardFactory.requestContactKeyboard()
            );
            return;
        }

        List<ServiceEntity> services = serviceCatalogService.getActiveServices();
        if (services.isEmpty()) {
            String text = "😔 Hozircha mavjud xizmatlar yo'q. Iltimos, keyinroq urinib ko'ring.";
            if (editMessageId != null) {
                sender.editHtml(chatId, editMessageId, text, null);
            } else {
                sender.sendHtml(chatId, text, ReplyKeyboardFactory.mainMenu());
            }
            return;
        }

        UserSession session = stateService.getSession(telegramId);
        session.clearBookingDraft();
        session.setState(UserState.BOOKING_SELECT_SERVICE);

        String text = "🦷 <b>1/4-qadam: Xizmat turini tanlang</b>\n\nQuyidagi ro'yxatdan kerakli xizmatni tanlang:";
        if (editMessageId != null) {
            sender.editHtml(chatId, editMessageId, text, InlineKeyboardFactory.serviceSelection(services));
        } else {
            sender.sendHtml(chatId, text, InlineKeyboardFactory.serviceSelection(services));
        }
    }

    public void handleCallback(CallbackQuery cb) {
        String data = cb.getData();
        Long chatId = cb.getMessage().getChatId();
        Integer messageId = cb.getMessage().getMessageId();
        Long telegramId = cb.getFrom().getId();
        String cbId = cb.getId();

        if (data.equals("bk:start")) {
            sender.answerCallback(cbId);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        if (data.equals("bk:cancel")) {
            stateService.reset(telegramId);
            sender.answerCallback(cbId, "Bekor qilindi", false);
            sender.editHtml(chatId, messageId, "❌ Navbat olish bekor qilindi.", null);
            return;
        }

        if (data.startsWith("bk:svc:")) {
            Long serviceId = parseLong(data.substring("bk:svc:".length()));
            handleServiceSelected(chatId, messageId, telegramId, cbId, serviceId);
            return;
        }

        if (data.startsWith("bk:off:")) {
            sender.answerCallback(cbId, "Bu kun dam olish kuni! Boshqa sanani tanlang.", true);
            return;
        }

        if (data.startsWith("bk:date:")) {
            LocalDate date = parseDate(data.substring("bk:date:".length()));
            handleDateSelected(chatId, messageId, telegramId, cbId, date);
            return;
        }

        if (data.startsWith("bk:time:")) {
            LocalTime time = parseTime(data.substring("bk:time:".length()));
            handleTimeSelected(chatId, messageId, telegramId, cbId, time);
            return;
        }

        if (data.equals("bk:confirm")) {
            handleConfirm(chatId, messageId, telegramId, cbId);
            return;
        }

        if (data.equals("bk:back:svc")) {
            sender.answerCallback(cbId);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        if (data.equals("bk:back:date")) {
            UserSession session = stateService.getSession(telegramId);
            if (session.getSelectedServiceId() == null) {
                sender.answerCallback(cbId, "Qaytadan boshlang", false);
                startBooking(chatId, telegramId, messageId, null);
                return;
            }
            handleServiceSelected(chatId, messageId, telegramId, cbId, session.getSelectedServiceId());
            return;
        }

        if (data.equals("bk:back:time")) {
            UserSession session = stateService.getSession(telegramId);
            if (session.getSelectedServiceId() == null || session.getSelectedDate() == null) {
                sender.answerCallback(cbId, "Qaytadan boshlang", false);
                startBooking(chatId, telegramId, messageId, null);
                return;
            }
            handleDateSelected(chatId, messageId, telegramId, cbId, session.getSelectedDate());
            return;
        }

        sender.answerCallback(cbId);
    }

    private void handleServiceSelected(Long chatId, Integer messageId, Long telegramId, String cbId, Long serviceId) {
        if (serviceId == null) {
            sender.answerCallback(cbId, "Noto'g'ri xizmat", true);
            return;
        }
        Optional<ServiceEntity> serviceOpt = serviceCatalogService.findById(serviceId)
                .filter(ServiceEntity::isActive);
        if (serviceOpt.isEmpty()) {
            sender.answerCallback(cbId, "Bu xizmat endi mavjud emas", true);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        ServiceEntity service = serviceOpt.get();
        UserSession session = stateService.getSession(telegramId);
        session.setSelectedServiceId(service.getId());
        session.setSelectedDate(null);
        session.setSelectedTime(null);
        session.setState(UserState.BOOKING_SELECT_DATE);

        Map<Integer, WorkingHours> hoursMap = workingHoursService.getAll().stream()
                .collect(Collectors.toMap(WorkingHours::getDayOfWeek, Function.identity()));

        LocalDate today = LocalDate.now(clock);
        String text = "📅 <b>2/4-qadam: Sanani tanlang</b>\n\n"
                + "🦷 Xizmat: <b>" + MessageFormatter.escapeHtml(service.getName()) + "</b>\n"
                + "⏱ Davomiyligi: " + service.getDurationMinutes() + " daq | 💰 " + MessageFormatter.formatPrice(service.getPrice()) + "\n\n"
                + "Quyidagi sanalardan birini tanlang:";

        sender.answerCallback(cbId);
        sender.editHtml(
                chatId,
                messageId,
                text,
                InlineKeyboardFactory.dateSelection(today, appProperties.bookingDaysAhead(), hoursMap)
        );
    }

    private void handleDateSelected(Long chatId, Integer messageId, Long telegramId, String cbId, LocalDate date) {
        UserSession session = stateService.getSession(telegramId);
        Long serviceId = session.getSelectedServiceId();
        if (serviceId == null || date == null) {
            sender.answerCallback(cbId, "Sessiya muddati tugadi, qaytadan boshlang", true);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        Optional<ServiceEntity> serviceOpt = serviceCatalogService.findById(serviceId)
                .filter(ServiceEntity::isActive);
        if (serviceOpt.isEmpty()) {
            sender.answerCallback(cbId, "Xizmat topilmadi", true);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        ServiceEntity service = serviceOpt.get();
        List<LocalTime> slots = bookingService.getAvailableSlots(serviceId, date);

        session.setSelectedDate(date);
        session.setSelectedTime(null);
        session.setState(UserState.BOOKING_SELECT_TIME);

        if (slots.isEmpty()) {
            sender.answerCallback(cbId, "Bu kunda bo'sh vaqt qolmadi", true);
            String emptyText = "😔 <b>" + MessageFormatter.formatDate(date) + "</b> sanasida <b>"
                    + MessageFormatter.escapeHtml(service.getName()) + "</b> uchun bo'sh vaqt qolmagan.\n\n"
                    + "Iltimos, boshqa sana tanlang:";
            Map<Integer, WorkingHours> hoursMap = workingHoursService.getAll().stream()
                    .collect(Collectors.toMap(WorkingHours::getDayOfWeek, Function.identity()));
            sender.editHtml(
                    chatId,
                    messageId,
                    emptyText,
                    InlineKeyboardFactory.dateSelection(LocalDate.now(clock), appProperties.bookingDaysAhead(), hoursMap)
            );
            return;
        }

        String text = "🕐 <b>3/4-qadam: Bo'sh vaqtni tanlang</b>\n\n"
                + "🦷 Xizmat: <b>" + MessageFormatter.escapeHtml(service.getName()) + "</b>\n"
                + "📅 Sana: <b>" + MessageFormatter.formatDate(date) + "</b>\n\n"
                + "Qulay vaqtni tanlang:";

        sender.answerCallback(cbId);
        sender.editHtml(chatId, messageId, text, InlineKeyboardFactory.timeSlots(slots));
    }

    private void handleTimeSelected(Long chatId, Integer messageId, Long telegramId, String cbId, LocalTime time) {
        UserSession session = stateService.getSession(telegramId);
        Long serviceId = session.getSelectedServiceId();
        LocalDate date = session.getSelectedDate();

        if (serviceId == null || date == null || time == null) {
            sender.answerCallback(cbId, "Sessiya muddati tugadi, qaytadan boshlang", true);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        Optional<ServiceEntity> serviceOpt = serviceCatalogService.findById(serviceId)
                .filter(ServiceEntity::isActive);
        if (serviceOpt.isEmpty()) {
            sender.answerCallback(cbId, "Xizmat topilmadi", true);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        session.setSelectedTime(time);
        session.setState(UserState.BOOKING_CONFIRM);

        String preview = "4/4-qadam — " + MessageFormatter.bookingConfirmPreview(serviceOpt.get(), date, time);
        sender.answerCallback(cbId);
        sender.editHtml(chatId, messageId, preview, InlineKeyboardFactory.confirmBooking());
    }

    private void handleConfirm(Long chatId, Integer messageId, Long telegramId, String cbId) {
        UserSession session = stateService.getSession(telegramId);
        Long serviceId = session.getSelectedServiceId();
        LocalDate date = session.getSelectedDate();
        LocalTime time = session.getSelectedTime();

        if (serviceId == null || date == null || time == null) {
            sender.answerCallback(cbId, "Sessiya muddati tugadi, qaytadan boshlang", true);
            startBooking(chatId, telegramId, messageId, null);
            return;
        }

        try {
            Booking booking = bookingService.createBooking(telegramId, serviceId, date, time);
            stateService.reset(telegramId);

            sender.answerCallback(cbId, "✅ Navbatingiz saqlandi!", false);
            sender.editHtml(chatId, messageId, MessageFormatter.bookingCreatedClientMessage(booking), null);

            notifyAdminNewBooking(booking);
        } catch (BookingConflictException ex) {
            sender.answerCallback(cbId, ex.getMessage(), true);
            // Bo'sh vaqtlarni yangilab ko'rsatish
            List<LocalTime> freshSlots = bookingService.getAvailableSlots(serviceId, date);
            if (freshSlots.isEmpty()) {
                Map<Integer, WorkingHours> hoursMap = workingHoursService.getAll().stream()
                        .collect(Collectors.toMap(WorkingHours::getDayOfWeek, Function.identity()));
                sender.editHtml(
                        chatId,
                        messageId,
                        "⚠️ " + MessageFormatter.escapeHtml(ex.getMessage()) + "\n\nBoshqa sana tanlang:",
                        InlineKeyboardFactory.dateSelection(LocalDate.now(clock), appProperties.bookingDaysAhead(), hoursMap)
                );
            } else {
                session.setSelectedTime(null);
                session.setState(UserState.BOOKING_SELECT_TIME);
                sender.editHtml(
                        chatId,
                        messageId,
                        "⚠️ " + MessageFormatter.escapeHtml(ex.getMessage()) + "\n\nQuyidagi bo'sh vaqtlardan birini tanlang:",
                        InlineKeyboardFactory.timeSlots(freshSlots)
                );
            }
        }
    }

    private void notifyAdminNewBooking(Booking booking) {
        if (botProperties.adminId() <= 0) {
            return;
        }
        sender.sendHtml(
                botProperties.adminId(),
                MessageFormatter.newBookingAdminNotification(booking),
                InlineKeyboardFactory.adminBookingActions(booking)
        );
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (Exception e) {
            return null;
        }
    }

    private LocalTime parseTime(String value) {
        try {
            return LocalTime.parse(value, InlineKeyboardFactory.CB_TIME_FMT);
        } catch (Exception e) {
            return null;
        }
    }
}
