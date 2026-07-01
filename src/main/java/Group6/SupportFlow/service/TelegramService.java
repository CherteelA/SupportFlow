package Group6.SupportFlow.service;


import Group6.SupportFlow.entity.Ticket;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import org.springframework.web.client.RestTemplate;

import java.time.format.DateTimeFormatter;


@Slf4j
@Service
public class TelegramService {

    @Value("${app.telegram.url}")
    private String telegramUrl;

    private final SettingsService settingsService;

    private final RestTemplate restTemplate = new RestTemplate();

    public TelegramService(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    public void notify(Ticket ticket) throws Exception {
        String defaultText = "Поступило новое обращение №{{id}} от {{mail}}.\nТема {{subject}}.\nСсылка на Jira: {{jiraUri}}";

        String template = settingsService.getSettingValue("telegram_template", defaultText);

        // Форматируем дату для вывода
        String formattedDate = ticket.getCreatedAt().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));

        // Заменяем все возможные поля
        String messageText = template
                .replace("{{id}}", String.valueOf(ticket.getAppealId()))
                .replace("{{mail}}", ticket.getSenderEmail())
                .replace("{{subject}}", ticket.getSubject())
                .replace("{{body}}", ticket.getBody() != null ? ticket.getBody() : "")
                .replace("{{status}}", ticket.getStatus())
                .replace("{{service}}", ticket.getFailedService() != null ? ticket.getFailedService() : "Не указан")
                .replace("{{jiraUri}}", ticket.getJiraUri() != null ? ticket.getJiraUri() : "#")
                .replace("{{date}}", formattedDate)
                .replace("{{messageId}}", ticket.getMessageId());

        //restTemplate.postForEntity(telegramUrl, messageText, Void.class);
    }
}
