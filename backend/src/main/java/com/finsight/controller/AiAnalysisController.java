package com.finsight.controller;

import com.finsight.service.AiServiceClient;
import com.finsight.security.CurrentUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiAnalysisController {
    private final JdbcTemplate jdbc;private final AiServiceClient ai;
    public AiAnalysisController(JdbcTemplate jdbc,AiServiceClient ai){this.jdbc=jdbc;this.ai=ai;}
    @GetMapping("/anomalies") Map<String,Object> anomalies(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){var transactions=history(CurrentUser.id(jwt));return transactions.isEmpty()?Map.of("anomalies",List.of()):ai.anomalies(Map.of("transactions",transactions));}
    @GetMapping("/recurring-candidates") Map<String,Object> recurring(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){var transactions=history(CurrentUser.id(jwt));return transactions.isEmpty()?Map.of("candidates",List.of()):ai.recurring(Map.of("transactions",transactions));}
    @GetMapping("/forecast") Map<String,Object> forecast(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){
        UUID user=CurrentUser.id(jwt);List<Map<String,Object>> months=jdbc.query("SELECT date_trunc('month',transaction_date)::date AS transaction_month,SUM(amount) FILTER (WHERE direction='EXPENSE') AS expenses FROM transactions WHERE user_id=? AND transaction_date>=current_date-interval '12 months' GROUP BY 1 ORDER BY 1",(rs,row)->Map.of("month",rs.getObject("transaction_month",LocalDate.class),"expenses",rs.getBigDecimal("expenses")==null?BigDecimal.ZERO:rs.getBigDecimal("expenses")),user);
        List<Double> values=months.stream().map(item->((BigDecimal)item.get("expenses")).doubleValue()).toList();if(values.isEmpty())return Map.of("nextMonthExpenses",BigDecimal.ZERO,"confidence","LOW","method","Insufficient transaction history","isEstimate",true);Map<String,Object> request=Map.of("monthly_expenses",values,"category_history",Map.of());return ai.forecast(request);
    }
    private List<Map<String,Object>> history(UUID user){return jdbc.query("SELECT transaction_date,description,merchant,amount,direction,COALESCE(c.name,'Other') category FROM transactions t LEFT JOIN categories c ON c.id=t.category_id AND c.user_id=t.user_id WHERE t.user_id=? AND t.transaction_date>=current_date-interval '12 months' ORDER BY t.transaction_date",(rs,row)->Map.of("transaction_date",rs.getObject("transaction_date",LocalDate.class),"description",rs.getString("description"),"merchant",rs.getString("merchant")==null?"":rs.getString("merchant"),"amount",rs.getBigDecimal("amount"),"direction",rs.getString("direction"),"category",rs.getString("category")),user);}
}
