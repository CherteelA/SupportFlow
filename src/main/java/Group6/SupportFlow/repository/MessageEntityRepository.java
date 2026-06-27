package Group6.SupportFlow.repository;

import Group6.SupportFlow.entity.MessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MessageEntityRepository extends JpaRepository<MessageEntity, Integer> {

    boolean existsByMessageId(String messageId);

    @Query(value = "select * from messages where error=true", nativeQuery = true)
    List<MessageEntity> findErrorMessages();
}
