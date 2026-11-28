package ar.edu.unsam.ddso.tp.controller.telegram;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables {@code @Scheduled}, used by the Telegram long polling loop. */
@Configuration
@EnableScheduling
public class TelegramConfig {}
