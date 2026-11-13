package com.example.eduhub.common.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "지금"은 이 Clock에서만 얻는다 (테스트 가능성, D-01 계산 기준 Asia/Seoul). */
@Configuration
public class ClockConfig {

  /** 서비스 기준 시간대. 응답의 일시도 이 시간대로 변환해 내보낸다. */
  public static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

  @Bean
  public Clock clock() {
    return Clock.system(SERVICE_ZONE);
  }
}
