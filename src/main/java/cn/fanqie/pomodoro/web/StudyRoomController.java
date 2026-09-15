package cn.fanqie.pomodoro.web;

import cn.fanqie.pomodoro.dto.StudyDtos.*;
import cn.fanqie.pomodoro.service.StudyRoomService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/study")
public class StudyRoomController {
    private final StudyRoomService study;
    public StudyRoomController(StudyRoomService study) { this.study = study; }
    @GetMapping("/room") public RoomDto room() { return study.defaultRoom(); }
    @GetMapping("/online") public List<StudyUserDto> online() { return study.online(); }
    @GetMapping("/messages") public List<ChatMessageDto> history() { return study.history(); }
    @PostMapping("/messages") @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto send(@Valid @RequestBody SendMessageRequest request) { return study.send(request); }
}
