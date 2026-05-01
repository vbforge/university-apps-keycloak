package com.vbforge.student.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class StudentController {

    @GetMapping("/")
    public String root() {
        return "redirect:/home";
    }

    // Both STUDENT and PROFESSOR can see the home page
    @GetMapping("/home")
    @PreAuthorize("hasAuthority('STUDENT') or hasAuthority('PROFESSOR')")
    public ModelAndView home() {
        return new ModelAndView("home");
    }

    // Only PROFESSOR can manage students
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