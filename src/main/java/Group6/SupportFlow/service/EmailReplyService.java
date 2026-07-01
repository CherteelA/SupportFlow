package Group6.SupportFlow.service;


import Group6.SupportFlow.entity.Ticket;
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
    private final SettingsService settingsService;
    private final TemplateEngine templateEngine;
    public EmailReplyService(@Value("${mail.imap.username}") String fromEmail, JavaMailSender mailSender, SettingsService settingsService, TemplateEngine templateEngine) {
        this.fromEmail = fromEmail;
        this.mailSender = mailSender;
        this.settingsService = settingsService;
        this.templateEngine = templateEngine;
    }

    public void sendReply(Ticket ticket) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(fromEmail);
        helper.setTo(ticket.getSenderEmail());


        String subject = ticket.getSubject();
        if (!subject.toLowerCase().startsWith("re:")) {
            subject = "Re: " + subject;
        }
        helper.setSubject(subject);


        Context context = new Context();
        context.setVariable("appealId", ticket.getAppealId());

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

        String template = settingsService.getSettingValue("email_reply_template", defaultHtml);

        String htmlContent = template
                .replace("{{id}}", String.valueOf(ticket.getAppealId()))
                .replace("{{mail}}", ticket.getSenderEmail())
                .replace("{{subject}}", ticket.getSubject())
                .replace("{{body}}", ticket.getBody() != null ? ticket.getBody() : "")
                .replace("{{status}}", ticket.getStatus())
                .replace("{{jiraUri}}", ticket.getJiraUri() != null ? ticket.getJiraUri() : "");

        helper.setText(htmlContent, true);

        message.setHeader("In-Reply-To", ticket.getMessageId());
        message.setHeader("References", ticket.getMessageId());

        mailSender.send(message);
    }
}
