package com.finsight.controller;

import com.finsight.security.CurrentUser;
import com.finsight.service.DashboardService;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final DashboardService dashboard;
    public DashboardController(DashboardService dashboard) { this.dashboard=dashboard; }
    @GetMapping Map<String,Object> get(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){return dashboard.dashboard(CurrentUser.id(principal),from,to);}
}
