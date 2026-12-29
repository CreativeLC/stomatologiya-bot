package uz.booking.bot.bot.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import uz.booking.bot.bot.MessageFormatter;
import uz.booking.bot.bot.TelegramSender;
import uz.booking.bot.bot.keyboard.InlineKeyboardFactory;
import uz.booking.bot.config.BotProperties;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.BookingStatus;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.entity.WorkingHours;
import uz.booking.bot.service.BookingConflictException;
import uz.booking.bot.service.BookingService;
import uz.booking.bot.service.ServiceCatalogService;
import uz.booking.bot.service.WorkingHoursService;
import uz.booking.bot.service.state.UserSession;
import uz.booking.bot.service.state.UserState;
import uz.booking.bot.service.state.UserStateService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminHandler {

    private static final Pattern TIME_RANGE_PATTERN = Pattern.compile("^(\\d{1,2}:\\d{2})\\s*[-–]\\s*(\\d{1,2}:\\d{2})$");

    private final BotProperties botProperties;
    private final BookingService bookingService;
    private final ServiceCatalogService serviceCatalogService;
    private final WorkingHoursService workingHoursService;
    private final UserStateService stateService;
    private final TelegramSender sender;
    private final Clock clock;

    public void handleAdminCommand(Message message) {
        Long userId = message.getFrom().getId();
        Long chatId = message.getChatId();

        if (!botProperties.isAdmin(userId)) {
            sender.sendHtml(chatId, "⛔ Sizda admin paneliga kirish huquqi yo'q.");
            return;
        }

        stateService.reset(userId);
        sender.sendHtml(
                chatId,
                "🛠 <b>Admin paneli</b>\n\nKerakli bo'limni tanlang:",
                InlineKeyboardFactory.adminMenu()
        );
    }

    public void handleCallback(CallbackQuery cb) {
        Long userId = cb.getFrom().getId();
        Long chatId = cb.getMessage().getChatId();
        Integer messageId = cb.getMessage().getMessageId();
        String data = cb.getData();
        String cbId = cb.getId();

        if (!botProperties.isAdmin(userId)) {
            sender.answerCallback(cbId, "⛔ Ruxsat berilmagan", true);
            return;
        }

        if (data.equals("adm:close")) {
            stateService.reset(userId);
            sender.answerCallback(cbId);
            sender.editHtml(chatId, messageId, "🛠 Admin paneli yopildi.", null);
            return;
        }

        if (data.equals("adm:menu") || data.equals("adm:cancel_input")) {
            stateService.reset(userId);
            sender.answerCallback(cbId);
            sender.editHtml(
                    chatId,
                    messageId,
                    "🛠 <b>Admin paneli</b>\n\nKerakli bo'limni tanlang:",
                    InlineKeyboardFactory.adminMenu()
            );
            return;
        }

        if (data.equals("adm:today")) {
            sender.answerCallback(cbId);
            showBookingsForDate(chatId, LocalDate.now(clock), "Bugungi navbatlar");
            return;
        }

        if (data.equals("adm:tomorrow")) {
            sender.answerCallback(cbId);
            showBookingsForDate(chatId, LocalDate.now(clock).plusDays(1), "Ertangi navbatlar");
            return;
        }

        if (data.startsWith("adm:bk:")) {
            handleBookingStatusAction(cb, data.substring("adm:bk:".length()));
            return;
        }

        if (data.equals("adm:services")) {
            sender.answerCallback(cbId);
            showServicesMenu(chatId, messageId);
            return;
        }

        if (data.startsWith("adm:svc:")) {
            handleServiceCallback(cb, data.substring("adm:svc:".length()));
            return;
        }

        if (data.equals("adm:hours")) {
            sender.answerCallback(cbId);
            showWorkingHoursMenu(chatId, messageId);
            return;
        }

        if (data.startsWith("adm:hr:")) {
            handleWorkingHoursCallback(cb, data.substring("adm:hr:".length()));
            return;
        }

        sender.answerCallback(cbId);
    }

    public boolean handleStateInput(Message message, UserState state) {
        Long userId = message.getFrom().getId();
        Long chatId = message.getChatId();
        if (!botProperties.isAdmin(userId)) {
            stateService.reset(userId);
            return false;
        }

        String text = message.getText().trim();
        UserSession session = stateService.getSession(userId);

        return switch (state) {
            case ADMIN_ADD_SERVICE_NAME -> {
                if (text.length() < 2 || text.length() > 150) {
                    sender.sendHtml(chatId, "⚠️ Xizmat nomi 2–150 ta belgidan iborat bo'lsin:", InlineKeyboardFactory.adminCancelInput());
                    yield true;
                }
                session.setDraftServiceName(text);
                session.setState(UserState.ADMIN_ADD_SERVICE_DURATION);
                sender.sendHtml(chatId, "⏱ Xizmat davomiyligini daqiqada kiriting (masalan: <code>30</code> yoki <code>60</code>):",
                        InlineKeyboardFactory.adminCancelInput());
                yield true;
            }
            case ADMIN_ADD_SERVICE_DURATION -> {
                Integer duration = parsePositiveInt(text);
                if (duration == null || duration > 480) {
                    sender.sendHtml(chatId, "⚠️ Iltimos, 1 dan 480 gacha bo'lgan butun son kiriting:", InlineKeyboardFactory.adminCancelInput());
                    yield true;
                }
                session.setDraftServiceDuration(duration);
                session.setState(UserState.ADMIN_ADD_SERVICE_PRICE);
                sender.sendHtml(chatId, "💰 Xizmat narxini so'mda kiriting (masalan: <code>150000</code>):",
                        InlineKeyboardFactory.adminCancelInput());
                yield true;
            }
            case ADMIN_ADD_SERVICE_PRICE -> {
                BigDecimal price = parsePrice(text);
                if (price == null) {
                    sender.sendHtml(chatId, "⚠️ Narxni to'g'ri raqam ko'rinishida kiriting (masalan: <code>150000</code>):",
                            InlineKeyboardFactory.adminCancelInput());
                    yield true;
                }
                ServiceEntity created = serviceCatalogService.createService(
                        session.getDraftServiceName(),
                        session.getDraftServiceDuration(),
                        price
                );
                stateService.reset(userId);
                sender.sendHtml(
                        chatId,
                        "✅ Yangi xizmat qo'shildi!\n\n" + MessageFormatter.serviceDetailsAdmin(created),
                        InlineKeyboardFactory.adminServiceManage(created)
                );
                yield true;
            }
            case ADMIN_EDIT_SERVICE_NAME -> {
                if (text.length() < 2 || text.length() > 150) {
                    sender.sendHtml(chatId, "⚠️ Xizmat nomi 2–150 ta belgidan iborat bo'lsin:", InlineKeyboardFactory.adminCancelInput());
                    yield true;
                }
                ServiceEntity updated = serviceCatalogService.updateName(session.getEditingServiceId(), text);
                stateService.reset(userId);
                sender.sendHtml(chatId, "✅ Nomi yangilandi!\n\n" + MessageFormatter.serviceDetailsAdmin(updated),
                        InlineKeyboardFactory.adminServiceManage(updated));
                yield true;
            }
            case ADMIN_EDIT_SERVICE_DURATION -> {
                Integer duration = parsePositiveInt(text);
                if (duration == null || duration > 480) {
                    sender.sendHtml(chatId, "⚠️ Iltimos, 1 dan 480 gacha bo'lgan butun son kiriting:", InlineKeyboardFactory.adminCancelInput());
                    yield true;
                }
                ServiceEntity updated = serviceCatalogService.updateDuration(session.getEditingServiceId(), duration);
                stateService.reset(userId);
                sender.sendHtml(chatId, "✅ Davomiyligi yangilandi!\n\n" + MessageFormatter.serviceDetailsAdmin(updated),
                        InlineKeyboardFactory.adminServiceManage(updated));
                yield true;
            }
            case ADMIN_EDIT_SERVICE_PRICE -> {
                BigDecimal price = parsePrice(text);
                if (price == null) {
                    sender.sendHtml(chatId, "⚠️ Narxni to'g'ri raqam ko'rinishida kiriting:", InlineKeyboardFactory.adminCancelInput());
                    yield true;
                }
                ServiceEntity updated = serviceCatalogService.updatePrice(session.getEditingServiceId(), price);
                stateService.reset(userId);
                sender.sendHtml(chatId, "✅ Narxi yangilandi!\n\n" + MessageFormatter.serviceDetailsAdmin(updated),
                        InlineKeyboardFactory.adminServiceManage(updated));
                yield true;
            }
            case ADMIN_EDIT_WORKING_HOURS -> {
                handleWorkingHoursTextInput(chatId, userId, session.getEditingDayOfWeek(), text);
                yield true;
            }
            default -> false;
        };
    }

    private void showBookingsForDate(Long chatId, LocalDate date, String title) {
        List<Booking> bookings = bookingService.getBookingsForDate(date);
        String header = "📅 <b>" + title + " (" + MessageFormatter.formatDate(date) + ")</b>";
        if (bookings.isEmpty()) {
            sender.sendHtml(
                    chatId,
                    header + "\n\nBu kunga hech qanday navbat yo'q.",
                    InlineKeyboardFactory.backToAdminMenu()
            );
            return;
        }
        sender.sendHtml(chatId, header + "\nJami: <b>" + bookings.size() + " ta</b>");
        for (Booking booking : bookings) {
            sender.sendHtml(
                    chatId,
                    MessageFormatter.adminBookingCard(booking),
                    InlineKeyboardFactory.adminBookingActions(booking)
            );
        }
    }

    private void handleBookingStatusAction(CallbackQuery cb, String payload) {
        String[] parts = payload.split(":");
        if (parts.length != 2) {
            sender.answerCallback(cb.getId(), "Noto'g'ri buyruq", true);
            return;
        }
        BookingStatus target;
        Long bookingId;
        try {
            target = BookingStatus.valueOf(parts[0]);
            bookingId = Long.parseLong(parts[1]);
        } catch (Exception e) {
            sender.answerCallback(cb.getId(), "Noto'g'ri parametr", true);
            return;
        }

        try {
            Booking updated = bookingService.updateStatusByAdmin(bookingId, target);
            sender.answerCallback(cb.getId(), "Holat yangilandi: " + target.getLabel(), false);
            sender.editHtml(
                    cb.getMessage().getChatId(),
                    cb.getMessage().getMessageId(),
                    MessageFormatter.adminBookingCard(updated),
                    InlineKeyboardFactory.adminBookingActions(updated)
            );
            notifyClientStatusChanged(updated);
        } catch (BookingConflictException | IllegalArgumentException ex) {
            sender.answerCallback(cb.getId(), ex.getMessage(), true);
        }
    }

    private void notifyClientStatusChanged(Booking booking) {
        Long clientTelegramId = booking.getUser().getTelegramId();
        String title = switch (booking.getStatus()) {
            case CONFIRMED -> "✅ <b>Navbatingiz tasdiqlandi!</b>";
            case COMPLETED -> "🏁 <b>Navbatingiz yakunlandi.</b> Tashrifingiz uchun rahmat!";
            case CANCELLED -> "❌ <b>Navbatingiz bekor qilindi.</b> Savollar bo'lsa biz bilan bog'laning.";
            default -> "📌 Navbat holati yangilandi:";
        };
        String text = title + "\n\n"
                + "🎫 <b>Navbat:</b> #" + booking.getId() + "\n"
                + "🦷 <b>Xizmat:</b> " + MessageFormatter.escapeHtml(booking.getService().getName()) + "\n"
                + "📅 <b>Sana:</b> " + MessageFormatter.formatDate(booking.getBookingDate()) + "\n"
                + "🕐 <b>Vaqt:</b> " + MessageFormatter.formatTime(booking.getStartTime())
                + " – " + MessageFormatter.formatTime(booking.getEndTime());
        sender.sendHtml(clientTelegramId, text);
    }

    private void showServicesMenu(Long chatId, Integer messageId) {
        List<ServiceEntity> services = serviceCatalogService.getAllServices();
        String text = "🦷 <b>Xizmatlar boshqaruvi</b>\n\nJami xizmatlar: <b>" + services.size() + " ta</b>\n"
                + "🟢 — faol, 🔴 — nofaol\n\nTahrirlash uchun xizmatni tanlang yoki yangisini qo'shing:";
        sender.editHtml(chatId, messageId, text, InlineKeyboardFactory.adminServicesList(services));
    }

    private void handleServiceCallback(CallbackQuery cb, String payload) {
        Long userId = cb.getFrom().getId();
        Long chatId = cb.getMessage().getChatId();
        Integer messageId = cb.getMessage().getMessageId();
        String cbId = cb.getId();

        if (payload.equals("add")) {
            UserSession session = stateService.getSession(userId);
            session.clearAdminDraft();
            session.setState(UserState.ADMIN_ADD_SERVICE_NAME);
            sender.answerCallback(cbId);
            sender.sendHtml(chatId, "➕ <b>Yangi xizmat qo'shish</b>\n\nXizmat nomini kiriting:",
                    InlineKeyboardFactory.adminCancelInput());
            return;
        }

        String[] parts = payload.split(":");
        if (parts.length != 2) {
            sender.answerCallback(cbId);
            return;
        }
        String action = parts[0];
        Long serviceId;
        try {
            serviceId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            sender.answerCallback(cbId, "Noto'g'ri ID", true);
            return;
        }

        Optional<ServiceEntity> svcOpt = serviceCatalogService.findById(serviceId);
        if (svcOpt.isEmpty()) {
            sender.answerCallback(cbId, "Xizmat topilmadi", true);
            showServicesMenu(chatId, messageId);
            return;
        }

        switch (action) {
            case "view" -> {
                sender.answerCallback(cbId);
                ServiceEntity s = svcOpt.get();
                sender.editHtml(chatId, messageId, MessageFormatter.serviceDetailsAdmin(s),
                        InlineKeyboardFactory.adminServiceManage(s));
            }
            case "toggle" -> {
                ServiceEntity updated = serviceCatalogService.toggleActive(serviceId);
                sender.answerCallback(cbId, updated.isActive() ? "Faollashtirildi" : "Faolsizlantirildi", false);
                sender.editHtml(chatId, messageId, MessageFormatter.serviceDetailsAdmin(updated),
                        InlineKeyboardFactory.adminServiceManage(updated));
            }
            case "del" -> {
                boolean hardDeleted = serviceCatalogService.deleteOrDeactivate(serviceId);
                String msg = hardDeleted
                        ? "🗑 Xizmat bazadan o'chirildi"
                        : "ℹ️ Navbatlar mavjudligi sababli xizmat faolsizlantirildi";
                sender.answerCallback(cbId, msg, true);
                showServicesMenu(chatId, messageId);
            }
            case "name" -> {
                UserSession session = stateService.getSession(userId);
                session.setEditingServiceId(serviceId);
                session.setState(UserState.ADMIN_EDIT_SERVICE_NAME);
                sender.answerCallback(cbId);
                sender.sendHtml(chatId, "✏️ Xizmatning yangi nomini kiriting:", InlineKeyboardFactory.adminCancelInput());
            }
            case "dur" -> {
                UserSession session = stateService.getSession(userId);
                session.setEditingServiceId(serviceId);
                session.setState(UserState.ADMIN_EDIT_SERVICE_DURATION);
                sender.answerCallback(cbId);
                sender.sendHtml(chatId, "⏱ Yangi davomiylikni daqiqada kiriting (masalan: <code>45</code>):",
                        InlineKeyboardFactory.adminCancelInput());
            }
            case "price" -> {
                UserSession session = stateService.getSession(userId);
                session.setEditingServiceId(serviceId);
                session.setState(UserState.ADMIN_EDIT_SERVICE_PRICE);
                sender.answerCallback(cbId);
                sender.sendHtml(chatId, "💰 Yangi narxni so'mda kiriting (masalan: <code>200000</code>):",
                        InlineKeyboardFactory.adminCancelInput());
            }
            default -> sender.answerCallback(cbId);
        }
    }

    private void showWorkingHoursMenu(Long chatId, Integer messageId) {
        List<WorkingHours> hours = workingHoursService.getAll();
        sender.editHtml(chatId, messageId, MessageFormatter.workingHoursOverview(hours),
                InlineKeyboardFactory.adminWorkingHoursList(hours));
    }

    private void handleWorkingHoursCallback(CallbackQuery cb, String payload) {
        Long userId = cb.getFrom().getId();
        Long chatId = cb.getMessage().getChatId();
        Integer messageId = cb.getMessage().getMessageId();
        String cbId = cb.getId();

        String[] parts = payload.split(":");
        if (parts.length != 2) {
            sender.answerCallback(cbId);
            return;
        }
        String action = parts[0];
        int dayOfWeek;
        try {
            dayOfWeek = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            sender.answerCallback(cbId, "Noto'g'ri kun", true);
            return;
        }

        Optional<WorkingHours> whOpt = workingHoursService.findByDayOfWeek(dayOfWeek);
        if (whOpt.isEmpty()) {
            sender.answerCallback(cbId, "Kun topilmadi", true);
            return;
        }

        switch (action) {
            case "view" -> {
                sender.answerCallback(cbId);
                showSingleWorkingDay(chatId, messageId, whOpt.get());
            }
            case "toggle" -> {
                WorkingHours updated = workingHoursService.toggleDayOff(dayOfWeek);
                sender.answerCallback(cbId, updated.isDayOff() ? "Dam olish kuni qilindi" : "Ish kuni qilindi", false);
                showSingleWorkingDay(chatId, messageId, updated);
            }
            case "edit" -> {
                UserSession session = stateService.getSession(userId);
                session.setEditingDayOfWeek(dayOfWeek);
                session.setState(UserState.ADMIN_EDIT_WORKING_HOURS);
                sender.answerCallback(cbId);
                sender.sendHtml(
                        chatId,
                        "🕐 <b>" + MessageFormatter.dayName(dayOfWeek) + "</b> uchun yangi ish vaqtini kiriting.\n"
                                + "Format: <code>HH:mm-HH:mm</code> (masalan: <code>09:00-18:00</code>)",
                        InlineKeyboardFactory.adminCancelInput()
                );
            }
            default -> sender.answerCallback(cbId);
        }
    }

    private void showSingleWorkingDay(Long chatId, Integer messageId, WorkingHours wh) {
        String status = wh.isDayOff()
                ? "🔴 Dam olish kuni"
                : "🟢 " + MessageFormatter.formatTime(wh.getOpenTime()) + " – " + MessageFormatter.formatTime(wh.getCloseTime());
        String text = "📅 <b>" + MessageFormatter.dayName(wh.getDayOfWeek()) + "</b>\n\n"
                + "Holati: <b>" + status + "</b>";
        sender.editHtml(chatId, messageId, text, InlineKeyboardFactory.adminWorkingDayManage(wh));
    }

    private void handleWorkingHoursTextInput(Long chatId, Long userId, Integer dayOfWeek, String text) {
        if (dayOfWeek == null) {
            stateService.reset(userId);
            sender.sendHtml(chatId, "⚠️ Sessiya tugadi. /admin buyrug'ini qaytadan bosing.");
            return;
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(text);
        if (!matcher.matches()) {
            sender.sendHtml(
                    chatId,
                    "⚠️ Format noto'g'ri! Iltimos, <code>09:00-18:00</code> ko'rinishida kiriting:",
                    InlineKeyboardFactory.adminCancelInput()
            );
            return;
        }
        try {
            LocalTime open = parseFlexibleTime(matcher.group(1));
            LocalTime close = parseFlexibleTime(matcher.group(2));
            WorkingHours updated = workingHoursService.updateHours(dayOfWeek, open, close);
            stateService.reset(userId);
            String textMsg = "✅ <b>" + MessageFormatter.dayName(dayOfWeek) + "</b> ish vaqti yangilandi: <b>"
                    + MessageFormatter.formatTime(updated.getOpenTime()) + " – "
                    + MessageFormatter.formatTime(updated.getCloseTime()) + "</b>";
            sender.sendHtml(chatId, textMsg, InlineKeyboardFactory.adminWorkingDayManage(updated));
        } catch (DateTimeParseException | IllegalArgumentException ex) {
            sender.sendHtml(
                    chatId,
                    "⚠️ " + MessageFormatter.escapeHtml(ex.getMessage()) + "\nQayta kiriting (masalan: <code>09:00-18:00</code>):",
                    InlineKeyboardFactory.adminCancelInput()
            );
        }
    }

    private LocalTime parseFlexibleTime(String raw) {
        String normalized = raw.length() == 4 ? "0" + raw : raw;
        return LocalTime.parse(normalized, MessageFormatter.TIME_FMT);
    }

    private Integer parsePositiveInt(String text) {
        try {
            int value = Integer.parseInt(text.replaceAll("\\s+", ""));
            return value > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BigDecimal parsePrice(String text) {
        try {
            String cleaned = text.replaceAll("[\\s,]", "");
            BigDecimal value = new BigDecimal(cleaned);
            return value.compareTo(BigDecimal.ZERO) >= 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
