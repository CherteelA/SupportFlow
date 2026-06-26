package Group6.SupportFlow.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "messages")
public class MessageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer id;

    @Column(name = "message_id")
    String messageId;

    @Column(columnDefinition = "TEXT")
    String title;

    @Column(columnDefinition = "TEXT")
    String description;

    @Column(name = "create_date")
    LocalDateTime createDate = LocalDateTime.now();


    public MessageEntity(String messageId, String title, String description) {
        this.messageId = messageId;
        this.title = title;
        this.description = description;
    }
}
