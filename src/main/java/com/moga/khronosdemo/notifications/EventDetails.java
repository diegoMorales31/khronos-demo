package com.moga.khronosdemo.notifications;

import com.moga.khronosdemo.entities.Event;

import java.time.LocalDateTime;

// zoneName is null for a global event, which takes place in every zone
public record EventDetails(String title, LocalDateTime dateTime, String zoneName, String description) {

    public static EventDetails of(Event event) {
        String zoneName = event.isGlobal() ? null : event.getZone().getName();
        return new EventDetails(event.getTitle(), event.getDateTime(), zoneName, event.getDescription());
    }
}
