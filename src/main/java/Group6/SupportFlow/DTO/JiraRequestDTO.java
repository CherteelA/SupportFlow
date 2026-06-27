package Group6.SupportFlow.DTO;

import Group6.SupportFlow.entity.MessageEntity;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class JiraRequestDTO {
    private Integer id;
    private String title;
    private String description;
    private String email;


    public static JiraRequestDTO createFromMessageEntity(MessageEntity messageEntity, int appealId){
        JiraRequestDTO newTelegramData = new JiraRequestDTO();
        newTelegramData.setId(appealId);
        newTelegramData.setEmail(messageEntity.getEmail());
        newTelegramData.setDescription(messageEntity.getDescription());
        newTelegramData.setTitle(messageEntity.getTitle());
        return newTelegramData;
    }

}
