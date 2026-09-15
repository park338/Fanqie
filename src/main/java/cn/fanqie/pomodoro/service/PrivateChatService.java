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
public class PrivateChatService {
    private final PrivateConversationRepository conversations;
    private final PrivateConversationMemberRepository members;
    private final PrivateMessageRepository messages;
    private final UserRepository users;
    private final AuthService auth;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;

    public PrivateChatService(PrivateConversationRepository conversations, PrivateConversationMemberRepository members,
            PrivateMessageRepository messages, UserRepository users, AuthService auth, Clock clock,
            org.springframework.context.ApplicationEventPublisher events) {
        this.conversations = conversations;
        this.members = members;
        this.messages = messages;
        this.users = users;
        this.auth = auth;
        this.clock = clock;
        this.events = events;
    }

    @Transactional
    public ConversationDto open(Long peerId) {
        Long userId = UserContext.requireUserId();
        UserEntity me = auth.require(userId);
        if (peerId == null || peerId.equals(userId)) throw new ApiException(HttpStatus.BAD_REQUEST, "请选择另一位同学");
        UserEntity peer = users.findById(peerId).filter(u -> u.getStatus() == cn.fanqie.pomodoro.domain.UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "用户不存在"));
        // Both directions of a conversation use the same database lock, including across app instances.
        users.findLockedById(Math.min(userId, peerId)).orElseThrow();
        var conversation = members.findBetween(userId, peerId).orElseGet(() -> {
            var entity = new PrivateConversationEntity();
            entity.setCreatedAt(LocalDateTime.now(clock));
            entity = conversations.save(entity);
            for (var user : List.of(me, peer)) {
                var member = new PrivateConversationMemberEntity();
                member.setConversation(entity);
                member.setUser(user);
                members.save(member);
            }
            return entity;
        });
        return new ConversationDto(conversation.getId(), peerId, peer.getNickname());
    }

    @Transactional(readOnly = true)
    public List<ConversationDto> list() {
        Long userId = UserContext.requireUserId();
        return members.findByUserIdOrderByConversationIdDesc(userId).stream().map(member -> {
            var peer = members.findByConversationId(member.getConversation().getId()).stream()
                    .map(PrivateConversationMemberEntity::getUser).filter(u -> !u.getId().equals(userId)).findFirst().orElseThrow();
            return new ConversationDto(member.getConversation().getId(), peer.getId(), peer.getNickname());
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<ChatMessageDto> history(Long id) {
        requireConversation(id);
        return messages.findTop50ByConversationIdOrderByCreatedAtDesc(id).stream()
                .sorted(Comparator.comparing(PrivateMessageEntity::getId)).map(this::toDto).toList();
    }

    @Transactional
    public ChatMessageDto send(Long id, SendMessageRequest request) {
        var conversation = requireConversation(id);
        var content = ChatContent.from(request);
        var entity = new PrivateMessageEntity();
        entity.setConversation(conversation);
        entity.setSender(auth.require(UserContext.requireUserId()));
        entity.setContent(content.content());
        entity.setMessageType(content.messageType());
        entity.setCreatedAt(LocalDateTime.now(clock));
        var dto = toDto(messages.save(entity));
        var recipients = members.findByConversationId(id).stream().map(member -> member.getUser().getId()).toList();
        events.publishEvent(new ChatMessagePublished(null, recipients, dto));
        return dto;
    }

    private PrivateConversationEntity requireConversation(Long id) {
        Long userId = UserContext.requireUserId();
        return members.findByConversationIdAndUserId(id, userId)
                .map(PrivateConversationMemberEntity::getConversation)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "会话不存在"));
    }

    private ChatMessageDto toDto(PrivateMessageEntity value) {
        return new ChatMessageDto(value.getId(), value.getSender().getId(), value.getSender().getNickname(),
                value.getContent(), value.getMessageType(), value.getCreatedAt(), value.getConversation().getId());
    }
}
