package Group6.SupportFlow.service;

import Group6.SupportFlow.DTO.JiraResponseDTO;
import Group6.SupportFlow.DTO.JiraRequestDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class JiraService {

    @Value("${app.jira.url}")
    private String jiraUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    public String createIssue(JiraRequestDTO jiraRequestDTO) {
        try {
            ResponseEntity<JiraResponseDTO> response = restTemplate.postForEntity(
                    jiraUrl, jiraRequestDTO, JiraResponseDTO.class
            );
            if(response.getBody()!= null) {
                return response.getBody().self();
            }
            return null;
        } catch (Exception e) {
            throw new RuntimeException("Jira integration failed: " + e.getMessage());
        }
    }

}
