package Group6.SupportFlow.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class JiraMessageResponseDTO {

    private Integer appealId;
    private String title;
    private String description;
    private String email;

}
