package com.fullstackavengers.shuttletracker.controller;

import com.fullstackavengers.shuttletracker.model.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class StudentViewController {

    @GetMapping({"/", "/student", "/student/"})
    public String studentPortal() {
        return "student";
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/redirect-by-role")
    public String redirectByRole(Authentication authentication) {
        if (authentication == null) {
            return "redirect:/login";
        }

        boolean isAdmin = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(Role.ROLE_ADMIN.name()::equals);
        if (isAdmin) {
            return "redirect:/admin";
        }

        boolean isDriver = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(Role.ROLE_DRIVER.name()::equals);
        if (isDriver) {
            return "redirect:/driver";
        }

        return "redirect:/";
    }
}
