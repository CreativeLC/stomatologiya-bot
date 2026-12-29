package uz.booking.bot.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uz.booking.bot.entity.WorkingHours;

import java.util.List;
import java.util.Optional;

public interface WorkingHoursRepository extends JpaRepository<WorkingHours, Long> {

    Optional<WorkingHours> findByDayOfWeek(Integer dayOfWeek);

    List<WorkingHours> findAllByOrderByDayOfWeekAsc();
}
