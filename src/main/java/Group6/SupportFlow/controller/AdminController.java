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
    private final MessageService messageService;
    private final RetryService retryService;


    public AdminController(TicketRepository ticketRepository,
                           IntegrationLogRepository logRepository,
                           SettingsService settingsService, MessageService messageService, RetryService retryService) {
        this.ticketRepository = ticketRepository;
        this.logRepository = logRepository;
        this.settingsService = settingsService;
        this.messageService = messageService;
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

        // Передаем текущие значения фильтров обратно в модель, чтобы они не сбрасывались в форме
        model.addAttribute("currentFailedService", failedService);
        model.addAttribute("currentTicketStatus", ticketStatus);
        model.addAttribute("currentDate", date);

        model.addAttribute("currentInterval", settingsService.getMailCheckInterval());
        return "admin/tickets";
    }

    // Отображение логов интеграций для конкретного тикета
    @GetMapping("/tickets/{id}/logs")
    public String viewLogs(@PathVariable Long id, Model model) {
        Ticket ticket = ticketRepository.findById(id).orElse(null);
        List<IntegrationLog> logs = logRepository.findByTicketIdOrderByCreatedAtDesc(id);

        model.addAttribute("ticket", ticket);
        model.addAttribute("logs", logs);
        return "admin/logs";
    }

    // Сброс статуса тикета для повторной обработки фоновым планировщиком
    @PostMapping("/tickets/{id}/retry")
    public String retryTicket(@PathVariable Long id) {
        retryService.retryTicketAsync(id);
        return "redirect:/admin/tickets/" + id + "/logs";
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
}