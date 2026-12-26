package com.classpilot.shared.analytics.application.dto;

public record PlatformAnalytics(
        long organizations,
        long institutions,
        long classes,
        long divisions,
        long students) {
}
