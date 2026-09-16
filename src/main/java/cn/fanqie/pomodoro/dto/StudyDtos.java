package cn.fanqie.pomodoro.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class StudyDtos {
    private StudyDtos() { }
    public record RoomDto(Long id, String roomKey, String name, int memberCount) { }
    public record RoomSummaryDto(Long id, String roomKey, String name, int memberCount, boolean joined,
                                  boolean disabled, boolean manageable) {
        public RoomSummaryDto(Long id, String roomKey, String name, int memberCount, boolean joined) {
            this(id, roomKey, name, memberCount, joined, false, false);
        }
    }
    public record CreateRoomRequest(@NotBlank @Size(max = 120) String name) { }
    public record ChatMessageDto(Long id, Long senderId, String senderName, String content, String messageType, LocalDateTime createdAt, Long conversationId) { }
    public record SendMessageRequest(@NotBlank @Size(max = 500) String content, String messageType) { }
    public record ConversationDto(Long id, Long peerId, String peerName) { }
    public record CreateConversationRequest(@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Positive Long userId) { }
    public record StudyUserDto(Long id, String nickname, String username) { }
}
