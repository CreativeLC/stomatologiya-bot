package uz.booking.bot.service.state;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
public class UserSession {

    private UserState state = UserState.NONE;
    private Instant updatedAt = Instant.now();

    // Mijoz bron oqimi ma'lumotlari
    private Long selectedServiceId;
    private LocalDate selectedDate;
    private LocalTime selectedTime;

    // Admin xizmat / ish vaqti tahrirlash ma'lumotlari
    private Long editingServiceId;
    private Integer editingDayOfWeek;
    private String draftServiceName;
    private Integer draftServiceDuration;

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public void clearBookingDraft() {
        this.selectedServiceId = null;
        this.selectedDate = null;
        this.selectedTime = null;
    }

    public void clearAdminDraft() {
        this.editingServiceId = null;
        this.editingDayOfWeek = null;
        this.draftServiceName = null;
        this.draftServiceDuration = null;
    }
}
