package Group6.SupportFlow.service;

import Group6.SupportFlow.DTO.NewMessageDTO;
import Group6.SupportFlow.DTO.RecordDTO;
import Group6.SupportFlow.DTO.JiraRequestDTO;
import Group6.SupportFlow.entity.IntegrationLog;

import Group6.SupportFlow.entity.TicketStatus;
import Group6.SupportFlow.entity.Services;
import Group6.SupportFlow.entity.Ticket;
import Group6.SupportFlow.repository.IntegrationLogRepository;

import Group6.SupportFlow.repository.TicketRepository;
import jakarta.mail.MessagingException;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class MessageService {
    private final GoogleSheetsService googleSheetsService;
    private final JiraService jiraService;
    private final TelegramService telegramService;
    private final IntegrationLogRepository integrationLogRepository;
    private final TicketRepository ticketRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final MessageService messageService;
    public MessageService(GoogleSheetsService googleSheetsService, JiraService jiraService, TelegramService telegramService,
                          IntegrationLogRepository integrationLogRepository, TicketRepository ticketRepository, SimpMessagingTemplate messagingTemplate, @Lazy MessageService messageService) {
        this.googleSheetsService = googleSheetsService;
        this.integrationLogRepository = integrationLogRepository;
        this.ticketRepository = ticketRepository;
        this.jiraService = jiraService;
        this.telegramService = telegramService;
        this.messagingTemplate = messagingTemplate;
        this.messageService = messageService;
    }

    @Async
    @EventListener
    public void handleNewMessage(NewMessageDTO newMessageDTO){
        log.debug("Start method handleNewMessage, MessageId = {}", newMessageDTO.messageId());
        Ticket ticket = Ticket.createTicketFromNewMessageDTO(newMessageDTO);

        if(ticketRepository.existsByMessageId(ticket.getMessageId())){
            log.debug("Message exists, Method handleNewMessage, MessageId = {}", ticket.getMessageId());
            return;
        }
        ticketRepository.save(ticket);

        messageService.sendToGoogleSheets(ticket);
        if(ticket.getStatus().equals(TicketStatus.ERROR.toString()) ){
            return;
        }

        JiraRequestDTO jiraRequestDTO = JiraRequestDTO.createFromTicket(ticket);
        messageService.sendJira(jiraRequestDTO, ticket);
        if(ticket.getStatus().equals(TicketStatus.ERROR.toString()) ){
            return;
        }

        messageService.sendToTelegram(ticket);
        if(ticket.getStatus().equals(TicketStatus.ERROR.toString()) ){
            return;
        }
        ticket.setStatus(TicketStatus.NEW.toString());
        ticketRepository.save(ticket);
        messagingTemplate.convertAndSend("/topic/new-ticket", "update");
    }
    @Transactional
    public void sendToTelegram(Ticket ticket){
        try {
            telegramService.notify(ticket);
            IntegrationLog integrationLog = new IntegrationLog(ticket, "Telegram", TicketStatus.DONE.toString(), "");
            integrationLogRepository.save(integrationLog);
            ticket.setFailedService(null);
        }
        catch (Exception e){
            IntegrationLog integrationLog = new IntegrationLog(ticket, "Telegram", TicketStatus.ERROR.toString(), e.getMessage());
            integrationLogRepository.save(integrationLog);
            log.error("Error in method sendToTelegram: {}\nMessageId = {}", e.getMessage(), ticket.getMessageId());
            ticket.setStatus(TicketStatus.ERROR.toString());
            ticket.setFailedService(Services.Telegram.toString());
        }
        finally {
            ticketRepository.save(ticket);
            messagingTemplate.convertAndSend("/topic/new-ticket", "update");
        }
    }
    @Transactional
    public void sendJira(JiraRequestDTO jiraRequestDTO, Ticket ticket){
            try {
                String jiraMessageUri = jiraService.createIssue(jiraRequestDTO);
                IntegrationLog integrationLog = new IntegrationLog(ticket, "Jira", TicketStatus.DONE.toString(), "");
                integrationLogRepository.save(integrationLog);
                ticket.setJiraUri(jiraMessageUri);
                ticket.setFailedService(null);
            }
            catch (Exception e){
                IntegrationLog integrationLog = new IntegrationLog(ticket, "Jira", TicketStatus.ERROR.toString(), e.getMessage());
                integrationLogRepository.save(integrationLog);
                log.error("Error in method sendJira: {}\nMessageId = {}", e.getMessage(), ticket.getMessageId());
                ticket.setStatus(TicketStatus.ERROR.toString());
                ticket.setFailedService(Services.Jira.toString());

            }
            finally {
                ticketRepository.save(ticket);
                messagingTemplate.convertAndSend("/topic/new-ticket", "update");
            }
        }

    @Transactional
    public void sendToGoogleSheets(Ticket ticket) {
        try {
            RecordDTO recordDTO = new RecordDTO(ticket.getSubject(), ticket.getBody(), ticket.getCreatedAt());
            int appealId = googleSheetsService.addRow(recordDTO);
            ticket.setAppealId(appealId);
            ticket.setFailedService(null);
            IntegrationLog integrationLog = new IntegrationLog(ticket, "GoogleSheets", TicketStatus.DONE.toString(), "");
            integrationLogRepository.save(integrationLog);

        }
        catch (Exception e){
            IntegrationLog integrationLog = new IntegrationLog(ticket, "GoogleSheets", TicketStatus.ERROR.toString(), e.getMessage());
            integrationLogRepository.save(integrationLog);
            log.error("Error in method sendToGoogleSheets: {}\nMessageId = {}", e.getMessage(), ticket.getMessageId());
            ticket.setStatus(TicketStatus.ERROR.toString());
            ticket.setFailedService(Services.GoogleSheets.toString());
        }
        finally {
            ticketRepository.save(ticket);
            messagingTemplate.convertAndSend("/topic/new-ticket", "update");
        }
    }
}

