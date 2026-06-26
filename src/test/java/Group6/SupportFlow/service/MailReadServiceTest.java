package Group6.SupportFlow.service;


import Group6.SupportFlow.DTO.NewMessageDTO;
import jakarta.mail.Address;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MailReadServiceTest {

    @InjectMocks
    private MailReadService mailService;

    @Mock
    private ApplicationEventPublisher eventPublisher;



    @Test
    void shouldPublishEventWithCorrectData() throws Exception {

        MimeMessage mockMessage = mock(MimeMessage.class);
        when(mockMessage.getSubject()).thenReturn("Test Subject");
        when(mockMessage.getFrom()).thenReturn(new Address[]{new InternetAddress("test@test.com")});
        when(mockMessage.getMessageID()).thenReturn("unique-id-123");
        when(mockMessage.getContent()).thenReturn("Test description");

        mailService.processSingleMail(mockMessage);

        ArgumentCaptor<NewMessageDTO> captor = ArgumentCaptor.forClass(NewMessageDTO.class);
        verify(eventPublisher).publishEvent(captor.capture());

        NewMessageDTO result = captor.getValue();
        assertEquals("unique-id-123", result.messageId());
        assertEquals("Test Subject", result.title());
        assertEquals("Test description", result.description());
    }


    @Test
    void shouldReturnRightDescriptionFromMessageIfInstanceofString() throws Exception {
        MimeMessage mockMessage = mock(MimeMessage.class);
        when(mockMessage.getContent()).thenReturn("This is Strong content");

        String result = mailService.getTextFromMessage(mockMessage);
        assertEquals("This is Strong content", result);
    }

    @Test
    void shouldReturnRightDescriptionFromMessageIfInstanceofMultipart() throws Exception {
        MimeMessage mockMessage = mock(MimeMessage.class);
        Multipart mockMultipart = mock(Multipart.class);
        BodyPart mockPart = mock(BodyPart.class);

        when(mockMessage.getContent()).thenReturn(mockMultipart);
        when(mockMultipart.getCount()).thenReturn(1);
        when(mockMultipart.getBodyPart(0)).thenReturn(mockPart);

        when(mockPart.isMimeType("text/plain")).thenReturn(true);
        when(mockPart.getContent()).thenReturn("Text from Multipart");

        String result = mailService.getTextFromMessage(mockMessage);
        assertEquals("Text from Multipart", result);

        when(mockPart.isMimeType("text/plain")).thenReturn(false);
        when(mockPart.isMimeType("text/html")).thenReturn(true);
        String htmlContent = "<html><body><p>Hello,</p><b>Spring Boot</b></body></html>";
        when(mockPart.getContent()).thenReturn(htmlContent);
        result = mailService.getTextFromMessage(mockMessage);
        assertEquals("Hello, Spring Boot", result.trim());
    }


}
