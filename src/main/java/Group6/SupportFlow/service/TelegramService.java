package Group6.SupportFlow.service;


import Group6.SupportFlow.DTO.TelegramDTO;
import Group6.SupportFlow.entity.IntegrationLog;
import Group6.SupportFlow.entity.Services;
import Group6.SupportFlow.entity.Ticket;
import Group6.SupportFlow.entity.TicketStatus;
import Group6.SupportFlow.repository.IntegrationLogRepository;
import Group6.SupportFlow.repository.TicketRepository;
import jakarta.mail.MessagingException;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.time.format.DateTimeFormatter;


@Slf4j
@Service
public class TelegramService {

    @Value("${app.telegram.url}")
    private String telegramUrl;
    private final EmailReplyService emailReplyService;
    private final TicketRepository ticketRepository;
    private final IntegrationLogRepository integrationLogRepository;
    private final SettingsService settingsService;
    private final SimpMessagingTemplate messagingTemplate;
    private final RestTemplate restTemplate = new RestTemplate();

    public TelegramService(EmailReplyService emailReplyService, TicketRepository ticketRepository, IntegrationLogRepository integrationLogRepository, SettingsService settingsService, SimpMessagingTemplate messagingTemplate) {
        this.emailReplyService = emailReplyService;
        this.ticketRepository = ticketRepository;
        this.integrationLogRepository = integrationLogRepository;
        this.settingsService = settingsService;
        this.messagingTemplate = messagingTemplate;
    }

    public void notify(Ticket ticket) throws Exception {
        String defaultText = "Поступило новое обращение №{{id}} от {{mail}}.\nТема {{subject}}.\n{{previousAppeal}}Ссылка на Jira: {{jiraUri}}";

        String template = settingsService.getSettingValue("telegram_template", defaultText);
        String formattedDate = ticket.getCreatedAt().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        String previousAppeal = ticketRepository
                .findPreviousTicketBySenderEmail(ticket.getSenderEmail(), ticket.getId())
                .filter(prev -> prev.getAppealId() != null)
                .map(prev -> "Ранее обращался: №" + prev.getAppealId() + ", тема: " + prev.getSubject() + ".\n")
                .orElse("");
        String messageText = template
                .replace("{{id}}", String.valueOf(ticket.getAppealId()))
                .replace("{{mail}}", ticket.getSenderEmail())
                .replace("{{subject}}", ticket.getSubject())
                .replace("{{body}}", ticket.getBody() != null ? ticket.getBody() : "")
                .replace("{{status}}", ticket.getStatus())
                .replace("{{service}}", ticket.getFailedService() != null ? ticket.getFailedService() : "Не указан")
                .replace("{{jiraUri}}", ticket.getJiraUri() != null ? ticket.getJiraUri() : "#")
                .replace("{{date}}", formattedDate)
                .replace("{{messageId}}", ticket.getMessageId())
                .replace("{{previousAppeal}}", previousAppeal);


        TelegramDTO telegramDTO = new TelegramDTO(ticket.getId(), ticket.getAppealId(), ticket.getSenderEmail(), ticket.getSubject(), ticket.getJiraUri(), messageText);
        try {
            restTemplate.postForEntity(telegramUrl, telegramDTO, Void.class);
        }catch (HttpStatusCodeException e) {
            if (e.getStatusCode() == HttpStatus.SERVICE_UNAVAILABLE) {
                throw new Exception("Ошибка Telegram: Бот не добавлен ни в один чат (503)");
            } else if (e.getStatusCode() == HttpStatus.BAD_GATEWAY) {
                throw new Exception("Ошибка Telegram: Не удалось отправить сообщение ни в один из чатов (502)");
            } else {
                throw new Exception("Ошибка уведомления Telegram: Статус " + e.getStatusCode() + ", Тело " + e.getResponseBodyAsString());
            }
        } catch (Exception e) {
            throw new Exception("Непредвиденная ошибка при отправке в Telegram: " + e.getMessage());
        }
    }

    @Transactional()
    public ResponseEntity<Void> replyMail(Long id){
        log.info("Try send reply");
        Ticket ticket = ticketRepository.findByIdForUpdate(id).orElse(null);
        IntegrationLog integrationLog;
        if(ticket.getStatus().equals(TicketStatus.DONE.toString())){
            log.warn("Already sent");
            return ResponseEntity.ok().build();
        }
        log.info("Send to {}", ticket.getSenderEmail());
        try {
            emailReplyService.sendReply(ticket);
            integrationLog = new IntegrationLog(ticket, "SMTP", TicketStatus.DONE.toString(), "");
            integrationLogRepository.save(integrationLog);
            ticket.setFailedService(null);
            ticket.setStatus(TicketStatus.DONE.toString());
        } catch (MessagingException e) {
            integrationLog = new IntegrationLog(ticket, "SMTP", TicketStatus.ERROR.toString(), e.getMessage());
            integrationLogRepository.save(integrationLog);
            log.error("Error in method sendToTelegram: {}\nMessageId = {}", e.getMessage(), ticket.getMessageId());
            ticket.setStatus(TicketStatus.ERROR.toString());
            ticket.setFailedService(Services.SMTP.toString());
            return ResponseEntity.status(500).build();
        }
        finally {
            ticketRepository.save(ticket);
            messagingTemplate.convertAndSend("/topic/new-ticket", "update");
        }
        return ResponseEntity.ok().build();
    }


}
