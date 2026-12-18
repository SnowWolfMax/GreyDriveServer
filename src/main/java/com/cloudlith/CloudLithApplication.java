package com.cloudlith;

import com.cloudlith.bootstrap.Bootstrap;
import com.cloudlith.cli.AdminCli;
import com.cloudlith.config.CloudLithProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableConfigurationProperties(CloudLithProperties.class)
@EnableScheduling
@EnableAsync
public class CloudLithApplication {

    public static void main(String[] args) {
        Bootstrap.init();
        if (AdminCli.isCommand(args)) {
            System.exit(AdminCli.run(args));
        }
        SpringApplication.run(CloudLithApplication.class, args);
    }
}
