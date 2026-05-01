package com.vbforge.professor.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class ProfessorController {

    // Spring redirects unauthenticated users to /oauth2/authorization/keycloak automatically.
    // This root mapping just ensures "/" also triggers that redirect gracefully.
    @GetMapping("/")
    public String root() {
        return "redirect:/home";
    }

    @GetMapping("/home")
    @PreAuthorize("hasAuthority('PROFESSOR')")
    public ModelAndView home() {
        return new ModelAndView("home");
    }

    @GetMapping("/manage-students")
    @PreAuthorize("hasAuthority('PROFESSOR')")
    public ModelAndView manageStudents() {
        return new ModelAndView("manage-students");
    }

    @GetMapping("/access-denied")
    public ModelAndView accessDenied() {
        return new ModelAndView("access-denied");
    }
}