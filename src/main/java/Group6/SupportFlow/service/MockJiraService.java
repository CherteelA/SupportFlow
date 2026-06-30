package Group6.SupportFlow.service;

import Group6.SupportFlow.DTO.JiraMessageResponseDTO;
import Group6.SupportFlow.DTO.JiraResponseDTO;
import Group6.SupportFlow.entity.Ticket;
import Group6.SupportFlow.repository.TicketRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class MockJiraService {

    private final TicketRepository ticketRepository;

    public MockJiraService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }


    public ResponseEntity<JiraMessageResponseDTO> getMessage(Long id){
        Optional<Ticket> ticketOptional = ticketRepository.findById(id);
        if(ticketOptional.isEmpty()){
            return ResponseEntity.notFound().build();
        }

        Ticket ticket = ticketOptional.get();

        JiraMessageResponseDTO jiraMessageResponseDTO = new JiraMessageResponseDTO(ticket.getAppealId(),
                ticket.getSubject(),
                ticket.getBody(),
                ticket.getSenderEmail());
        return ResponseEntity.ok(jiraMessageResponseDTO);
    }

}
