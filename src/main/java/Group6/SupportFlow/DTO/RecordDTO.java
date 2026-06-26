package Group6.SupportFlow.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@NoArgsConstructor
@AllArgsConstructor
@Data
public class RecordDTO {
    String title;
    String description;
    String id;
    LocalDateTime date;


    public RecordDTO(String title, String description, LocalDateTime createDate) {
        this.title = title;
        this.description = description;
        this.date = createDate;
    }
}
