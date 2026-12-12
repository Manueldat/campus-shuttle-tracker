package com.fullstackavengers.shuttletracker.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class OpsViewController {

    @GetMapping({"/driver", "/driver/"})
    public String driverConsole(Authentication authentication, Model model) {
        if (authentication != null) {
            model.addAttribute("currentUsername", authentication.getName());
        }
        return "driver";
    }

    @GetMapping({"/admin", "/admin/"})
    public String adminDashboard(Authentication authentication, Model model) {
        if (authentication != null) {
            model.addAttribute("currentUsername", authentication.getName());
        }
        return "admin";
    }
}
