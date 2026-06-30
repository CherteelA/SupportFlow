package Group6.SupportFlow.service;

import Group6.SupportFlow.DTO.JiraRequestDTO;
import Group6.SupportFlow.entity.Ticket;
import Group6.SupportFlow.entity.TicketStatus;
import Group6.SupportFlow.repository.TicketRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RetryService {

    private final TicketRepository ticketRepository;
    private final MessageService messageService;
    public RetryService(TicketRepository ticketRepository, MessageService messageService) {
        this.ticketRepository = ticketRepository;
        this.messageService = messageService;
    }

    @Transactional
    public void retryTicketAsync(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId).orElse(null);
        if (ticket == null) return;
        ticket.setStatus(TicketStatus.RETRYING.toString());
        ticketRepository.save(ticket);
        try {
            retryTicket(ticket);
            if (ticket.getFailedService() == null) {
                ticket.setStatus(TicketStatus.DONE.toString());
            }
            ticketRepository.save(ticket);
        } catch (Exception e) {
            log.error("Failed to retry ticket {}", ticketId, e);
        }
    }

    private void retryTicket(Ticket ticket){
        switch (ticket.getFailedService()){
            case "GoogleSheets":{
                messageService.sendToGoogleSheets(ticket);
                if(ticket.getFailedService() != null){
                    break;
                }
            }
            case "Jira":{
                JiraRequestDTO jiraRequestDTO = JiraRequestDTO.createFromTicket(ticket);
                messageService.sendJira(jiraRequestDTO, ticket);
                if(ticket.getFailedService() != null){
                    ticket.setFailedService("Jira");
                    break;
                }
            }
            case "Telegram":{
                messageService.sendToTelegram(ticket);
                if(ticket.getFailedService() != null){
                    ticket.setFailedService("Telegram");
                    break;
                }
            }
            case "SMTP":{
                messageService.sendReplyToUser(ticket);
                if(ticket.getFailedService() != null){
                    ticket.setFailedService("SMTP");
                    break;
                }
            }
        }
    }
}
