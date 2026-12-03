package com.example.eduhub.course.service;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 과정 목록 설정({@link CourseListProperties})을 등록한다. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CourseListProperties.class)
class CourseListConfig {}
