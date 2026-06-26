package Group6.SupportFlow.repository;

import Group6.SupportFlow.entity.MessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MessageEntityRepository extends JpaRepository<MessageEntity, Integer> {

    boolean existsByMessageId(String messageId);

}
