package Group6.SupportFlow.repository;

import Group6.SupportFlow.entity.Ticket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    Page<Ticket> findByFailedService(String failedService, Pageable pageable);

    boolean existsByMessageId(String messageId);

    @Query(value = "SELECT id FROM tickets where status = 'ERROR'", nativeQuery = true)
    List<Long> findErrorTicket();


    @Query("SELECT t FROM Ticket t WHERE " +
            // Добавляем CAST для каждого параметра, используемого в IS NULL
            "(CAST(:failedService AS string) IS NULL OR t.failedService = :failedService) AND " +
            "(CAST(:status AS string) IS NULL OR t.status = :status) AND " +
            "(CAST(:date AS date) IS NULL OR CAST(t.createdAt AS date) = :date)")
    Page<Ticket> findByFilters(@Param("failedService") String failedService,
                               @Param("status") String status,
                               @Param("date") LocalDate date,
                               Pageable pageable);
}