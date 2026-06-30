package Group6.SupportFlow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class SupportFlowApplication {

	public static void main(String[] args) {
		SpringApplication.run(SupportFlowApplication.class, args);
	}

}
