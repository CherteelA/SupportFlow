package Group6.SupportFlow.service;

import Group6.SupportFlow.DTO.NewTelegramMessageDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import org.springframework.web.client.RestTemplate;


@Slf4j
@Service
public class TelegramService {

    @Value("${app.telegram.url}")
    private String telegramUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    public void notify(NewTelegramMessageDTO message) throws Exception {
        log.debug("send to telegram {}",message.id());
        try {
            ResponseEntity<Void> response = restTemplate.postForEntity(
                    telegramUrl, message, Void.class
            );
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new RuntimeException("Telegram notifier returned HTTP " + response.getStatusCode());
            }
        } catch (Exception e) {
            throw new Exception("Telegram notification failed: " + e.getMessage());
        }
    }
}
