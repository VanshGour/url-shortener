package com.urlshortener.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Web controller routing the root path {@code /} to the SpeedLink static UI dashboard.
 */
@Controller
public class DashboardController {

    @GetMapping("/")
    public String index() {
        return "forward:/index.html";
    }
}
