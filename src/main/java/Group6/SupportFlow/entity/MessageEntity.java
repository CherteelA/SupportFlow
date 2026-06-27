package Group6.SupportFlow.entity;

import Group6.SupportFlow.DTO.NewMessageDTO;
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

    @Column(name = "google_sheets_status")
    Boolean googleSheetsStatus = false;

    @Column(name = "jira_status")
    Boolean jiraStatus = false;

    @Column(name = "telegram_status")
    Boolean telegramStatus = false;

    @Column(name = "answer_mail_status")
    Boolean answerMailStatus = false;

    Boolean error = false;

    String email;

    @Column(name = "appeal_id")
    Integer appealId = null;

    @Column(name = "jira_message_uri")
    String jiraMessageUri = null;


    public static MessageEntity createFromNewMessageDTO(NewMessageDTO newMessageDTO){
        MessageEntity newMessageEntity = new MessageEntity();
        newMessageEntity.setMessageId(newMessageDTO.messageId());
        newMessageEntity.setDescription(newMessageDTO.description());
        newMessageEntity.setEmail(newMessageDTO.email());
        newMessageEntity.setTitle(newMessageDTO.title());
        return newMessageEntity;
    }
}
