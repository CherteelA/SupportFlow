package Group6.SupportFlow.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "system_settings")
public class SystemSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 100)
    private String settingKey; // Ключ настройки (например, "mail.check.interval")

    @Column(nullable = false, columnDefinition = "TEXT")
    private String settingValue; // Значение настройки (например, "120000")
}