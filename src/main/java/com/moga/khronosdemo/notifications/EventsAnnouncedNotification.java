package com.moga.khronosdemo.notifications;

import java.util.List;

// Global events set in one request, told to one worker of the establishment whether or not they are on them,
// so each worker gets a single notification listing them all
public record EventsAnnouncedNotification(Recipient recipient, List<EventDetails> events) {

    public EventsAnnouncedNotification {
        // The push is built on another thread after commit; keep a copy the caller can't change
        events = List.copyOf(events);
    }
}
