package Group6.SupportFlow.controller;

import Group6.SupportFlow.entity.IntegrationLog;
import Group6.SupportFlow.entity.Ticket;
import Group6.SupportFlow.repository.IntegrationLogRepository;
import Group6.SupportFlow.repository.TicketRepository;
import Group6.SupportFlow.service.MessageService;
import Group6.SupportFlow.service.RetryService;
import Group6.SupportFlow.service.SettingsService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final TicketRepository ticketRepository;
    private final IntegrationLogRepository logRepository;
    private final SettingsService settingsService;

    private final RetryService retryService;


    public AdminController(TicketRepository ticketRepository,
                           IntegrationLogRepository logRepository,
                           SettingsService settingsService, RetryService retryService) {
        this.ticketRepository = ticketRepository;
        this.logRepository = logRepository;
        this.settingsService = settingsService;
        this.retryService = retryService;
    }

    @GetMapping("/tickets")
    public String listTickets(@RequestParam(required = false) String failedService,
                              @RequestParam(required = false) String ticketStatus,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @RequestParam(defaultValue = "0") int page,
                              Model model) {

        // Обработка пустых строк как null для корректной работы запроса
        String fs = (failedService != null && !failedService.isEmpty()) ? failedService : null;
        String ts = (ticketStatus != null && !ticketStatus.isEmpty()) ? ticketStatus : null;

        Page<Ticket> tickets = ticketRepository.findByFilters(fs, ts, date, PageRequest.of(page, 10, Sort.by("createdAt").descending()));

        model.addAttribute("tickets", tickets);
        model.addAttribute("currentFailedService", failedService);
        model.addAttribute("currentTicketStatus", ticketStatus);
        model.addAttribute("currentDate", date);
        model.addAttribute("currentEmailTemplate", settingsService.getSettingValue("email_reply_template", ""));
        model.addAttribute("currentTgTemplate", settingsService.getSettingValue("telegram_template", ""));

        model.addAttribute("currentInterval", settingsService.getMailCheckInterval());
        return "admin/tickets";
    }

    @GetMapping("/tickets/fragment")
    public String listTicketsFragment(@RequestParam(required = false) String failedService,
                                      @RequestParam(required = false) String ticketStatus,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                      @RequestParam(defaultValue = "0") int page,
                                      Model model) {

        String fs = (failedService != null && !failedService.isEmpty()) ? failedService : null;
        String ts = (ticketStatus != null && !ticketStatus.isEmpty()) ? ticketStatus : null;

        Page<Ticket> tickets = ticketRepository.findByFilters(fs, ts, date,
                PageRequest.of(page, 10, Sort.by("createdAt").descending()));

        model.addAttribute("tickets", tickets);
        model.addAttribute("currentFailedService", failedService);
        model.addAttribute("currentTicketStatus", ticketStatus);
        model.addAttribute("currentDate", date);
        model.addAttribute("currentEmailTemplate", settingsService.getSettingValue("email_reply_template", ""));
        model.addAttribute("currentTgTemplate", settingsService.getSettingValue("telegram_template", ""));
        return "admin/tickets :: ticketTableContent";
    }

    @GetMapping("/tickets/{id}/logs")
    public String viewLogs(@PathVariable Long id, Model model) {
        Ticket ticket = ticketRepository.findById(id).orElse(null);
        List<IntegrationLog> logs = logRepository.findByTicketIdOrderByCreatedAtDesc(id);

        model.addAttribute("ticket", ticket);
        model.addAttribute("logs", logs);
        return "admin/logs";
    }


    @PostMapping("/tickets/{id}/retry")
    @ResponseBody
    public ResponseEntity<Void> retryTicket(@PathVariable Long id) {
        retryService.retryTicketAsync(id);
        return ResponseEntity.ok().build();
    }

    // Сохранение измененных системных настроек в базу данных
    @PostMapping("/settings")
    public String saveSettings(@RequestParam Map<String, String> allParams) {
        Map<String, String> settingsToSave = new HashMap<>();

        allParams.forEach((key, value) -> {
            if (key.startsWith("setting_")) {
                settingsToSave.put(key.substring(8), value);
            }
        });

        settingsService.updateSettings(settingsToSave);
        return "redirect:/admin/tickets";
    }


    @GetMapping("/settings/templates")
    public String editTemplates(Model model) {

        String defaultHtml = """
                <body>
                <div class="container">
                    <p class="header">Здравствуйте!</p>
                    <p>Ваше обращение <span class="ticket-number">№{{id}}</span> взято в работу.</p>
                    <p>Мы свяжемся с вами в течение <strong>24 часов</strong>.</p>
                
                    <div class="footer">
                        С уважением,<br>
                        Команда технической поддержки
                    </div>
                </div>
                </body>
                </html>
                """;
        String defaultText = "Поступило новое обращение №{{id}} от {{mail}}.\nТема {{subject}}.\n{{previousAppeal}}Ссылка на Jira: {{jiraUri}}";

        String emailTemplate = settingsService.getSettingValue("email_reply_template", defaultHtml);
        String tgTemplate = settingsService.getSettingValue("telegram_template", defaultText);

        model.addAttribute("currentEmailTemplate", emailTemplate);
        model.addAttribute("currentTgTemplate", tgTemplate);

        return "admin/templates";
    }

    @PostMapping("/settings/templates/save")
    public String saveTemplates(@RequestParam String email_template,
                                @RequestParam String tg_template) {
        Map<String, String> settings = new HashMap<>();
        settings.put("email_reply_template", email_template);
        settings.put("telegram_template", tg_template);

        settingsService.updateSettings(settings);
        return "redirect:/admin/settings/templates?saved=true";
    }

    @PostMapping("/settings/templates/reset")
    public String resetTemplate(@RequestParam String templateKey) {
        settingsService.deleteSetting(templateKey);
        return "redirect:/admin/settings/templates?reseted=true";
    }


    @GetMapping("/tickets/{id}/logs/fragment")
    public String viewLogsFragment(@PathVariable Long id, Model model) {
        Ticket ticket = ticketRepository.findById(id).orElse(null);
        List<IntegrationLog> logs = logRepository.findByTicketIdOrderByCreatedAtDesc(id);

        model.addAttribute("ticket", ticket);
        model.addAttribute("logs", logs);

        return "admin/logs :: logsContent";
    }
}