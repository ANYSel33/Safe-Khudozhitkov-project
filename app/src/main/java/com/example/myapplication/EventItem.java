package com.example.myapplication;

public class EventItem {
    private String event;
    private String time;
    private String date;

    public EventItem(String event, String time, String date) {
        this.event = event;
        this.time = time;
        this.date = date;
    }

    public String getEvent() {
        return event;
    }

    public String getTime() {
        return time;
    }

    public String getDate() {
        return date;
    }
}