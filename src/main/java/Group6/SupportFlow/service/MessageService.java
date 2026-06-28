package Group6.SupportFlow.service;


import Group6.SupportFlow.DTO.NewMessageDTO;
import Group6.SupportFlow.DTO.NewTelegramMessageDTO;
import Group6.SupportFlow.DTO.RecordDTO;
import Group6.SupportFlow.DTO.JiraRequestDTO;
import Group6.SupportFlow.entity.MessageEntity;
import Group6.SupportFlow.repository.MessageEntityRepository;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

@Slf4j
@Service
public class MessageService {
    private final GoogleSheetsService googleSheetsService;
    private final MessageEntityRepository messageEntityRepository;
    private final JiraService jiraService;
    private final EmailReplyService emailReplyService;
    private final TelegramService telegramService;


    public MessageService(GoogleSheetsService googleSheetsService, MessageEntityRepository messageEntityRepository, JiraService jiraService, EmailReplyService emailReplyService, TelegramService telegramService) {
        this.googleSheetsService = googleSheetsService;
        this.messageEntityRepository = messageEntityRepository;
        this.jiraService = jiraService;
        this.emailReplyService = emailReplyService;
        this.telegramService = telegramService;
    }

    @Async
    @EventListener
    public void handleNewMessage(NewMessageDTO newMessageDTO) throws GeneralSecurityException, IOException {
        log.debug("Start method handleNewMessage, MessageId = {}", newMessageDTO.messageId());
        MessageEntity messageEntity = MessageEntity.createFromNewMessageDTO(newMessageDTO);

        if(messageEntityRepository.existsByMessageId(messageEntity.getMessageId())){
            log.debug("Message exists, Method handleNewMessage, MessageId = {}", messageEntity.getMessageId());
            return;
        }
        messageEntityRepository.save(messageEntity);

        sendToGoogleSheets(messageEntity);
        if(messageEntity.getGoogleSheetsStatus() == false){
            return;
        }

        JiraRequestDTO jiraRequestDTO = JiraRequestDTO.createFromMessageEntity(messageEntity, messageEntity.getAppealId());

        sendJira(jiraRequestDTO, messageEntity);
        if(messageEntity.getJiraStatus() == false){
            return;
        }

        sendToTelegram(messageEntity);

        sendReplyToUser(messageEntity);

        messageEntityRepository.save(messageEntity);
    }


    private void sendToTelegram(MessageEntity messageEntity){
        NewTelegramMessageDTO newTelegramMessageDTO = new NewTelegramMessageDTO(messageEntity.getAppealId(),
                messageEntity.getEmail(),
                messageEntity.getTitle(),
                messageEntity.getJiraMessageUri());

        try {
            telegramService.notify(newTelegramMessageDTO);
            messageEntity.setTelegramStatus(true);
        }
        catch (Exception e){
            messageEntity.setTelegramStatus(false);
            log.error("Error in method sendToTelegram: {}\nMessageId = {}", e.getMessage(), messageEntity.getMessageId());
            messageEntity.setError(true);
            messageEntityRepository.save(messageEntity);
        }


    }


    private void sendReplyToUser(MessageEntity messageEntity){

        try {
            emailReplyService.sendReply(messageEntity);
            messageEntity.setAnswerMailStatus(true);
        }
        catch (MessagingException e){
            messageEntity.setAnswerMailStatus(false);
            log.error("Error in method sendReplyToUser: {}\nMessageId = {}", e.getMessage(), messageEntity.getMessageId());
            messageEntity.setError(true);
            messageEntityRepository.save(messageEntity);
        }


    }

    private void sendJira(JiraRequestDTO jiraRequestDTO, MessageEntity messageEntity){
        try {
            String jiraMessageUri = jiraService.createIssue(jiraRequestDTO);
            messageEntity.setJiraStatus(true);
            messageEntity.setJiraMessageUri(jiraMessageUri);
        }
        catch (Exception e){
            messageEntity.setJiraStatus(false);
            log.error("Error in method sendJira: {}\nMessageId = {}", e.getMessage(), messageEntity.getMessageId());
            messageEntity.setError(true);
            messageEntityRepository.save(messageEntity);
        }
    }


    private void sendToGoogleSheets(MessageEntity messageEntity) {
        try {
            RecordDTO recordDTO = new RecordDTO(messageEntity.getTitle(), messageEntity.getDescription(), messageEntity.getCreateDate());
            int appealId = googleSheetsService.addRow(recordDTO);
            messageEntity.setGoogleSheetsStatus(true);
            messageEntity.setAppealId(appealId);
        }
        catch (Exception e){
            messageEntity.setGoogleSheetsStatus(false);
            log.error("Error in method sendToGoogleSheets: {}\nMessageId = {}", e.getMessage(), messageEntity.getMessageId());
            messageEntity.setError(true);
            messageEntityRepository.save(messageEntity);
        }
    }

    @Scheduled(fixedRate = 600000)
    public void solveErrorMessages(){
        log.info("Search error messages...");
        List<MessageEntity> messages =  messageEntityRepository.findErrorMessages();
        log.info("find {} error messages", messages.size());


        for(var message : messages){
            if(!message.getGoogleSheetsStatus()){
                sendToGoogleSheets(message);
                if(message.getGoogleSheetsStatus() == false){
                    continue;
                }
            }

            if(!message.getJiraStatus()){
                if(message.getAppealId() == null){
                    messageEntityRepository.save(message);
                    continue;
                }

                JiraRequestDTO jiraRequestDTO = JiraRequestDTO.createFromMessageEntity(message, message.getAppealId());
                sendJira(jiraRequestDTO, message);
                if(message.getJiraStatus() == false){
                    continue;
                }
            }

            if(!message.getTelegramStatus()){
                sendToTelegram(message);
                if(message.getTelegramStatus() == false){
                    continue;
                }
            }

            if(!message.getAnswerMailStatus()){
                sendReplyToUser(message);
                if(message.getAnswerMailStatus() == false){
                    continue;
                }
            }

            message.setError(false);
            messageEntityRepository.save(message);
        }
    }

}

