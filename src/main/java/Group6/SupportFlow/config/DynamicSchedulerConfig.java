package Group6.SupportFlow.config;


import Group6.SupportFlow.service.MailReadService;
import Group6.SupportFlow.service.SettingsService;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import java.time.Instant;
import java.util.Date;
import java.util.Optional;

@Configuration
@EnableScheduling
public class DynamicSchedulerConfig implements SchedulingConfigurer {

    private final MailReadService mailReadService;
    private final SettingsService settingsService;

    public DynamicSchedulerConfig(MailReadService mailReadService, SettingsService settingsService) {
        this.mailReadService = mailReadService;
        this.settingsService = settingsService;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar taskRegistrar) {
        taskRegistrar.addTriggerTask(
                () -> mailReadService.checkMail(),
                triggerContext -> {
                    long interval = settingsService.getMailCheckInterval();
                    Instant lastActual = triggerContext.lastActualExecution();

                    if (lastActual == null) {
                        return Instant.now().plusSeconds(1);
                    }
                    return lastActual.plusMillis(interval*1000);
                }
        );
    }
}