package com.booknest.dto;

public record MemberReportRow(
    Long memberId,
    String memberName,
    int returnedCount,
    int lateCount,
    int totalFine) {}
