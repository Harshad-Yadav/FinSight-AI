package com.finsight.controller;

import com.finsight.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reminders")
public class ReminderController {
    private final JdbcTemplate jdbc;
    public ReminderController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping List<Reminder> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@RequestParam(required=false) String status){
        String safe=status==null?null:status.toUpperCase();if(safe!=null&&!List.of("PENDING","PAID","CANCELLED").contains(safe))throw new IllegalArgumentException("Status is invalid.");
        return jdbc.query("SELECT id,name,amount,currency,due_date,status,subscription_id FROM reminders WHERE user_id=? AND (CAST(? AS text) IS NULL OR status=?) ORDER BY due_date",(rs,row)->new Reminder(rs.getObject("id",UUID.class),rs.getString("name"),rs.getBigDecimal("amount"),rs.getString("currency").trim(),rs.getObject("due_date",LocalDate.class),rs.getString("status"),rs.getObject("subscription_id",UUID.class)),CurrentUser.id(jwt),safe,safe);}
    @PostMapping Reminder create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ReminderRequest request){UUID id=UUID.randomUUID(),user=CurrentUser.id(jwt);jdbc.update("INSERT INTO reminders(id,user_id,subscription_id,name,amount,currency,due_date) VALUES (?,?,?,?,?,?,?)",id,user,request.subscriptionId(),request.name().trim(),request.amount(),request.currency().toUpperCase(),request.dueDate());return get(user,id);}
    @PutMapping("/{id}") Reminder update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody ReminderRequest request){UUID user=CurrentUser.id(jwt);int rows=jdbc.update("UPDATE reminders SET subscription_id=?,name=?,amount=?,currency=?,due_date=?,updated_at=now() WHERE user_id=? AND id=? AND status='PENDING'",request.subscriptionId(),request.name().trim(),request.amount(),request.currency().toUpperCase(),request.dueDate(),user,id);if(rows==0)throw new IllegalArgumentException("Pending reminder not found.");return get(user,id);}
    @PatchMapping("/{id}/paid") Reminder paid(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){UUID user=CurrentUser.id(jwt);if(jdbc.update("UPDATE reminders SET status='PAID',updated_at=now() WHERE user_id=? AND id=? AND status='PENDING'",user,id)==0)throw new IllegalArgumentException("Pending reminder not found.");return get(user,id);}
    @DeleteMapping("/{id}") void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){if(jdbc.update("DELETE FROM reminders WHERE user_id=? AND id=?",CurrentUser.id(jwt),id)==0)throw new IllegalArgumentException("Reminder not found.");}
    private Reminder get(UUID user,UUID id){return jdbc.queryForObject("SELECT id,name,amount,currency,due_date,status,subscription_id FROM reminders WHERE user_id=? AND id=?",(rs,row)->new Reminder(rs.getObject("id",UUID.class),rs.getString("name"),rs.getBigDecimal("amount"),rs.getString("currency").trim(),rs.getObject("due_date",LocalDate.class),rs.getString("status"),rs.getObject("subscription_id",UUID.class)),user,id);}
    public record ReminderRequest(UUID subscriptionId,@NotBlank @Size(max=160) String name,BigDecimal amount,@NotBlank @Pattern(regexp="[A-Za-z]{3}") String currency,@NotNull LocalDate dueDate){}
    public record Reminder(UUID id,String name,BigDecimal amount,String currency,LocalDate dueDate,String status,UUID subscriptionId){}
}
