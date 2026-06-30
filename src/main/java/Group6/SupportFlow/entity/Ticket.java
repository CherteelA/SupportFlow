package Group6.SupportFlow.entity;

import Group6.SupportFlow.DTO.NewMessageDTO;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer appealId;

    @Column(unique = true, nullable = false)
    private String messageId;

    @Column(nullable = false)
    private String senderEmail;

    @Column(nullable = false)
    private String subject;

    @Column(columnDefinition = "TEXT")
    private String body;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "jira_uri", length = 1024)
    private String jiraUri;

    @Column(name = "failed_service", length = 100)
    private String failedService = null;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (status == null) {
            status = TicketStatus.NEW.toString();
        }
    }

    public static Ticket createTicketFromNewMessageDTO(NewMessageDTO newMessageDTO){
        Ticket newTicket = new Ticket();
        newTicket.setMessageId(newMessageDTO.messageId());
        newTicket.setBody(newMessageDTO.description());
        newTicket.setSubject(newMessageDTO.title());
        newTicket.setSenderEmail(newMessageDTO.email());
        return newTicket;
    }

}