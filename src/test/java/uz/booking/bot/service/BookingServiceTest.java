package uz.booking.bot.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import uz.booking.bot.config.AppProperties;
import uz.booking.bot.entity.*;
import uz.booking.bot.repository.BookingRepository;
import uz.booking.bot.repository.ServiceRepository;
import uz.booking.bot.repository.UserRepository;
import uz.booking.bot.repository.WorkingHoursRepository;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ServiceRepository serviceRepository;
    @Mock
    private WorkingHoursRepository workingHoursRepository;

    private BookingService bookingService;
    private Clock fixedClock;
    private final LocalDate today = LocalDate.of(2026, 12, 29); // Seshanba

    @BeforeEach
    void setUp() {
        ZoneId zone = ZoneId.of("Asia/Tashkent");
        fixedClock = Clock.fixed(ZonedDateTime.of(today, LocalTime.of(10, 15), zone).toInstant(), zone);
        AppProperties props = new AppProperties(
                "Asia/Tashkent",
                30,
                7,
                30,
                "https://stomatologiya-bot.onrender.com",
                new AppProperties.ClinicProperties("SmileCare", "Toshkent", "+998901234567", "@admin", "")
        );
        bookingService = new BookingService(
                bookingRepository,
                userRepository,
                serviceRepository,
                workingHoursRepository,
                props,
                fixedClock
        );
    }

    @Test
    void getAvailableSlots_excludesPastAndOverlappingBookings() {
        ServiceEntity service = ServiceEntity.builder()
                .id(1L)
                .name("AirFlow tozalash")
                .durationMinutes(60)
                .price(new BigDecimal("250000"))
                .active(true)
                .build();
        WorkingHours wh = WorkingHours.builder()
                .dayOfWeek(today.getDayOfWeek().getValue())
                .openTime(LocalTime.of(9, 0))
                .closeTime(LocalTime.of(14, 0))
                .dayOff(false)
                .build();
        Booking existing = Booking.builder()
                .bookingDate(today)
                .startTime(LocalTime.of(11, 30))
                .endTime(LocalTime.of(12, 30))
                .status(BookingStatus.CONFIRMED)
                .build();

        when(serviceRepository.findById(1L)).thenReturn(Optional.of(service));
        when(workingHoursRepository.findByDayOfWeek(today.getDayOfWeek().getValue())).thenReturn(Optional.of(wh));
        when(bookingRepository.findByBookingDateAndStatusInOrderByStartTimeAsc(eq(today), anyList()))
                .thenReturn(List.of(existing));

        List<LocalTime> slots = bookingService.getAvailableSlots(1L, today);

        // 10:15 da bugun uchun: 09:00, 09:30, 10:00 o'tib ketgan.
        // 10:30-11:30 OK; 11:00-12:00, 11:30-12:30, 12:00-13:00 band; 12:30-13:30 OK; 13:00-14:00 OK.
        assertThat(slots).containsExactly(
                LocalTime.of(10, 30),
                LocalTime.of(12, 30),
                LocalTime.of(13, 0)
        );
    }

    @Test
    void getAvailableSlots_returnsEmptyOnDayOff() {
        LocalDate tomorrow = today.plusDays(1);
        ServiceEntity service = ServiceEntity.builder()
                .id(1L).durationMinutes(30).price(BigDecimal.TEN).active(true).build();
        WorkingHours dayOff = WorkingHours.builder()
                .dayOfWeek(tomorrow.getDayOfWeek().getValue())
                .openTime(LocalTime.of(9, 0))
                .closeTime(LocalTime.of(18, 0))
                .dayOff(true)
                .build();

        when(serviceRepository.findById(1L)).thenReturn(Optional.of(service));
        when(workingHoursRepository.findByDayOfWeek(tomorrow.getDayOfWeek().getValue())).thenReturn(Optional.of(dayOff));

        assertThat(bookingService.getAvailableSlots(1L, tomorrow)).isEmpty();
    }

    @Test
    void createBooking_throwsConflictWhenOverlapExists() {
        LocalDate tomorrow = today.plusDays(1);
        User user = User.builder().id(1L).telegramId(100L).fullName("Ali").phoneNumber("+998901112233").build();
        ServiceEntity service = ServiceEntity.builder()
                .id(1L).name("Ko'rik").durationMinutes(30).price(new BigDecimal("50000")).active(true).build();
        WorkingHours wh = WorkingHours.builder()
                .dayOfWeek(tomorrow.getDayOfWeek().getValue())
                .openTime(LocalTime.of(9, 0))
                .closeTime(LocalTime.of(18, 0))
                .dayOff(false)
                .build();

        when(userRepository.findByTelegramId(100L)).thenReturn(Optional.of(user));
        when(serviceRepository.findById(1L)).thenReturn(Optional.of(service));
        when(workingHoursRepository.findByDayOfWeek(tomorrow.getDayOfWeek().getValue())).thenReturn(Optional.of(wh));
        when(bookingRepository.existsOverlappingBooking(eq(tomorrow), eq(LocalTime.of(10, 0)), eq(LocalTime.of(10, 30)), anyList()))
                .thenReturn(true);

        assertThatThrownBy(() -> bookingService.createBooking(100L, 1L, tomorrow, LocalTime.of(10, 0)))
                .isInstanceOf(BookingConflictException.class);
        verify(bookingRepository).acquireDateLock(tomorrow.toEpochDay());
        verify(bookingRepository, never()).saveAndFlush(any());
    }

    @Test
    void createBooking_translatesDataIntegrityViolationToConflictException() {
        LocalDate tomorrow = today.plusDays(1);
        User user = User.builder().id(1L).telegramId(100L).fullName("Ali").phoneNumber("+998901112233").build();
        ServiceEntity service = ServiceEntity.builder()
                .id(1L).name("Ko'rik").durationMinutes(30).price(new BigDecimal("50000")).active(true).build();
        WorkingHours wh = WorkingHours.builder()
                .dayOfWeek(tomorrow.getDayOfWeek().getValue())
                .openTime(LocalTime.of(9, 0))
                .closeTime(LocalTime.of(18, 0))
                .dayOff(false)
                .build();

        when(userRepository.findByTelegramId(100L)).thenReturn(Optional.of(user));
        when(serviceRepository.findById(1L)).thenReturn(Optional.of(service));
        when(workingHoursRepository.findByDayOfWeek(tomorrow.getDayOfWeek().getValue())).thenReturn(Optional.of(wh));
        when(bookingRepository.existsOverlappingBooking(any(), any(), any(), anyList())).thenReturn(false);
        when(bookingRepository.saveAndFlush(any(Booking.class))).thenThrow(new DataIntegrityViolationException("excl_bookings_no_overlap"));

        assertThatThrownBy(() -> bookingService.createBooking(100L, 1L, tomorrow, LocalTime.of(10, 0)))
                .isInstanceOf(BookingConflictException.class);
    }

    @Test
    void cancelByUser_rejectsForeignBooking() {
        User owner = User.builder().id(1L).telegramId(100L).fullName("Ali").build();
        Booking booking = Booking.builder().id(5L).user(owner).status(BookingStatus.PENDING).build();
        when(bookingRepository.findByIdWithDetails(5L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelByUser(5L, 999L))
                .isInstanceOf(SecurityException.class);
    }
}
