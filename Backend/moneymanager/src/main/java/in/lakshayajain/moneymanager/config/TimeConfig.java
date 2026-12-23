package in.lakshayajain.moneymanager.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** "Now" and "today" mean India time, wherever the server runs. */
@Configuration
public class TimeConfig {

    public static final String ZONE = "Asia/Kolkata";

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of(ZONE));
    }
}
