package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.StudyDtos.SendMessageRequest;
import java.util.Locale;
import org.springframework.http.HttpStatus;

record ChatContent(String content, String messageType) {
    static ChatContent from(SendMessageRequest request) {
        String content = request == null || request.content() == null ? "" : request.content().strip();
        if (content.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "消息不能为空");
        if (content.length() > 500) throw new ApiException(HttpStatus.BAD_REQUEST, "消息不能超过 500 个字符");
        String type = request.messageType() == null ? "TEXT" : request.messageType().toUpperCase(Locale.ROOT);
        if (!type.equals("TEXT") && !type.equals("EMOJI")) throw new ApiException(HttpStatus.BAD_REQUEST, "消息类型无效");
        return new ChatContent(content, type);
    }
}
