package Group6.SupportFlow.repository;

import Group6.SupportFlow.entity.Ticket;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    boolean existsByMessageId(String messageId);

    @Query(value = """
            SELECT * FROM tickets
            WHERE sender_email = :senderEmail AND id <> :id
            ORDER BY created_at DESC
            LIMIT 1
            """, nativeQuery = true)
    Optional<Ticket> findPreviousTicketBySenderEmail(@Param("senderEmail") String senderEmail, @Param("id") Long id);

    @Query("SELECT t FROM Ticket t WHERE " +
            // Добавляем CAST для каждого параметра, используемого в IS NULL
            "(CAST(:failedService AS string) IS NULL OR t.failedService = :failedService) AND " +
            "(CAST(:status AS string) IS NULL OR t.status = :status) AND " +
            "(CAST(:date AS date) IS NULL OR CAST(t.createdAt AS date) = :date)")
    Page<Ticket> findByFilters(@Param("failedService") String failedService,
                               @Param("status") String status,
                               @Param("date") LocalDate date,
                               Pageable pageable);


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.id = :id")
    Optional<Ticket> findByIdForUpdate(Long id);
}