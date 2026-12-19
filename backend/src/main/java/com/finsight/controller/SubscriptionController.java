package com.finsight.controller;

import com.finsight.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {
    private final JdbcTemplate jdbc;
    public SubscriptionController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping List<Subscription> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){return jdbc.query("SELECT id,name,merchant,amount,currency,frequency,next_renewal,status,detection_confirmed FROM subscriptions WHERE user_id=? ORDER BY status,next_renewal NULLS LAST",this::map,CurrentUser.id(jwt));}
    @PostMapping Subscription create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@Valid @RequestBody SubscriptionRequest request){UUID id=UUID.randomUUID(),user=CurrentUser.id(jwt);jdbc.update("INSERT INTO subscriptions(id,user_id,name,merchant,amount,currency,frequency,next_renewal,status,detection_confirmed) VALUES (?,?,?,?,?,?,?,?,?,true)",id,user,request.name().trim(),blank(request.merchant()),request.amount(),request.currency().toUpperCase(),request.frequency().toUpperCase(),request.nextRenewal(),request.status()==null?"ACTIVE":request.status().toUpperCase());return get(user,id);}
    @PutMapping("/{id}") Subscription update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody SubscriptionRequest request){UUID user=CurrentUser.id(jwt);int rows=jdbc.update("UPDATE subscriptions SET name=?,merchant=?,amount=?,currency=?,frequency=?,next_renewal=?,status=?,updated_at=now() WHERE user_id=? AND id=?",request.name().trim(),blank(request.merchant()),request.amount(),request.currency().toUpperCase(),request.frequency().toUpperCase(),request.nextRenewal(),request.status()==null?"ACTIVE":request.status().toUpperCase(),user,id);if(rows==0)throw new IllegalArgumentException("Subscription not found.");return get(user,id);}
    @DeleteMapping("/{id}") void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){if(jdbc.update("DELETE FROM subscriptions WHERE user_id=? AND id=?",CurrentUser.id(jwt),id)==0)throw new IllegalArgumentException("Subscription not found.");}
    private Subscription get(UUID user,UUID id){return jdbc.queryForObject("SELECT id,name,merchant,amount,currency,frequency,next_renewal,status,detection_confirmed FROM subscriptions WHERE user_id=? AND id=?",this::map,user,id);}
    private Subscription map(java.sql.ResultSet rs,int row)throws java.sql.SQLException{return new Subscription(rs.getObject("id",UUID.class),rs.getString("name"),rs.getString("merchant"),rs.getBigDecimal("amount"),rs.getString("currency").trim(),rs.getString("frequency"),rs.getObject("next_renewal",LocalDate.class),rs.getString("status"),rs.getBoolean("detection_confirmed"));}
    private static String blank(String v){return v==null||v.isBlank()?null:v.trim();}
    public record SubscriptionRequest(@NotBlank @Size(max=160) String name,@Size(max=200) String merchant,@NotNull @Positive BigDecimal amount,@NotBlank @Pattern(regexp="[A-Za-z]{3}") String currency,@NotBlank @Pattern(regexp="WEEKLY|MONTHLY|QUARTERLY|YEARLY|OTHER",flags=Pattern.Flag.CASE_INSENSITIVE) String frequency,LocalDate nextRenewal,@Pattern(regexp="ACTIVE|PAUSED|CANCELLED",flags=Pattern.Flag.CASE_INSENSITIVE) String status){}
    public record Subscription(UUID id,String name,String merchant,BigDecimal amount,String currency,String frequency,LocalDate nextRenewal,String status,boolean detectionConfirmed){}
}
