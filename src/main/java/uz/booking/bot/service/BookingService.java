package uz.booking.bot.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.booking.bot.config.AppProperties;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.BookingStatus;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.entity.User;
import uz.booking.bot.entity.WorkingHours;
import uz.booking.bot.repository.BookingRepository;
import uz.booking.bot.repository.ServiceRepository;
import uz.booking.bot.repository.UserRepository;
import uz.booking.bot.repository.WorkingHoursRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    public static final List<BookingStatus> ACTIVE_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ServiceRepository serviceRepository;
    private final WorkingHoursRepository workingHoursRepository;
    private final AppProperties appProperties;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<LocalTime> getAvailableSlots(Long serviceId, LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        LocalDate maxDate = today.plusDays(appProperties.bookingDaysAhead() - 1L);
        if (date.isBefore(today) || date.isAfter(maxDate)) {
            return List.of();
        }

        ServiceEntity service = serviceRepository.findById(serviceId)
                .filter(ServiceEntity::isActive)
                .orElse(null);
        if (service == null) {
            return List.of();
        }

        WorkingHours wh = workingHoursRepository.findByDayOfWeek(date.getDayOfWeek().getValue())
                .orElse(null);
        if (wh == null || wh.isDayOff()) {
            return List.of();
        }

        List<Booking> activeBookings = bookingRepository
                .findByBookingDateAndStatusInOrderByStartTimeAsc(date, ACTIVE_STATUSES);

        LocalTime nowTime = LocalTime.now(clock);
        int duration = service.getDurationMinutes();
        int step = appProperties.slotStepMinutes();

        List<LocalTime> available = new ArrayList<>();
        LocalTime cursor = wh.getOpenTime();
        LocalTime closeTime = wh.getCloseTime();

        while (true) {
            LocalTime slotEnd = cursor.plusMinutes(duration);
            // Yarim tundan o'tib ketishini va ish vaqtidan chiqmasligini tekshirish
            if (!slotEnd.isAfter(cursor) || slotEnd.isAfter(closeTime)) {
                break;
            }

            boolean isPast = date.equals(today) && !cursor.isAfter(nowTime);
            if (!isPast && !hasOverlap(cursor, slotEnd, activeBookings)) {
                available.add(cursor);
            }

            LocalTime next = cursor.plusMinutes(step);
            if (!next.isAfter(cursor)) {
                break;
            }
            cursor = next;
        }
        return available;
    }

    @Transactional
    public Booking createBooking(Long telegramId, Long serviceId, LocalDate date, LocalTime startTime) {
        LocalDate today = LocalDate.now(clock);
        LocalDate maxDate = today.plusDays(appProperties.bookingDaysAhead() - 1L);
        if (date.isBefore(today) || date.isAfter(maxDate)) {
            throw new BookingConflictException("Tanlangan sana ruxsat etilgan oraliqda emas.");
        }

        User user = userRepository.findByTelegramId(telegramId)
                .orElseThrow(() -> new IllegalStateException("Foydalanuvchi topilmadi. /start ni bosing."));
        if (!user.hasPhoneNumber()) {
            throw new BookingConflictException("Navbat olishdan oldin telefon raqamingizni yuboring.");
        }

        ServiceEntity service = serviceRepository.findById(serviceId)
                .filter(ServiceEntity::isActive)
                .orElseThrow(() -> new BookingConflictException("Tanlangan xizmat hozircha mavjud emas."));

        WorkingHours wh = workingHoursRepository.findByDayOfWeek(date.getDayOfWeek().getValue())
                .orElseThrow(() -> new BookingConflictException("Ushbu kun uchun ish vaqti belgilanmagan."));
        if (wh.isDayOff()) {
            throw new BookingConflictException("Tanlangan kun dam olish kuni.");
        }

        LocalTime endTime = startTime.plusMinutes(service.getDurationMinutes());
        if (!endTime.isAfter(startTime)
                || startTime.isBefore(wh.getOpenTime())
                || endTime.isAfter(wh.getCloseTime())) {
            throw new BookingConflictException("Tanlangan vaqt ish vaqti oralig'iga kirmaydi.");
        }

        if (date.equals(today) && !startTime.isAfter(LocalTime.now(clock))) {
            throw new BookingConflictException("Bu vaqt allaqachon o'tib ketgan. Boshqa vaqt tanlang.");
        }

        // Bir kundagi parallel so'rovlarni tranzaksiya ichida ketma-ketlashtirish
        bookingRepository.acquireDateLock(date.toEpochDay());

        if (bookingRepository.existsOverlappingBooking(date, startTime, endTime, ACTIVE_STATUSES)) {
            throw new BookingConflictException("Afsuski, bu vaqt hozirgina band qilindi. Boshqa bo'sh vaqt tanlang.");
        }

        Booking booking = Booking.builder()
                .user(user)
                .service(service)
                .bookingDate(date)
                .startTime(startTime)
                .endTime(endTime)
                .status(BookingStatus.PENDING)
                .build();

        try {
            Booking saved = bookingRepository.saveAndFlush(booking);
            log.info("Yangi navbat yaratildi: #{} | user={} | service={} | {} {}-{}",
                    saved.getId(), user.getTelegramId(), service.getName(), date, startTime, endTime);
            return saved;
        } catch (DataIntegrityViolationException ex) {
            log.warn("Parallel bron konflikti (DB constraint): {} {}-{}", date, startTime, endTime);
            throw new BookingConflictException("Afsuski, bu vaqt hozirgina band qilindi. Boshqa bo'sh vaqt tanlang.", ex);
        }
    }

    @Transactional(readOnly = true)
    public List<Booking> getUpcomingBookingsForUser(Long telegramId) {
        Optional<User> userOpt = userRepository.findByTelegramId(telegramId);
        if (userOpt.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        return bookingRepository.findUpcomingByUser(userOpt.get().getId(), today, nowTime, ACTIVE_STATUSES);
    }

    @Transactional(readOnly = true)
    public List<Booking> getBookingsForDate(LocalDate date) {
        return bookingRepository.findByBookingDateOrderByStartTimeAsc(date);
    }

    @Transactional
    public Booking cancelByUser(Long bookingId, Long telegramId) {
        Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Navbat topilmadi: #" + bookingId));

        if (!booking.getUser().getTelegramId().equals(telegramId)) {
            throw new SecurityException("Bu navbatni bekor qilish huquqiga ega emassiz.");
        }
        if (!booking.getStatus().isActive()) {
            throw new BookingConflictException("Bu navbat allaqachon " + booking.getStatus().getLabel() + ".");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        return bookingRepository.save(booking);
    }

    @Transactional
    public Booking updateStatusByAdmin(Long bookingId, BookingStatus targetStatus) {
        Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Navbat topilmadi: #" + bookingId));

        BookingStatus current = booking.getStatus();
        if (current == targetStatus) {
            return booking;
        }
        if (!current.isActive()) {
            throw new BookingConflictException(
                    "Yakunlangan yoki bekor qilingan navbat holatini o'zgartirib bo'lmaydi."
            );
        }

        booking.setStatus(targetStatus);
        return bookingRepository.save(booking);
    }

    private boolean hasOverlap(LocalTime slotStart, LocalTime slotEnd, List<Booking> activeBookings) {
        for (Booking existing : activeBookings) {
            if (slotStart.isBefore(existing.getEndTime()) && slotEnd.isAfter(existing.getStartTime())) {
                return true;
            }
        }
        return false;
    }
}
