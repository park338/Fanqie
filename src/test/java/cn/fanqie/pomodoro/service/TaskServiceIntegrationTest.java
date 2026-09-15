package cn.fanqie.pomodoro.service;

import cn.fanqie.pomodoro.dto.ApiDtos.CreateTaskRequest;
import cn.fanqie.pomodoro.dto.ApiDtos.TaskDto;
import cn.fanqie.pomodoro.dto.ApiDtos.UpdateTaskRequest;
import java.time.LocalDate;
import cn.fanqie.pomodoro.repository.AgentConversationRepository;
import cn.fanqie.pomodoro.repository.AgentPlanDraftRepository;
import cn.fanqie.pomodoro.repository.InterruptionRepository;
import cn.fanqie.pomodoro.repository.ScheduleItemRepository;
import cn.fanqie.pomodoro.repository.TaskRepository;
import cn.fanqie.pomodoro.repository.TimerSessionRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import cn.fanqie.pomodoro.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class TaskServiceIntegrationTest extends AuthenticatedIntegrationTest {
    @Autowired
    TaskService taskService;

    @Autowired
    TaskRepository tasks;

    @Autowired
    TimerSessionRepository timerSessions;

    @Autowired
    ScheduleItemRepository scheduleItems;

    @Autowired
    InterruptionRepository interruptions;

    @Autowired
    AgentConversationRepository conversations;

    @Autowired
    AgentPlanDraftRepository planDrafts;

    @BeforeEach
    void clean() {
        interruptions.deleteAll();
        scheduleItems.deleteAll();
        timerSessions.deleteAll();
        planDrafts.deleteAll();
        conversations.deleteAll();
        tasks.deleteAll();
    }

    @Autowired AuthService auth;

    @Autowired UserRepository users;

    @Test
    void createsFirstTaskAsActiveAndCanSwitchActiveTask() {
        TaskDto first = taskService.create(new CreateTaskRequest("写需求文档", 2, "软件工程", "作业", 2, LocalDate.of(2026, 6, 10)));
        TaskDto second = taskService.create(new CreateTaskRequest("实现接口", 4, "软件工程", "项目", 1, LocalDate.of(2026, 6, 12)));

        assertThat(first.active()).isTrue();
        assertThat(second.active()).isFalse();

        taskService.update(second.id(), new UpdateTaskRequest(null, null, null, null, true, null));
        List<TaskDto> all = taskService.list();

        assertThat(all).hasSize(2);
        assertThat(all).filteredOn(TaskDto::active).singleElement()
                .extracting(TaskDto::title)
                .isEqualTo("实现接口");
    }

    @Test
    void createsTaskWithStudentPlanningMetadata() {
        TaskDto task = taskService.create(new CreateTaskRequest(
                "复习数据库",
                3,
                "数据库原理",
                "复习",
                1,
                LocalDate.of(2026, 6, 8)
        ));

        assertThat(task.course()).isEqualTo("数据库原理");
        assertThat(task.taskType()).isEqualTo("复习");
        assertThat(task.priority()).isEqualTo(1);
        assertThat(task.dueDate()).isEqualTo(LocalDate.of(2026, 6, 8));
    }
}
