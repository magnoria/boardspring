package com.sb.boardspring.controller;

import com.sb.boardspring.entity.StudyNote;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectUpdateControllerTests {
    @Test
    void publishesOnlyTheMarkedSummarySection() {
        StudyNote note = new StudyNote("배포 기록", "개발 기록",
                "# 내부 작업\nDB 접속 정보는 비공개\n\n## 프로젝트 소개 요약\n자동 배포와 검증을 추가했습니다.\n\n## 내부 메모\n비공개 내용");
        assertThat(ProjectUpdateController.summary(note)).isEqualTo("자동 배포와 검증을 추가했습니다.");
        assertThat(ProjectUpdateController.summary(new StudyNote("비공개", "개발 기록", "내부 메모"))).isEmpty();
    }
}
