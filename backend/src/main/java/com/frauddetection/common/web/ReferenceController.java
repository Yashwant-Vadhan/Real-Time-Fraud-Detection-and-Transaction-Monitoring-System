package com.frauddetection.common.web;

import com.frauddetection.common.config.LocationsProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reference")
public class ReferenceController {

    private final LocationsProperties locationsProperties;

    public ReferenceController(LocationsProperties locationsProperties) {
        this.locationsProperties = locationsProperties;
    }

    @GetMapping("/locations")
    public LocationsResponse getAllowedLocations() {
        return new LocationsResponse(locationsProperties.getAllowed());
    }

    public record LocationsResponse(List<String> locations) {
    }
}
