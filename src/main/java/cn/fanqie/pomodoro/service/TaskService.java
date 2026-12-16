package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.ApiDtos.CreateTaskRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.ReorderTasksRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TaskDto;
import cn.fanqie.pomodoro.dto.ApiDtos.UpdateTaskRequest;
import cn.fanqie.pomodoro.entity.TaskEntity;
import cn.fanqie.pomodoro.entity.UserEntity;
import cn.fanqie.pomodoro.repository.TaskRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {
    private final TaskRepository tasks;
    private final Clock clock;
    private final AuthService auth;

    public TaskService(TaskRepository tasks, Clock clock, AuthService auth) {
        this.tasks = tasks;
        this.clock = clock;
        this.auth = auth;
    }

    @Transactional(readOnly = true)
    public List<TaskDto> list() {
        return tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId()).stream().map(this::toDto).toList();
    }

    @Transactional
    public TaskDto create(CreateTaskRequest request) {
        LocalDateTime now = now();
        TaskEntity entity = new TaskEntity();
        entity.setUser(currentUser());
        entity.setTitle(normalizeTitle(request.title()));
        entity.setEstimatedPomodoros(request.estimatedPomodoros());
        entity.setCompletedPomodoros(0);
        entity.setDone(false);
        List<TaskEntity> existing = tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId());
        entity.setActive(existing.isEmpty());
        entity.setSortOrder(existing.size());
        entity.setCourse(normalizeOptional(request.course()));
        entity.setTaskType(normalizeOptional(request.taskType()));
        entity.setPriority(request.priority());
        entity.setDueDate(request.dueDate());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toDto(tasks.save(entity));
    }

    @Transactional
    public TaskDto update(Long id, UpdateTaskRequest request) {
        TaskEntity entity = requireTask(id);
        if (request.title() != null) {
            entity.setTitle(normalizeTitle(request.title()));
        }
        if (request.estimatedPomodoros() != null) {
            entity.setEstimatedPomodoros(request.estimatedPomodoros());
        }
        if (request.completedPomodoros() != null) {
            entity.setCompletedPomodoros(request.completedPomodoros());
        }
        if (request.done() != null) {
            entity.setDone(request.done());
        }
        if (request.sortOrder() != null) {
            entity.setSortOrder(request.sortOrder());
        }
        if (request.course() != null) entity.setCourse(normalizeOptional(request.course()));
        if (request.taskType() != null) entity.setTaskType(normalizeOptional(request.taskType()));
        if (request.priority() != null) entity.setPriority(request.priority());
        if (request.dueDate() != null) entity.setDueDate(request.dueDate());
        if (Boolean.TRUE.equals(request.active())) {
            setActiveInternal(entity);
        } else if (Boolean.FALSE.equals(request.active())) {
            entity.setActive(false);
        }
        entity.touch(now());
        ensureOneActiveTask();
        return toDto(entity);
    }

    @Transactional
    public TaskDto setActive(Long id) {
        TaskEntity entity = requireTask(id);
        setActiveInternal(entity);
        entity.touch(now());
        return toDto(entity);
    }

    @Transactional
    public List<TaskDto> reorder(ReorderTasksRequest request) {
        List<TaskEntity> all = tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId());
        List<Long> ids = new ArrayList<>(request.taskIds());
        for (TaskEntity task : all) {
            int index = ids.indexOf(task.getId());
            if (index >= 0) {
                task.setSortOrder(index);
                task.touch(now());
            }
        }
        return tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId()).stream().map(this::toDto).toList();
    }

    @Transactional
    public void delete(Long id) {
        TaskEntity entity = requireTask(id);
        boolean wasActive = entity.isActive();
        tasks.delete(entity);
        if (wasActive) {
            ensureOneActiveTask();
        }
    }

    @Transactional
    public void incrementActiveCompletedPomodoros() {
        incrementPomodorosFor(currentUserId(), null);
    }

    /**
     * Credits one finished pomodoro to the task recorded on the timer session
     * (falling back to the active task). Works without a request context, so the
     * background sweeper can settle timers whose browser was closed.
     */
    @Transactional
    public void incrementPomodorosFor(Long userId, Long taskId) {
        TaskEntity task = taskId == null
                ? tasks.findByUserIdAndActiveTrue(userId).orElse(null)
                : tasks.findById(taskId).filter(candidate -> candidate.getUser().getId().equals(userId)).orElse(null);
        if (task == null) {
            return;
        }
        task.setCompletedPomodoros(task.getCompletedPomodoros() + 1);
        task.touch(now());
    }

    @Transactional(readOnly = true)
    public TaskEntity activeTaskOrNull() {
        return tasks.findByUserIdAndActiveTrue(currentUserId()).orElse(null);
    }

    @Transactional(readOnly = true)
    public int unfinishedCount() {
        return (int) tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId()).stream().filter(task -> !task.isDone()).count();
    }

    public TaskDto toDto(TaskEntity entity) {
        return new TaskDto(
                entity.getId(),
                entity.getTitle(),
                entity.getEstimatedPomodoros(),
                entity.getCompletedPomodoros(),
                entity.isDone(),
                entity.isActive(),
                entity.getSortOrder(),
                entity.getCourse(),
                entity.getTaskType(),
                entity.getPriority(),
                entity.getDueDate(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    TaskEntity requireTask(Long id) {
        Long userId = currentUserId();
        return tasks.findById(id)
                .filter(task -> task.getUser().getId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "任务不存在"));
    }

    private void setActiveInternal(TaskEntity active) {
        tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId()).forEach(task -> task.setActive(task.getId().equals(active.getId())));
    }

    private void ensureOneActiveTask() {
        if (tasks.findByUserIdAndActiveTrue(currentUserId()).isPresent()) {
            return;
        }
        tasks.findAllByUserIdOrderBySortOrderAscIdAsc(currentUserId()).stream().findFirst().ifPresent(task -> {
            task.setActive(true);
            task.touch(now());
        });
    }

    private String normalizeTitle(String title) {
        String value = title == null ? "" : title.trim();
        if (value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "任务名称不能为空");
        }
        return value;
    }

    private String normalizeOptional(String value) {
        if (value == null) return null;
        String normalized = value.trim();
        return normalized.isBlank() ? null : normalized;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private Long currentUserId() { return UserContext.requireUserId(); }
    private UserEntity currentUser() { return auth.require(currentUserId()); }
}
