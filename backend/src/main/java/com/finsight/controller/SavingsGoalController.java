package com.finsight.controller;

import com.finsight.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/savings-goals")
public class SavingsGoalController {
    private final JdbcTemplate jdbc;
    public SavingsGoalController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping List<Goal> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){return jdbc.query("SELECT id,name,target_amount,current_amount,target_date,currency FROM savings_goals WHERE user_id=? ORDER BY target_date NULLS LAST",(rs,row)->new Goal(rs.getObject("id",UUID.class),rs.getString("name"),rs.getBigDecimal("target_amount"),rs.getBigDecimal("current_amount"),rs.getObject("target_date",LocalDate.class),rs.getString("currency").trim()),CurrentUser.id(jwt));}
    @PostMapping Goal create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@Valid @RequestBody GoalRequest request){UUID id=UUID.randomUUID(),user=CurrentUser.id(jwt);jdbc.update("INSERT INTO savings_goals(id,user_id,name,target_amount,current_amount,target_date,currency) VALUES (?,?,?,?,?,?,?)",id,user,request.name().trim(),request.targetAmount(),request.currentAmount(),request.targetDate(),request.currency().toUpperCase());return get(user,id);}
    @PutMapping("/{id}") Goal update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody GoalRequest request){UUID user=CurrentUser.id(jwt);int rows=jdbc.update("UPDATE savings_goals SET name=?,target_amount=?,current_amount=?,target_date=?,currency=?,updated_at=now() WHERE user_id=? AND id=?",request.name().trim(),request.targetAmount(),request.currentAmount(),request.targetDate(),request.currency().toUpperCase(),user,id);if(rows==0)throw new IllegalArgumentException("Savings goal not found.");return get(user,id);}
    @DeleteMapping("/{id}") void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){if(jdbc.update("DELETE FROM savings_goals WHERE user_id=? AND id=?",CurrentUser.id(jwt),id)==0)throw new IllegalArgumentException("Savings goal not found.");}
    private Goal get(UUID user,UUID id){return jdbc.queryForObject("SELECT id,name,target_amount,current_amount,target_date,currency FROM savings_goals WHERE user_id=? AND id=?",(rs,row)->new Goal(rs.getObject("id",UUID.class),rs.getString("name"),rs.getBigDecimal("target_amount"),rs.getBigDecimal("current_amount"),rs.getObject("target_date",LocalDate.class),rs.getString("currency").trim()),user,id);}
    public record GoalRequest(@NotBlank @Size(max=120) String name,@NotNull @Positive BigDecimal targetAmount,@NotNull @PositiveOrZero BigDecimal currentAmount,LocalDate targetDate,@NotBlank @jakarta.validation.constraints.Pattern(regexp="[A-Za-z]{3}") String currency){}
    public record Goal(UUID id,String name,BigDecimal targetAmount,BigDecimal currentAmount,LocalDate targetDate,String currency){}
}
