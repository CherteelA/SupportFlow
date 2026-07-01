package Group6.SupportFlow.service;

import Group6.SupportFlow.entity.SystemSetting;
import Group6.SupportFlow.repository.SystemSettingRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
public class SettingsService {

    private final SystemSettingRepository settingRepository;

    // Spring сам создаст этот класс и передаст сюда репозиторий
    public SettingsService(SystemSettingRepository settingRepository) {
        this.settingRepository = settingRepository;
    }

    // Получить все настройки из БД (для отображения на странице)
    public List<SystemSetting> getAllSettings() {
        return settingRepository.findAll();
    }

    // Сохранить или обновить настройки (когда мы нажимаем кнопку "Сохранить" в админке)
    @Transactional
    public void updateSettings(Map<String, String> newSettings) {
        newSettings.forEach((key, value) -> {
            SystemSetting setting = settingRepository.findBySettingKey(key)
                    .orElse(new SystemSetting());

            setting.setSettingKey(key);
            setting.setSettingValue(value);
            settingRepository.save(setting);
        });
    }

    // Вспомогательный метод: получить значение конкретной настройки (понадобится в будущем для планировщика)
    public String getSettingValue(String key, String defaultValue) {
        return settingRepository.findBySettingKey(key)
                .map(SystemSetting::getSettingValue)
                .orElse(defaultValue);
    }

    public Long getMailCheckInterval(){
        Optional<SystemSetting> systemSettingOptional = settingRepository.findBySettingKey("mail_check_interval");
        if(systemSettingOptional.isEmpty()){
            return 120L;
        }
        else{
            String stringParam = systemSettingOptional.get().getSettingValue();
            return Long.parseLong(stringParam);
        }
    }


    @Transactional
    public void deleteSetting(String key) {
        settingRepository.findBySettingKey(key).ifPresent(settingRepository::delete);
    }

}