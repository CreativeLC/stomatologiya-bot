package uz.booking.bot.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.ZoneId;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotBlank String timezone,
        @Min(5) int slotStepMinutes,
        @Min(1) int bookingDaysAhead,
        @Min(1) int sessionTtlMinutes,
        String webappUrl,
        @Valid @NotNull ClinicProperties clinic
) {
    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public boolean hasWebappUrl() {
        return webappUrl != null && webappUrl.startsWith("https://");
    }

    public record ClinicProperties(
            @NotBlank String name,
            @NotBlank String address,
            @NotBlank String phone,
            String telegram,
            String mapUrl
    ) {
    }
}
