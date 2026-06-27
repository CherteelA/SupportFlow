package Group6.SupportFlow.service;


import Group6.SupportFlow.DTO.NewMessageDTO;
import Group6.SupportFlow.DTO.NewTelegramMessageDTO;
import Group6.SupportFlow.DTO.RecordDTO;
import Group6.SupportFlow.DTO.JiraRequestDTO;
import Group6.SupportFlow.entity.MessageEntity;
import Group6.SupportFlow.repository.MessageEntityRepository;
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
    public MessageService(GoogleSheetsService googleSheetsService, MessageEntityRepository messageEntityRepository, JiraService jiraService) {
        this.googleSheetsService = googleSheetsService;
        this.messageEntityRepository = messageEntityRepository;
        this.jiraService = jiraService;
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
        if(messageEntity.getAppealId() == null){
            return;
        }

        JiraRequestDTO jiraRequestDTO = JiraRequestDTO.createFromMessageEntity(messageEntity, messageEntity.getAppealId());

        sendJira(jiraRequestDTO, messageEntity);
        if(messageEntity.getJiraMessageUri() == null){
            return;
        }

        NewTelegramMessageDTO newTelegramMessageDTO = new NewTelegramMessageDTO(jiraRequestDTO.getId(),
                                                                                jiraRequestDTO.getEmail(),
                                                                                jiraRequestDTO.getTitle(),
                                                                                messageEntity.getJiraMessageUri());

        //todo telegram


        //todo письмо-ответ


        messageEntityRepository.save(messageEntity);
    }

    private void sendJira(JiraRequestDTO jiraRequestDTO, MessageEntity messageEntity){
        try {
            String jiraMessageUri = jiraService.createIssue(jiraRequestDTO);
            messageEntity.setJiraStatus(true);
            messageEntity.setJiraMessageUri(jiraMessageUri);
        }
        catch (Exception e){
            log.error("Error in method handleNewMessage: {}\nMessageId = {}", e.getMessage(), messageEntity.getMessageId());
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
            log.error("Error in method handleNewMessage: {}\nMessageId = {}", e.getMessage(), messageEntity.getMessageId());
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
                if(message.getAppealId() == null){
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
                if(message.getJiraMessageUri() == null){
                    continue;
                }
            }

            if(!message.getTelegramStatus()){
                NewTelegramMessageDTO newTelegramMessageDTO = new NewTelegramMessageDTO(message.getAppealId(),
                        message.getEmail(),
                        message.getTitle(),
                        message.getJiraMessageUri());
                //todo телеграм
            }

            if(!message.getAnswerMailStatus()){
                //todo письмо-ответ
            }

            message.setError(false);
            messageEntityRepository.save(message);
        }
    }

}

