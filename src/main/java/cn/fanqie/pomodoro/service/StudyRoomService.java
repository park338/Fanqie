package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.StudyDtos.*;
import cn.fanqie.pomodoro.entity.*;
import cn.fanqie.pomodoro.repository.*;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudyRoomService {
    private static final String DEFAULT_ROOM = "default";
    private final StudyRoomRepository rooms;
    private final StudyRoomMemberRepository members;
    private final ChatMessageRepository messages;
    private final UserRepository users;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final StudyConnections connections;

    public StudyRoomService(StudyRoomRepository rooms, StudyRoomMemberRepository members,
                            ChatMessageRepository messages, UserRepository users, Clock clock,
                            org.springframework.context.ApplicationEventPublisher events, StudyConnections connections) {
        this.rooms = rooms; this.members = members; this.messages = messages; this.users = users; this.clock = clock;
        this.events = events;
        this.connections = connections;
    }

    @Transactional
    public RoomDto defaultRoom() {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = rooms.findByRoomKey(DEFAULT_ROOM).orElseGet(this::createDefaultRoom);
        ensureMember(room, userId);
        return new RoomDto(room.getId(), room.getRoomKey(), room.getName(),
                (int) members.findAll().stream().filter(member -> member.getRoom().getId().equals(room.getId())).count());
    }

    @Transactional
    public List<ChatMessageDto> history() {
        StudyRoomEntity room = requireDefaultRoom();
        ensureMember(room, UserContext.requireUserId());
        return messages.findTop50ByRoomIdOrderByCreatedAtDesc(room.getId()).stream()
                .sorted(Comparator.comparing(ChatMessageEntity::getCreatedAt))
                .map(this::toDto).toList();
    }

    @Transactional
    public ChatMessageDto send(SendMessageRequest request) {
        Long userId = UserContext.requireUserId();
        var content = ChatContent.from(request);
        StudyRoomEntity room = requireDefaultRoom();
        ensureMember(room, userId);
        ChatMessageEntity entity = new ChatMessageEntity();
        entity.setRoom(room); entity.setSender(requireUser(userId)); entity.setContent(content.content()); entity.setMessageType(content.messageType()); entity.setCreatedAt(now());
        var dto = toDto(messages.save(entity));
        events.publishEvent(new ChatMessagePublished(room.getId(), List.of(), dto));
        return dto;
    }

    @Transactional(readOnly = true)
    public List<StudyUserDto> online() {
        UserContext.requireUserId();
        return users.findAllById(connections.onlineUserIds()).stream()
                .filter(user -> user.getStatus() == cn.fanqie.pomodoro.domain.UserStatus.ACTIVE)
                .map(user -> new StudyUserDto(user.getId(), user.getNickname(), user.getUsername())).toList();
    }

    private StudyRoomEntity requireDefaultRoom() {
        return rooms.findByRoomKey(DEFAULT_ROOM).orElseGet(this::createDefaultRoom);
    }
    private StudyRoomEntity createDefaultRoom() {
        StudyRoomEntity room = new StudyRoomEntity(); room.setRoomKey(DEFAULT_ROOM); room.setName("公共自习室"); room.setCreatedAt(now()); return rooms.save(room);
    }
    private void ensureMember(StudyRoomEntity room, Long userId) {
        LocalDateTime now = now();
        StudyRoomMemberEntity member = members.findByRoomIdAndUserId(room.getId(), userId).orElseGet(() -> {
            StudyRoomMemberEntity value = new StudyRoomMemberEntity(); value.setRoom(room); value.setUser(requireUser(userId)); value.setJoinedAt(now); return value;
        });
        member.setLastSeenAt(now); members.save(member);
    }
    private void requireMember(Long roomId, Long userId) {
        if (members.findByRoomIdAndUserId(roomId, userId).isEmpty()) throw new ApiException(HttpStatus.FORBIDDEN, "请先加入自习室");
    }
    private UserEntity requireUser(Long id) { return users.findById(id).filter(user -> user.getStatus().name().equals("ACTIVE")).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "请先登录")); }
    private ChatMessageDto toDto(ChatMessageEntity value) { return new ChatMessageDto(value.getId(), value.getSender().getId(), value.getSender().getNickname(), value.getContent(), value.getMessageType(), value.getCreatedAt(), null); }
    private LocalDateTime now() { return LocalDateTime.now(clock); }
}
