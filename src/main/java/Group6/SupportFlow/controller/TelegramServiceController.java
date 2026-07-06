package Group6.SupportFlow.controller;

import Group6.SupportFlow.service.TelegramService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets/")
public class TelegramServiceController {
    private final TelegramService telegramService;

    public TelegramServiceController(TelegramService telegramService) {
        this.telegramService = telegramService;
    }

    @PostMapping("{id}/take-in-work")
    public ResponseEntity<Void> replyMail(@PathVariable Long id){
        return telegramService.replyMail(id);
    }


}
