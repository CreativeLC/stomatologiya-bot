package uz.booking.bot.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.booking.bot.entity.ServiceEntity;
import uz.booking.bot.repository.BookingRepository;
import uz.booking.bot.repository.ServiceRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ServiceCatalogService {

    private final ServiceRepository serviceRepository;
    private final BookingRepository bookingRepository;

    @Transactional(readOnly = true)
    public List<ServiceEntity> getActiveServices() {
        return serviceRepository.findByActiveTrueOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public List<ServiceEntity> getAllServices() {
        return serviceRepository.findAllByOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public Optional<ServiceEntity> findById(Long id) {
        return serviceRepository.findById(id);
    }

    @Transactional
    public ServiceEntity createService(String name, int durationMinutes, BigDecimal price) {
        validate(name, durationMinutes, price);
        ServiceEntity entity = ServiceEntity.builder()
                .name(name.trim())
                .durationMinutes(durationMinutes)
                .price(price)
                .active(true)
                .build();
        return serviceRepository.save(entity);
    }

    @Transactional
    public ServiceEntity updateName(Long id, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Xizmat nomi bo'sh bo'lishi mumkin emas");
        }
        ServiceEntity service = getRequired(id);
        service.setName(name.trim());
        return serviceRepository.save(service);
    }

    @Transactional
    public ServiceEntity updateDuration(Long id, int durationMinutes) {
        if (durationMinutes <= 0 || durationMinutes > 480) {
            throw new IllegalArgumentException("Davomiyligi 1 dan 480 daqiqagacha bo'lishi kerak");
        }
        ServiceEntity service = getRequired(id);
        service.setDurationMinutes(durationMinutes);
        return serviceRepository.save(service);
    }

    @Transactional
    public ServiceEntity updatePrice(Long id, BigDecimal price) {
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Narx manfiy bo'lishi mumkin emas");
        }
        ServiceEntity service = getRequired(id);
        service.setPrice(price);
        return serviceRepository.save(service);
    }

    @Transactional
    public ServiceEntity toggleActive(Long id) {
        ServiceEntity service = getRequired(id);
        service.setActive(!service.isActive());
        return serviceRepository.save(service);
    }

    /**
     * Agar xizmatga bog'langan navbatlar bo'lmasa bazadan butunlay o'chiradi,
     * aks holda tarixiy ma'lumotlarni saqlab qolish uchun faolsizlantiradi.
     *
     * @return true — butunlay o'chirildi, false — faolsizlantirildi
     */
    @Transactional
    public boolean deleteOrDeactivate(Long id) {
        ServiceEntity service = getRequired(id);
        long usageCount = bookingRepository.countByServiceId(id);
        if (usageCount == 0) {
            serviceRepository.delete(service);
            return true;
        }
        service.setActive(false);
        serviceRepository.save(service);
        return false;
    }

    private ServiceEntity getRequired(Long id) {
        return serviceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Xizmat topilmadi: #" + id));
    }

    private void validate(String name, int durationMinutes, BigDecimal price) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Xizmat nomi bo'sh bo'lishi mumkin emas");
        }
        if (durationMinutes <= 0 || durationMinutes > 480) {
            throw new IllegalArgumentException("Davomiyligi 1 dan 480 daqiqagacha bo'lishi kerak");
        }
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Narx manfiy bo'lishi mumkin emas");
        }
    }
}
