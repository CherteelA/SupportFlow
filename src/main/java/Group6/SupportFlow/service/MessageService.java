package Group6.SupportFlow.service;


import Group6.SupportFlow.DTO.NewMessageDTO;
import Group6.SupportFlow.DTO.RecordDTO;
import Group6.SupportFlow.entity.MessageEntity;
import Group6.SupportFlow.repository.MessageEntityRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.GeneralSecurityException;

@Slf4j
@Service
public class MessageService {
    private final GoogleSheetsService googleSheetsService;
    private final MessageEntityRepository messageEntityRepository;

    public MessageService(GoogleSheetsService googleSheetsService, MessageEntityRepository messageEntityRepository) {
        this.googleSheetsService = googleSheetsService;
        this.messageEntityRepository = messageEntityRepository;
    }

    @Async
    @EventListener
    @Transactional(rollbackFor = {GeneralSecurityException.class, IOException.class})
    public void handleNewMessage(NewMessageDTO newMessageDTO) throws GeneralSecurityException, IOException {
        log.debug("Start method handleNewMessage, MessageId = {}", newMessageDTO.messageId());
        MessageEntity messageEntity = new MessageEntity(newMessageDTO.messageId(), newMessageDTO.title(), newMessageDTO.description());

        if(messageEntityRepository.existsByMessageId(messageEntity.getMessageId())){
            log.debug("Message exists, Method handleNewMessage, MessageId = {}", messageEntity.getMessageId());
            return;
        }
        messageEntityRepository.save(messageEntity);


        RecordDTO recordDTO = new RecordDTO(messageEntity.getTitle(), messageEntity.getDescription(), messageEntity.getCreateDate());
        googleSheetsService.addRow(recordDTO);

        //todo Jira + Telegram + SMTP
    }
}
