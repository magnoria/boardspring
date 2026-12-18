package com.sb.boardspring.entity;

// 게시글 반응 종류. DB 에는 이름(LIKE 등)으로 저장, 화면이 이모지로 바꿔 보여 줌
public enum ReactionType {
    LIKE, LOVE, LAUGH, WOW, SAD
}
