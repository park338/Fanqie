package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.StudyDtos.ChatMessageDto;
import java.util.List;

public record ChatMessagePublished(Long roomId, List<Long> recipients, ChatMessageDto message) { }
