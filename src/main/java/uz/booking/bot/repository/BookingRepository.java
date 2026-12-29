package uz.booking.bot.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.booking.bot.entity.Booking;
import uz.booking.bot.entity.BookingStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @EntityGraph(attributePaths = {"user", "service"})
    List<Booking> findByBookingDateOrderByStartTimeAsc(LocalDate bookingDate);

    List<Booking> findByBookingDateAndStatusInOrderByStartTimeAsc(
            LocalDate bookingDate,
            Collection<BookingStatus> statuses
    );

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.user
            JOIN FETCH b.service
            WHERE b.id = :id
            """)
    Optional<Booking> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.service
            WHERE b.user.id = :userId
              AND b.status IN :statuses
              AND (b.bookingDate > :today OR (b.bookingDate = :today AND b.endTime > :nowTime))
            ORDER BY b.bookingDate ASC, b.startTime ASC
            """)
    List<Booking> findUpcomingByUser(
            @Param("userId") Long userId,
            @Param("today") LocalDate today,
            @Param("nowTime") LocalTime nowTime,
            @Param("statuses") Collection<BookingStatus> statuses
    );

    @Query("""
            SELECT COUNT(b) > 0 FROM Booking b
            WHERE b.bookingDate = :date
              AND b.status IN :statuses
              AND b.startTime < :endTime
              AND b.endTime > :startTime
            """)
    boolean existsOverlappingBooking(
            @Param("date") LocalDate date,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("statuses") Collection<BookingStatus> statuses
    );

    long countByServiceId(Long serviceId);

    /**
     * Bir kunga oid parallel bron so'rovlarini tranzaksiya ichida ketma-ketlashtirish uchun
     * PostgreSQL transaction-scoped advisory lock.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l", nativeQuery = true)
    Integer acquireDateLock(@Param("lockKey") long lockKey);
}
