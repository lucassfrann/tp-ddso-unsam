package ar.edu.unsam.ddso.tp.controller.telegram;

/**
 * What the bot answers in the chat: plain text and, optionally, the callback data of the "ver más"
 * button. When {@code moreCallbackData} is null the message goes without the button.
 */
public record TelegramReply(String text, String moreCallbackData) {}
