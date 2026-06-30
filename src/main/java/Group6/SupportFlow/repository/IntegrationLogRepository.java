package Group6.SupportFlow.repository;

import Group6.SupportFlow.entity.IntegrationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IntegrationLogRepository extends JpaRepository<IntegrationLog, Long> {

    List<IntegrationLog> findByTicketIdOrderByCreatedAtDesc(Long ticketId);
}