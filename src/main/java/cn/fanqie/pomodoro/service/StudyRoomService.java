package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.StudyDtos.*;
import cn.fanqie.pomodoro.entity.*;
import cn.fanqie.pomodoro.repository.*;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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

    @Transactional(readOnly = true)
    public List<RoomSummaryDto> listRooms() {
        Long userId = UserContext.requireUserId();
        Set<Long> joinedRoomIds = members.findByUserId(userId).stream()
                .map(member -> member.getRoom().getId()).collect(Collectors.toSet());
        return rooms.findAllByOrderByCreatedAtDesc().stream()
                .map(room -> summary(room,
                        joinedRoomIds.contains(room.getId()) || DEFAULT_ROOM.equals(room.getRoomKey()), userId))
                .toList();
    }

    @Transactional
    public RoomSummaryDto createRoom(CreateRoomRequest request) {
        Long userId = UserContext.requireUserId();
        String name = request.name().trim();
        if (name.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "自习室名称不能为空");
        StudyRoomEntity room = new StudyRoomEntity();
        room.setRoomKey(UUID.randomUUID().toString());
        room.setName(name);
        room.setCreatedAt(now());
        room.setOwner(requireUser(userId));
        room = rooms.save(room);
        ensureMember(room, userId);
        return summary(room, true, userId);
    }

    @Transactional
    public RoomSummaryDto joinRoom(Long roomId) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        requireEnabled(room);
        ensureMember(room, userId);
        return summary(room, true, userId);
    }

    @Transactional
    public RoomSummaryDto leaveRoom(Long roomId) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        if (DEFAULT_ROOM.equals(room.getRoomKey())) return summary(room, true, userId);
        members.findByRoomIdAndUserId(roomId, userId).ifPresent(members::delete);
        members.flush();
        return summary(room, false, userId);
    }

    @Transactional(readOnly = true)
    public RoomSummaryDto room(Long roomId) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        return summary(room, canAccess(room, userId), userId);
    }

    @Transactional
    public RoomSummaryDto disableRoom(Long roomId) {
        return setDisabled(roomId, true);
    }

    @Transactional
    public RoomSummaryDto enableRoom(Long roomId) {
        return setDisabled(roomId, false);
    }

    @Transactional
    public void deleteRoom(Long roomId) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        if (DEFAULT_ROOM.equals(room.getRoomKey())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "公共自习室不能删除");
        }
        requireOwner(room, userId);
        rooms.delete(room);
        rooms.flush();
    }

    private RoomSummaryDto setDisabled(Long roomId, boolean disabled) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        requireOwner(room, userId);
        if (DEFAULT_ROOM.equals(room.getRoomKey())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "公共自习室不能禁用");
        }
        room.setDisabled(disabled);
        rooms.save(room);
        return summary(room, members.findByRoomIdAndUserId(roomId, userId).isPresent(), userId);
    }

    @Transactional
    public List<ChatMessageDto> history() {
        StudyRoomEntity room = requireDefaultRoom();
        ensureMember(room, UserContext.requireUserId());
        return history(room);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageDto> history(Long roomId) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        requireAccess(room, userId);
        return history(room);
    }

    @Transactional
    public ChatMessageDto send(SendMessageRequest request) {
        Long userId = UserContext.requireUserId();
        var content = ChatContent.from(request);
        StudyRoomEntity room = requireDefaultRoom();
        ensureMember(room, userId);
        return send(room, userId, content);
    }

    @Transactional
    public ChatMessageDto send(Long roomId, SendMessageRequest request) {
        Long userId = UserContext.requireUserId();
        var content = ChatContent.from(request);
        StudyRoomEntity room = requireRoom(roomId);
        requireAccess(room, userId);
        return send(room, userId, content);
    }

    private ChatMessageDto send(StudyRoomEntity room, Long userId, ChatContent content) {
        ChatMessageEntity entity = new ChatMessageEntity();
        entity.setRoom(room); entity.setSender(requireUser(userId)); entity.setContent(content.content()); entity.setMessageType(content.messageType()); entity.setCreatedAt(now());
        var dto = toDto(messages.save(entity));
        events.publishEvent(new ChatMessagePublished(room.getId(), List.of(), dto));
        return dto;
    }

    @Transactional(readOnly = true)
    public List<StudyUserDto> online() {
        UserContext.requireUserId();
        return onlineUsers(requireDefaultRoom());
    }

    @Transactional(readOnly = true)
    public List<StudyUserDto> online(Long roomId) {
        Long userId = UserContext.requireUserId();
        StudyRoomEntity room = requireRoom(roomId);
        requireAccess(room, userId);
        return onlineUsers(room);
    }

    @Transactional(readOnly = true)
    public boolean canAccessRoom(Long roomId, Long userId) {
        return rooms.findById(roomId).map(room -> canAccess(room, userId)).orElse(false);
    }

    private List<StudyUserDto> onlineUsers(StudyRoomEntity room) {
        Set<Long> onlineIds = new HashSet<>(connections.onlineUserIds());
        if (!DEFAULT_ROOM.equals(room.getRoomKey())) {
            Set<Long> memberIds = members.findByRoomId(room.getId()).stream()
                    .map(member -> member.getUser().getId()).collect(Collectors.toSet());
            onlineIds.retainAll(memberIds);
        }
        return users.findAllById(onlineIds).stream()
                .filter(user -> user.getStatus() == cn.fanqie.pomodoro.domain.UserStatus.ACTIVE)
                .map(user -> new StudyUserDto(user.getId(), user.getNickname(), user.getUsername())).toList();
    }

    private StudyRoomEntity requireDefaultRoom() {
        return rooms.findByRoomKey(DEFAULT_ROOM).orElseGet(this::createDefaultRoom);
    }
    private StudyRoomEntity requireRoom(Long roomId) {
        return rooms.findById(roomId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "自习室不存在"));
    }
    private RoomSummaryDto summary(StudyRoomEntity room, boolean joined) {
        return summary(room, joined, UserContext.requireUserId());
    }
    private RoomSummaryDto summary(StudyRoomEntity room, boolean joined, Long userId) {
        return new RoomSummaryDto(room.getId(), room.getRoomKey(), room.getName(),
                (int) members.countByRoomId(room.getId()), joined, room.isDisabled(), isOwner(room, userId));
    }
    private List<ChatMessageDto> history(StudyRoomEntity room) {
        return messages.findTop50ByRoomIdOrderByCreatedAtDesc(room.getId()).stream()
                .sorted(Comparator.comparing(ChatMessageEntity::getCreatedAt))
                .map(this::toDto).toList();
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
    private void requireAccess(StudyRoomEntity room, Long userId) {
        requireEnabled(room);
        if (!canAccess(room, userId)) throw new ApiException(HttpStatus.FORBIDDEN, "请先加入自习室");
    }
    private boolean canAccess(StudyRoomEntity room, Long userId) {
        return !room.isDisabled() && (DEFAULT_ROOM.equals(room.getRoomKey())
                || members.findByRoomIdAndUserId(room.getId(), userId).isPresent());
    }
    private void requireEnabled(StudyRoomEntity room) {
        if (room.isDisabled()) throw new ApiException(HttpStatus.FORBIDDEN, "自习室已禁用");
    }
    private void requireOwner(StudyRoomEntity room, Long userId) {
        if (!isOwner(room, userId)) throw new ApiException(HttpStatus.FORBIDDEN, "只有创建者可以管理自习室");
    }
    private boolean isOwner(StudyRoomEntity room, Long userId) {
        return room.getOwner() != null && room.getOwner().getId().equals(userId);
    }
    private UserEntity requireUser(Long id) { return users.findById(id).filter(user -> user.getStatus().name().equals("ACTIVE")).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "请先登录")); }
    private ChatMessageDto toDto(ChatMessageEntity value) { return new ChatMessageDto(value.getId(), value.getSender().getId(), value.getSender().getNickname(), value.getContent(), value.getMessageType(), value.getCreatedAt(), null); }
    private LocalDateTime now() { return LocalDateTime.now(clock); }
}
