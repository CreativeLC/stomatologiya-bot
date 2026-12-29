package uz.booking.bot.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uz.booking.bot.entity.ServiceEntity;

import java.util.List;

public interface ServiceRepository extends JpaRepository<ServiceEntity, Long> {

    List<ServiceEntity> findByActiveTrueOrderByIdAsc();

    List<ServiceEntity> findAllByOrderByIdAsc();
}
