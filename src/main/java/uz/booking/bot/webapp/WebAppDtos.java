package uz.booking.bot.webapp;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class WebAppDtos {

    private WebAppDtos() {
    }

    public record AppConfigResponse(
            String clinicName,
            String address,
            String phone,
            String telegram,
            String mapUrl,
            String today,
            int bookingDaysAhead,
            List<WorkingDayDto> workingHours,
            List<DateOptionDto> dates
    ) {
    }

    public record WorkingDayDto(
            int dayOfWeek,
            String dayName,
            String openTime,
            String closeTime,
            boolean dayOff
    ) {
    }

    public record DateOptionDto(
            String isoDate,
            String shortLabel,
            String dayShort,
            int dayOfMonth,
            String monthShort,
            boolean dayOff
    ) {
    }

    public record ServiceDto(
            Long id,
            String name,
            int durationMinutes,
            BigDecimal price,
            String formattedPrice
    ) {
    }

    public record UserDto(
            Long telegramId,
            String fullName,
            String phoneNumber,
            boolean hasPhone,
            String role
    ) {
    }

    public record BookingDto(
            Long id,
            String serviceName,
            int durationMinutes,
            BigDecimal price,
            String formattedPrice,
            String bookingDate,
            String formattedDate,
            String startTime,
            String endTime,
            String status,
            String statusLabel,
            boolean canCancel
    ) {
    }

    public record PhoneRequest(@NotBlank String phoneNumber) {
    }

    public record CreateBookingRequest(
            @NotNull Long serviceId,
            @NotNull LocalDate date,
            @NotNull LocalTime startTime
    ) {
    }

    public record ErrorResponse(String error) {
    }
}
