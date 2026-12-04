package com.frauddetection.customer.controller;

import com.frauddetection.customer.dto.CustomerProfileResponse;
import com.frauddetection.customer.service.CustomerProfileService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer")
public class CustomerProfileController {

    private final CustomerProfileService customerProfileService;

    public CustomerProfileController(CustomerProfileService customerProfileService) {
        this.customerProfileService = customerProfileService;
    }

    @GetMapping("/profile")
    public CustomerProfileResponse profile() {
        return customerProfileService.getCurrentProfile();
    }
}
