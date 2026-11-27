package net.lop223.helpdesksystem.service.userclient;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(UserClientTransportProperties.class)
public class UserClientTransportConfig {
}