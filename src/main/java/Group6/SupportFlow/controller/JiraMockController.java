package Group6.SupportFlow.controller;

import Group6.SupportFlow.DTO.JiraMessageResponseDTO;
import Group6.SupportFlow.DTO.JiraResponseDTO;
import Group6.SupportFlow.DTO.JiraRequestDTO;
import Group6.SupportFlow.service.MockJiraService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mock/jira")
public class JiraMockController {

    private final MockJiraService mockJiraService;

    public JiraMockController(MockJiraService mockJiraService) {
        this.mockJiraService = mockJiraService;
    }

    @PostMapping()
    public ResponseEntity<JiraResponseDTO> mockCreateIssue(@RequestBody JiraRequestDTO jiraRequestDTO){
        String uri = "http://localhost:8080/api/mock/jira/" + jiraRequestDTO.getId();
        JiraResponseDTO jiraResponseDTO = new JiraResponseDTO(jiraRequestDTO.getId().toString(),
                "PROJ-" + System.currentTimeMillis() % 10000, uri);
        return ResponseEntity.status(201).body(jiraResponseDTO);
    }

    @GetMapping("/{id}")
    public ResponseEntity<JiraMessageResponseDTO> getJiraMessage(@PathVariable Long id){

        return mockJiraService.getMessage(id);
    }
}
