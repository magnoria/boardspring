package com.sb.boardspring.service;

import com.sb.boardspring.entity.NotificationType;
import com.sb.boardspring.repository.MeetupAttendanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

// 내일 일정에 참석하는 회원에게 하루 전 알림을 한 번만 남긴다.
// 한 시간마다 아직 못 받은 사람만 찾으므로, 서버가 잠시 꺼져 있었거나 늦게 참석을 눌러도 받는다
@Component
@RequiredArgsConstructor
public class MeetupReminderJob {
    private final MeetupAttendanceRepository attendances;
    private final NotificationService notifications;
    private final Clock clock;

    @Scheduled(cron = "0 5 * * * *")
    @Transactional
    public void remind() {
        LocalDate tomorrow = LocalDate.now(clock).plusDays(1);
        attendances.findWithoutReminder(tomorrow.atStartOfDay(), tomorrow.plusDays(1).atStartOfDay(),
                NotificationType.MEETUP_REMINDER).forEach(a -> notifications.meetupReminder(a.getMeetup(), a.getUser()));
    }
}
