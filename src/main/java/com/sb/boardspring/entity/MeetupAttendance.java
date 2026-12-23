package com.sb.boardspring.entity;

import jakarta.persistence.*;

// 참석·불참 — 한 사람은 일정 하나에 답 하나
@Entity
@Table(name = "meetup_attendances", uniqueConstraints =
        @UniqueConstraint(name = "uk_meetup_attendances_meetup_user", columnNames = {"meetup_id", "user_id"}))
public class MeetupAttendance {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meetup_id", nullable = false)
    private Meetup meetup;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private boolean going;

    protected MeetupAttendance() {}

    public MeetupAttendance(Meetup meetup, User user, boolean going) {
        this.meetup = meetup;
        this.user = user;
        this.going = going;
    }

    public void setGoing(boolean going) { this.going = going; }

    public User getUser() { return user; }
    public Meetup getMeetup() { return meetup; }
    public boolean isGoing() { return going; }
}
