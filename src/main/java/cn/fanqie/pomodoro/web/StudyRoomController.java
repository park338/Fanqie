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
    @GetMapping("/rooms") public List<RoomSummaryDto> rooms() { return study.listRooms(); }
    @PostMapping("/rooms") @ResponseStatus(HttpStatus.CREATED)
    public RoomSummaryDto createRoom(@Valid @RequestBody CreateRoomRequest request) { return study.createRoom(request); }
    @PostMapping("/rooms/{roomId}/join")
    public RoomSummaryDto join(@PathVariable Long roomId) { return study.joinRoom(roomId); }
    @PostMapping("/rooms/{roomId}/disable")
    public RoomSummaryDto disable(@PathVariable Long roomId) { return study.disableRoom(roomId); }
    @PostMapping("/rooms/{roomId}/enable")
    public RoomSummaryDto enable(@PathVariable Long roomId) { return study.enableRoom(roomId); }
    @DeleteMapping("/rooms/{roomId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long roomId) { study.deleteRoom(roomId); }
    @DeleteMapping("/rooms/{roomId}/join")
    public RoomSummaryDto leave(@PathVariable Long roomId) { return study.leaveRoom(roomId); }
    @GetMapping("/rooms/{roomId}")
    public RoomSummaryDto room(@PathVariable Long roomId) { return study.room(roomId); }
    @GetMapping("/rooms/{roomId}/messages")
    public List<ChatMessageDto> history(@PathVariable Long roomId) { return study.history(roomId); }
    @PostMapping("/rooms/{roomId}/messages") @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto send(@PathVariable Long roomId, @Valid @RequestBody SendMessageRequest request) {
        return study.send(roomId, request);
    }
    @GetMapping("/online") public List<StudyUserDto> online() { return study.online(); }
    @GetMapping("/rooms/{roomId}/online")
    public List<StudyUserDto> online(@PathVariable Long roomId) { return study.online(roomId); }
    @GetMapping("/messages") public List<ChatMessageDto> history() { return study.history(); }
    @PostMapping("/messages") @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageDto send(@Valid @RequestBody SendMessageRequest request) { return study.send(request); }
}
