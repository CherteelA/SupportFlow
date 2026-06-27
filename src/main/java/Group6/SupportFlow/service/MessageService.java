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
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;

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

        int appealId;
        try{
            appealId = sendToGoogleSheetsAndReturnAppealId(messageEntity);
        }
        catch (Exception e){
            e.printStackTrace();
            messageEntity.setError(true);
            messageEntityRepository.save(messageEntity);
            return;
        }

        JiraRequestDTO jiraRequestDTO = JiraRequestDTO.createFromMessageEntity(messageEntity, appealId);

        String jiraMessageUri;
        try {
            jiraMessageUri = jiraService.createIssue(jiraRequestDTO);
            messageEntity.setJiraStatus(true);
        }
        catch (RuntimeException e){
            log.error("Error in method handleNewMessage: {}", e.getMessage());
            messageEntity.setError(true);
            messageEntityRepository.save(messageEntity);
            return;
        }

        NewTelegramMessageDTO newTelegramMessageDTO = new NewTelegramMessageDTO(jiraRequestDTO.getId(),
                                                                                jiraRequestDTO.getEmail(),
                                                                                jiraRequestDTO.getTitle(),
                                                                                jiraMessageUri);

        //todo telegram

        
        //todo mail SMTP


        messageEntityRepository.save(messageEntity);
    }


    private int sendToGoogleSheetsAndReturnAppealId(MessageEntity messageEntity) throws GeneralSecurityException, IOException {
        RecordDTO recordDTO = new RecordDTO(messageEntity.getTitle(), messageEntity.getDescription(), messageEntity.getCreateDate());
        int appealId = googleSheetsService.addRow(recordDTO);
        messageEntity.setGoogleSheetsStatus(true);
        return appealId;
    }

}

