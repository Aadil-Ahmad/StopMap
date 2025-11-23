package com.example.stopmap.model;

public class Stop {
    private String id;
    private double lat;
    private double lng;
    private String name;
    private String next_stop;
    private String type;

    public Stop() {}

    public Stop(String id, double lat, double lng, String name, String next_stop, String type) {
        this.id = id;
        this.lat = lat;
        this.lng = lng;
        this.name = name;
        this.next_stop = next_stop;
        this.type = type;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public double getLat() {
        return lat;
    }

    public void setLat(double lat) {
        this.lat = lat;
    }

    public double getLng() {
        return lng;
    }

    public void setLng(double lng) {
        this.lng = lng;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNext_stop() {
        return next_stop;
    }

    public void setNext_stop(String next_stop) {
        this.next_stop = next_stop;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }
}
