package cn.fanqie.pomodoro.web;

import cn.fanqie.pomodoro.dto.StudyDtos.*;
import cn.fanqie.pomodoro.service.PrivateChatService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/study/conversations")
public class PrivateChatController {
    private final PrivateChatService chat;
    public PrivateChatController(PrivateChatService chat) { this.chat = chat; }
    @GetMapping public List<ConversationDto> list() { return chat.list(); }
    @PostMapping public ConversationDto open(@Valid @RequestBody CreateConversationRequest request) { return chat.open(request.userId()); }
    @GetMapping("/{id}/messages") public List<ChatMessageDto> history(@PathVariable Long id) { return chat.history(id); }
    @PostMapping("/{id}/messages") @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto send(@PathVariable Long id, @Valid @RequestBody SendMessageRequest request) { return chat.send(id, request); }
}
