package uz.booking.bot.webapp;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import uz.booking.bot.bot.MessageFormatter;
import uz.booking.bot.bot.TelegramSender;
import uz.booking.bot.bot.keyboard.InlineKeyboardFactory;
import uz.booking.bot.config.AppProperties;
import uz.booking.bot.config.BotProperties;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.entity.User;
import uz.booking.bot.entity.WorkingHours;
import uz.booking.bot.service.BookingService;
import uz.booking.bot.service.ServiceCatalogService;
import uz.booking.bot.service.UserService;
import uz.booking.bot.service.WorkingHoursService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/webapp")
@RequiredArgsConstructor
public class WebAppController {

    private static final String INIT_DATA_HEADER = "X-Telegram-Init-Data";
    private static final String[] MONTHS_SHORT_UZ = {
            "yan", "fev", "mar", "apr", "may", "iyn",
            "iyl", "avg", "sen", "okt", "noy", "dek"
    };

    private final TelegramInitDataValidator initDataValidator;
    private final UserService userService;
    private final ServiceCatalogService serviceCatalogService;
    private final WorkingHoursService workingHoursService;
    private final BookingService bookingService;
    private final TelegramSender sender;
    private final AppProperties appProperties;
    private final BotProperties botProperties;
    private final Clock clock;

    @GetMapping("/config")
    public WebAppDtos.AppConfigResponse getConfig() {
        AppProperties.ClinicProperties clinic = appProperties.clinic();
        List<WorkingHours> hours = workingHoursService.getAll();
        Map<Integer, WorkingHours> byDay = hours.stream()
                .collect(Collectors.toMap(WorkingHours::getDayOfWeek, Function.identity()));

        List<WebAppDtos.WorkingDayDto> workingDays = hours.stream()
                .map(wh -> new WebAppDtos.WorkingDayDto(
                        wh.getDayOfWeek(),
                        MessageFormatter.dayName(wh.getDayOfWeek()),
                        MessageFormatter.formatTime(wh.getOpenTime()),
                        MessageFormatter.formatTime(wh.getCloseTime()),
                        wh.isDayOff()
                ))
                .toList();

        LocalDate today = LocalDate.now(clock);
        List<WebAppDtos.DateOptionDto> dates = new ArrayList<>();
        for (int i = 0; i < appProperties.bookingDaysAhead(); i++) {
            LocalDate d = today.plusDays(i);
            WorkingHours wh = byDay.get(d.getDayOfWeek().getValue());
            boolean dayOff = wh == null || wh.isDayOff();
            dates.add(new WebAppDtos.DateOptionDto(
                    d.toString(),
                    MessageFormatter.formatShortDateButton(d, today),
                    MessageFormatter.dayShortName(d.getDayOfWeek()),
                    d.getDayOfMonth(),
                    MONTHS_SHORT_UZ[d.getMonthValue() - 1],
                    dayOff
            ));
        }

        return new WebAppDtos.AppConfigResponse(
                clinic.name(),
                clinic.address(),
                clinic.phone(),
                clinic.telegram(),
                clinic.mapUrl(),
                today.toString(),
                appProperties.bookingDaysAhead(),
                workingDays,
                dates
        );
    }

    @GetMapping("/services")
    public List<WebAppDtos.ServiceDto> getServices() {
        return serviceCatalogService.getActiveServices().stream()
                .map(s -> new WebAppDtos.ServiceDto(
                        s.getId(),
                        s.getName(),
                        s.getDurationMinutes(),
                        s.getPrice(),
                        MessageFormatter.formatPrice(s.getPrice())
                ))
                .toList();
    }

    @GetMapping("/slots")
    public List<String> getSlots(
            @RequestParam Long serviceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return bookingService.getAvailableSlots(serviceId, date).stream()
                .map(MessageFormatter::formatTime)
                .toList();
    }

    @GetMapping("/me")
    public WebAppDtos.UserDto getMe(@RequestHeader(INIT_DATA_HEADER) String initData) {
        TelegramWebAppUser tgUser = initDataValidator.validateAndExtractUser(initData);
        User user = userService.registerOrUpdate(tgUser.id(), tgUser.fullName());
        return toUserDto(user);
    }

    @PostMapping("/phone")
    public WebAppDtos.UserDto savePhone(
            @RequestHeader(INIT_DATA_HEADER) String initData,
            @Valid @RequestBody WebAppDtos.PhoneRequest request
    ) {
        TelegramWebAppUser tgUser = initDataValidator.validateAndExtractUser(initData);
        userService.registerOrUpdate(tgUser.id(), tgUser.fullName());
        User updated = userService.updatePhoneNumber(tgUser.id(), request.phoneNumber());
        return toUserDto(updated);
    }

    @GetMapping("/bookings")
    public List<WebAppDtos.BookingDto> getMyBookings(@RequestHeader(INIT_DATA_HEADER) String initData) {
        TelegramWebAppUser tgUser = initDataValidator.validateAndExtractUser(initData);
        userService.registerOrUpdate(tgUser.id(), tgUser.fullName());
        return bookingService.getUpcomingBookingsForUser(tgUser.id()).stream()
                .map(this::toBookingDto)
                .toList();
    }

    @PostMapping("/bookings")
    public ResponseEntity<WebAppDtos.BookingDto> createBooking(
            @RequestHeader(INIT_DATA_HEADER) String initData,
            @Valid @RequestBody WebAppDtos.CreateBookingRequest request
    ) {
        TelegramWebAppUser tgUser = initDataValidator.validateAndExtractUser(initData);
        userService.registerOrUpdate(tgUser.id(), tgUser.fullName());

        Booking booking = bookingService.createBooking(
                tgUser.id(),
                request.serviceId(),
                request.date(),
                request.startTime()
        );

        // Mijozga va adminga Telegram orqali bildirishnoma yuborish
        sender.sendHtml(tgUser.id(), MessageFormatter.bookingCreatedClientMessage(booking));
        if (botProperties.adminId() > 0) {
            sender.sendHtml(
                    botProperties.adminId(),
                    MessageFormatter.newBookingAdminNotification(booking),
                    InlineKeyboardFactory.adminBookingActions(booking)
            );
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(toBookingDto(booking));
    }

    @DeleteMapping("/bookings/{id}")
    public WebAppDtos.BookingDto cancelBooking(
            @RequestHeader(INIT_DATA_HEADER) String initData,
            @PathVariable Long id
    ) {
        TelegramWebAppUser tgUser = initDataValidator.validateAndExtractUser(initData);
        Booking cancelled = bookingService.cancelByUser(id, tgUser.id());

        if (botProperties.adminId() > 0) {
            String notify = "⚠️ <b>Mijoz navbatni bekor qildi (Mini App)!</b>\n\n"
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

        return toBookingDto(cancelled);
    }

    private WebAppDtos.UserDto toUserDto(User user) {
        return new WebAppDtos.UserDto(
                user.getTelegramId(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.hasPhoneNumber(),
                user.getRole().name()
        );
    }

    private WebAppDtos.BookingDto toBookingDto(Booking booking) {
        ServiceEntity service = booking.getService();
        return new WebAppDtos.BookingDto(
                booking.getId(),
                service.getName(),
                service.getDurationMinutes(),
                service.getPrice(),
                MessageFormatter.formatPrice(service.getPrice()),
                booking.getBookingDate().toString(),
                MessageFormatter.formatDate(booking.getBookingDate()),
                MessageFormatter.formatTime(booking.getStartTime()),
                MessageFormatter.formatTime(booking.getEndTime()),
                booking.getStatus().name(),
                booking.getStatus().getLabel(),
                booking.getStatus().isActive()
        );
    }
}
