package Group6.SupportFlow.DTO;


import Group6.SupportFlow.entity.Ticket;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class JiraRequestDTO {
    private Long id;
    private Integer appealId;
    private String title;
    private String description;
    private String email;


    public static JiraRequestDTO createFromTicket(Ticket ticket){
        JiraRequestDTO newTelegramData = new JiraRequestDTO();
        newTelegramData.setId(ticket.getId());
        newTelegramData.setAppealId(ticket.getAppealId());
        newTelegramData.setEmail(ticket.getSenderEmail());
        newTelegramData.setDescription(ticket.getBody());
        newTelegramData.setTitle(ticket.getSubject());
        return newTelegramData;
    }

}
