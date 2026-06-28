package Group6.SupportFlow.service;

import Group6.SupportFlow.entity.MessageEntity;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class EmailReplyService {

    private final String fromEmail;
    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    public EmailReplyService(@Value("${mail.imap.username}") String fromEmail, JavaMailSender mailSender, TemplateEngine templateEngine) {
        this.fromEmail = fromEmail;
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
    }

    public void sendReply(MessageEntity messageEntity) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(fromEmail);
        helper.setTo(messageEntity.getEmail());


        String subject = messageEntity.getTitle();
        if (!subject.toLowerCase().startsWith("re:")) {
            subject = "Re: " + subject;
        }
        helper.setSubject(subject);


        Context context = new Context();
        context.setVariable("appealId", messageEntity.getAppealId());

        String htmlContent = templateEngine.process("reply-template", context);
        helper.setText(htmlContent, true);

        message.setHeader("In-Reply-To", messageEntity.getMessageId());
        message.setHeader("References", messageEntity.getMessageId());

        mailSender.send(message);
    }

}
