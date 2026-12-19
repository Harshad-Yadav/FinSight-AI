package com.finsight.controller;

import com.finsight.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/budgets")
public class BudgetController {
    private final JdbcTemplate jdbc;
    public BudgetController(JdbcTemplate jdbc){this.jdbc=jdbc;}

    @GetMapping List<BudgetView> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal){return jdbc.query("""
        SELECT b.id,b.name,b.category_id,c.name category,b.amount,b.period_start,b.period_end,b.alert_thresholds,
          COALESCE(SUM(t.amount) FILTER (WHERE t.direction='EXPENSE'),0) spent
        FROM budgets b JOIN categories c ON c.id=b.category_id AND c.user_id=b.user_id
        LEFT JOIN transactions t ON t.user_id=b.user_id AND t.category_id=b.category_id AND t.transaction_date BETWEEN b.period_start AND b.period_end
        WHERE b.user_id=? GROUP BY b.id,c.name ORDER BY b.period_start DESC,c.name
        """,this::map,CurrentUser.id(principal));}

    @PostMapping BudgetView create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@Valid @RequestBody BudgetRequest request){UUID user=CurrentUser.id(principal),id=UUID.randomUUID();
        validatePeriod(request.periodStart(),request.periodEnd());jdbc.update("INSERT INTO budgets(id,user_id,category_id,name,amount,period_start,period_end,alert_thresholds) VALUES (?,?,?,?,?,?,?,?::smallint[])",id,user,request.categoryId(),request.name().trim(),request.amount(),request.periodStart(),request.periodEnd(),thresholds(request.alertThresholds()));return get(user,id);}

    @PutMapping("/{id}") BudgetView update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@PathVariable UUID id,@Valid @RequestBody BudgetRequest request){UUID user=CurrentUser.id(principal);validatePeriod(request.periodStart(),request.periodEnd());
        int updated=jdbc.update("UPDATE budgets SET category_id=?,name=?,amount=?,period_start=?,period_end=?,alert_thresholds=?::smallint[],updated_at=now() WHERE user_id=? AND id=?",request.categoryId(),request.name().trim(),request.amount(),request.periodStart(),request.periodEnd(),thresholds(request.alertThresholds()),user,id);if(updated==0)throw new IllegalArgumentException("Budget not found.");return get(user,id);}

    @DeleteMapping("/{id}") void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@PathVariable UUID id){int removed=jdbc.update("DELETE FROM budgets WHERE user_id=? AND id=?",CurrentUser.id(principal),id);if(removed==0)throw new IllegalArgumentException("Budget not found.");}

    private BudgetView get(UUID user,UUID id){return jdbc.queryForObject("""
      SELECT b.id,b.name,b.category_id,c.name category,b.amount,b.period_start,b.period_end,b.alert_thresholds,COALESCE(SUM(t.amount) FILTER (WHERE t.direction='EXPENSE'),0) spent
      FROM budgets b JOIN categories c ON c.id=b.category_id AND c.user_id=b.user_id LEFT JOIN transactions t ON t.user_id=b.user_id AND t.category_id=b.category_id AND t.transaction_date BETWEEN b.period_start AND b.period_end
      WHERE b.user_id=? AND b.id=? GROUP BY b.id,c.name
      """,this::map,user,id);}
    private BudgetView map(java.sql.ResultSet rs,int row)throws java.sql.SQLException{BigDecimal spent=rs.getBigDecimal("spent"),amount=rs.getBigDecimal("amount");Object[] raw=(Object[])rs.getArray("alert_thresholds").getArray();Integer[] thresholds=java.util.Arrays.stream(raw).map(v->((Number)v).intValue()).toArray(Integer[]::new);return new BudgetView(rs.getObject("id",UUID.class),rs.getObject("category_id",UUID.class),rs.getString("name"),rs.getString("category"),amount,spent,amount.subtract(spent),amount.signum()==0?BigDecimal.ZERO:spent.multiply(BigDecimal.valueOf(100)).divide(amount,2,java.math.RoundingMode.HALF_UP),rs.getObject("period_start",LocalDate.class),rs.getObject("period_end",LocalDate.class),thresholds);}
    private static void validatePeriod(LocalDate start,LocalDate end){if(start.isAfter(end)||java.time.temporal.ChronoUnit.DAYS.between(start,end)>370)throw new IllegalArgumentException("Budget period must be between one and 371 days.");}
    private static String thresholds(List<Integer> values){List<Integer> sorted=values==null||values.isEmpty()?List.of(75,90,100):values.stream().distinct().sorted().toList();if(sorted.stream().anyMatch(v->v==null||v<1||v>100))throw new IllegalArgumentException("Budget alert thresholds must be between 1 and 100.");return "{"+String.join(",",sorted.stream().map(String::valueOf).toList())+"}";}
    public record BudgetRequest(@NotNull UUID categoryId,@NotBlank @Size(max=120) String name,@NotNull @Positive BigDecimal amount,@NotNull LocalDate periodStart,@NotNull LocalDate periodEnd,List<Integer> alertThresholds){public BudgetRequest{if(amount!=null&&(amount.precision()>19||amount.scale()>4))throw new IllegalArgumentException("Budget amount has too many decimal places.");}}
    public record BudgetView(UUID id,UUID categoryId,String name,String category,BigDecimal amount,BigDecimal spent,BigDecimal remaining,BigDecimal percent,LocalDate periodStart,LocalDate periodEnd,Integer[] alertThresholds){}
}
