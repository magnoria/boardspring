package com.sb.boardspring.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// @Scheduled 작업(오래된 분할 업로드·받기 주소 청소)을 켜 줌
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
