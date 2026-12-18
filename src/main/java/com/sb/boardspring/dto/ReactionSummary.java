package com.sb.boardspring.dto;

import java.util.Map;

// counts: {"LIKE":3, "LOVE":0, ...} (다섯 종류 모두, 순서 고정) / mine: 내 반응 (없거나 로그인 안 했으면 null)
public record ReactionSummary(Map<String, Long> counts, long total, String mine) {
}
