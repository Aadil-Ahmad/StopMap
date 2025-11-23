package com.example.stopmap.network;

import com.example.stopmap.model.Stop;
import java.util.List;

public class ApiResponse {
    private String description;
    private String message;
    private String status;
    private List<Stop> stops;

    // getters & setters
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public List<Stop> getStops() { return stops; }
    public void setStops(List<Stop> stops) { this.stops = stops; }
}
