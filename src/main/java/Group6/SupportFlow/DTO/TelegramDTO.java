package Group6.SupportFlow.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class TelegramDTO {
    private Long ticketId;
    private Integer id;
    private String  email;
    private String title;
    private String jiraUri;
    private String text;
}
