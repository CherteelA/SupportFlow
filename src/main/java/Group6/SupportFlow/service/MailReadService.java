package Group6.SupportFlow.service;

import Group6.SupportFlow.DTO.NewMessageDTO;
import jakarta.annotation.PostConstruct;
import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.FlagTerm;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Properties;
import java.util.UUID;

@Slf4j
@EnableScheduling
@Service
public class MailReadService {
    private final ApplicationEventPublisher eventPublisher;
    private final String host;
    private final String username;
    private final String password;

    public MailReadService(ApplicationEventPublisher eventPublisher, @Value("${mail.imap.host}") String host,
                           @Value("${mail.imap.username}")String username,
                           @Value("${mail.imap.password}")String password) {
        this.eventPublisher = eventPublisher;
        this.host = host;
        this.username = username;
        this.password = password;
    }

    private Session mailSession;

    @PostConstruct
    public void init() {
        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.imap.host", host);
        props.put("mail.imap.port", "993");
        props.put("mail.imap.ssl.enable", "true");

        props.put("mail.imaps.connectiontimeout", "10000");
        props.put("mail.imaps.timeout", "10000");
        props.put("mail.imaps.ssl.protocols", "TLSv1.2");
        this.mailSession = Session.getInstance(props);
    }


    @Scheduled(fixedRate = 120000)
    public void checkMail() {
        log.info("Checking for new messages...");
        Store store = null;
        Folder inbox = null;

        try {
            store = mailSession.getStore("imaps");
            store.connect(host, username, password);

            inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_WRITE);
            Message[] messages = inbox.search(new FlagTerm(new Flags(Flags.Flag.SEEN), false));
            int count = (messages != null) ? messages.length : 0;
            log.info("Found {} new messages", count);
            if (messages != null) {
                for (Message message : messages) {
                    try {
                        processSingleMail(message);
                        message.setFlag(Flags.Flag.SEEN, true);
                    } catch (Exception e) {
                        log.error("Failed to process message from {}", message.getFrom()[0], e);
                    }
                }
            }

        } catch (Exception e) {
            log.error("Error during mail check: {}", e.getMessage());
        } finally {
            try {
                if (inbox != null && inbox.isOpen()) {
                    inbox.close(false);
                }
                if (store != null && store.isConnected()) {
                    store.close();
                }
            } catch (Exception e) {
                log.error("Error while closing mail resources", e);
            }
        }
    }



    public void processSingleMail(Message message) throws Exception {
        log.debug("Start processSingleMail, message from {}", message.getFrom()[0]);
        String description = getTextFromMessage(message);
        String title = message.getSubject();
        if(description == null){
            log.debug("Cannot read description, method processSingleMail");
            return;
        }
        if(title == null || title.isEmpty()){
            int maxLength = Math.min(description.length(), 50);
            title = description.substring(0, maxLength).replace("\n", " ").replace("\r", " ");
        }
        if (description.length() > 50) {
            title += "...";
        }

        String messageId = null;
        if (message instanceof MimeMessage) {
            messageId = ((MimeMessage) message).getMessageID();
        }
        if (messageId == null){
            messageId = UUID.randomUUID().toString();
        }
        eventPublisher.publishEvent(new NewMessageDTO(messageId, title, description, ((InternetAddress) message.getFrom()[0]).getAddress()));
    }


    public String getTextFromMessage(Message message) throws Exception {
        log.debug("Start method getTextFromMessage, try get description");
        log.debug("");
        Object content = message.getContent();

        if (content instanceof String) {
            log.debug("Is String, method getTextFromMessage");
            return (String) content;
        }

        if (content instanceof Multipart multipart) {
            log.debug("Is Multipart, method getTextFromMessage");
            return getTextFromMultipart(multipart);
        }
        return null;
    }

    public String getTextFromMultipart(Multipart multipart) throws Exception {
        String result = "";
        for (int i = 0; i < multipart.getCount(); i++) {
            BodyPart part = multipart.getBodyPart(i);
            if (part.isMimeType("text/plain")) {
                return part.getContent().toString();
            } else if (part.isMimeType("text/html")) {
                String html = part.getContent().toString();
                result = Jsoup.parse(html).text();
            } else if (part.getContent() instanceof Multipart) {
                result = getTextFromMultipart((Multipart) part.getContent());
            }
        }
        return result;
    }


}
