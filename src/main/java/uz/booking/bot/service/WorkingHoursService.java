package uz.booking.bot.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.booking.bot.entity.WorkingHours;
import uz.booking.bot.repository.WorkingHoursRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class WorkingHoursService {

    private final WorkingHoursRepository workingHoursRepository;

    @Transactional(readOnly = true)
    public List<WorkingHours> getAll() {
        return workingHoursRepository.findAllByOrderByDayOfWeekAsc();
    }

    @Transactional(readOnly = true)
    public Optional<WorkingHours> findByDayOfWeek(int dayOfWeek) {
        return workingHoursRepository.findByDayOfWeek(dayOfWeek);
    }

    @Transactional(readOnly = true)
    public Optional<WorkingHours> findByDate(LocalDate date) {
        return workingHoursRepository.findByDayOfWeek(date.getDayOfWeek().getValue());
    }

    @Transactional
    public WorkingHours toggleDayOff(int dayOfWeek) {
        WorkingHours wh = getRequired(dayOfWeek);
        boolean newDayOff = !wh.isDayOff();
        if (!newDayOff && !wh.getCloseTime().isAfter(wh.getOpenTime())) {
            wh.setOpenTime(LocalTime.of(9, 0));
            wh.setCloseTime(LocalTime.of(18, 0));
        }
        wh.setDayOff(newDayOff);
        return workingHoursRepository.save(wh);
    }

    @Transactional
    public WorkingHours updateHours(int dayOfWeek, LocalTime openTime, LocalTime closeTime) {
        if (!closeTime.isAfter(openTime)) {
            throw new IllegalArgumentException("Yopilish vaqti ochilish vaqtidan keyin bo'lishi kerak!");
        }
        WorkingHours wh = getRequired(dayOfWeek);
        wh.setOpenTime(openTime);
        wh.setCloseTime(closeTime);
        wh.setDayOff(false);
        return workingHoursRepository.save(wh);
    }

    private WorkingHours getRequired(int dayOfWeek) {
        return workingHoursRepository.findByDayOfWeek(dayOfWeek)
                .orElseThrow(() -> new IllegalArgumentException("Ish vaqti topilmadi (kun: " + dayOfWeek + ")"));
    }
}
