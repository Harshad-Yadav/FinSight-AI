package com.finsight.controller;

import com.finsight.security.CurrentUser;
import com.finsight.service.AiServiceClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private final JdbcTemplate jdbc;
    private final AiServiceClient ai;
    public AssistantController(JdbcTemplate jdbc,AiServiceClient ai){this.jdbc=jdbc;this.ai=ai;}
    @PostMapping("/ask") Map<String,Object> ask(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Question request){UUID user=CurrentUser.id(jwt);LocalDate start=YearMonth.now().atDay(1),end=LocalDate.now();
        BigDecimal income=total(user,start,end,"INCOME"),expenses=total(user,start,end,"EXPENSE"),savings=income.subtract(expenses);
        BigDecimal rate=income.signum()==0?BigDecimal.ZERO:savings.multiply(BigDecimal.valueOf(100)).divide(income,2,java.math.RoundingMode.HALF_UP);
        List<Map<String,String>> top=jdbc.query("SELECT COALESCE(c.name,'Other') category,SUM(t.amount) total FROM transactions t LEFT JOIN categories c ON c.id=t.category_id AND c.user_id=t.user_id WHERE t.user_id=? AND t.direction='EXPENSE' AND t.transaction_date BETWEEN ? AND ? GROUP BY COALESCE(c.name,'Other') ORDER BY total DESC LIMIT 20",(rs,row)->Map.of("category",rs.getString("category"),"amount",rs.getBigDecimal("total").toPlainString()),user,start,end);
        int paymentCount=jdbc.queryForObject("SELECT count(*) FROM reminders WHERE user_id=? AND status='PENDING' AND due_date>=current_date",Integer.class,user);
        BigDecimal balance=accountBalance(user),monthlySubscriptionCost=monthlySubscriptionCost(user);
        List<Map<String,String>> budgets=activeBudgets(user);
        List<Map<String,String>> subscriptions=activeSubscriptions(user);
        List<Map<String,String>> goals=savingsGoals(user);
        List<Map<String,String>> upcoming=upcomingPayments(user);
        List<Map<String,String>> trend=monthlyTrend(user);
        Map<String,Object> context=new LinkedHashMap<>();
        context.put("period",YearMonth.now().toString());context.put("currency","INR");context.put("income",income);context.put("expenses",expenses);context.put("savings",savings);context.put("savings_rate",rate);
        context.put("top_categories",top);context.put("upcoming_payment_count",paymentCount);context.put("upcoming_payments",upcoming);context.put("total_balance",balance);
        context.put("budget_count",budgets.size());context.put("budgets",budgets);context.put("monthly_subscription_cost",monthlySubscriptionCost);context.put("annual_subscription_cost",monthlySubscriptionCost.multiply(BigDecimal.valueOf(12)));
        context.put("subscriptions",subscriptions);context.put("savings_goals",goals);context.put("monthly_trend",trend);
        Map<String,Object> data=Map.of("question",request.question(),"allow_external_processing",request.allowExternalProcessing(),"context",context);
        return ai.respond(data);
    }
    private BigDecimal total(UUID user,LocalDate from,LocalDate to,String direction){BigDecimal v=jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM transactions WHERE user_id=? AND transaction_date BETWEEN ? AND ? AND direction=?",BigDecimal.class,user,from,to,direction);return v==null?BigDecimal.ZERO:v;}
    private BigDecimal accountBalance(UUID user){BigDecimal value=jdbc.queryForObject("""
        SELECT COALESCE(SUM(CASE WHEN a.account_type='CREDIT_CARD' THEN -(a.opening_balance+COALESCE(x.card_delta,0)) ELSE a.opening_balance+COALESCE(x.asset_delta,0) END),0)
        FROM accounts a LEFT JOIN (
          SELECT account_id,user_id,SUM(CASE WHEN direction='INCOME' THEN amount ELSE -amount END) asset_delta,
            SUM(CASE WHEN direction='EXPENSE' THEN amount ELSE -amount END) card_delta
          FROM transactions GROUP BY account_id,user_id
        ) x ON x.account_id=a.id AND x.user_id=a.user_id WHERE a.user_id=? AND a.archived=false
        """,BigDecimal.class,user);return value==null?BigDecimal.ZERO:value;}
    private BigDecimal monthlySubscriptionCost(UUID user){BigDecimal value=jdbc.queryForObject("""
        SELECT COALESCE(SUM(CASE frequency WHEN 'MONTHLY' THEN amount WHEN 'WEEKLY' THEN amount*52/12 WHEN 'QUARTERLY' THEN amount/3 WHEN 'YEARLY' THEN amount/12 ELSE 0 END),0)
        FROM subscriptions WHERE user_id=? AND status='ACTIVE'
        """,BigDecimal.class,user);return value==null?BigDecimal.ZERO:value;}
    private List<Map<String,String>> activeBudgets(UUID user){return jdbc.query("""
        SELECT b.name,c.name category,b.amount,COALESCE(SUM(t.amount),0) spent,
          b.amount-COALESCE(SUM(t.amount),0) remaining,
          CASE WHEN b.amount=0 THEN 0 ELSE ROUND(100*COALESCE(SUM(t.amount),0)/b.amount,1) END percent
        FROM budgets b JOIN categories c ON c.user_id=b.user_id AND c.id=b.category_id
        LEFT JOIN transactions t ON t.user_id=b.user_id AND t.category_id=b.category_id AND t.direction='EXPENSE'
          AND t.transaction_date BETWEEN b.period_start AND LEAST(b.period_end,current_date)
        WHERE b.user_id=? AND b.period_start<=current_date AND b.period_end>=current_date
        GROUP BY b.id,c.name ORDER BY b.period_end LIMIT 12
        """,(rs,row)->Map.of("name",rs.getString("name"),"category",rs.getString("category"),"limit",rs.getBigDecimal("amount").toPlainString(),"spent",rs.getBigDecimal("spent").toPlainString(),"remaining",rs.getBigDecimal("remaining").toPlainString(),"percent",rs.getBigDecimal("percent").toPlainString()),user);}
    private List<Map<String,String>> activeSubscriptions(UUID user){return jdbc.query("SELECT name,amount,currency,frequency,COALESCE(next_renewal::text,'') next_renewal FROM subscriptions WHERE user_id=? AND status='ACTIVE' ORDER BY next_renewal NULLS LAST LIMIT 12",(rs,row)->Map.of("name",rs.getString("name"),"amount",rs.getBigDecimal("amount").toPlainString(),"currency",rs.getString("currency").trim(),"frequency",rs.getString("frequency"),"next_renewal",rs.getString("next_renewal")),user);}
    private List<Map<String,String>> savingsGoals(UUID user){return jdbc.query("SELECT name,target_amount,current_amount,target_date FROM savings_goals WHERE user_id=? ORDER BY target_date NULLS LAST LIMIT 12",(rs,row)->Map.of("name",rs.getString("name"),"target",rs.getBigDecimal("target_amount").toPlainString(),"saved",rs.getBigDecimal("current_amount").toPlainString(),"target_date",rs.getObject("target_date")==null?"":rs.getObject("target_date").toString()),user);}
    private List<Map<String,String>> upcomingPayments(UUID user){return jdbc.query("SELECT name,COALESCE(amount,0) amount,currency,due_date,status FROM reminders WHERE user_id=? AND status='PENDING' AND due_date>=current_date ORDER BY due_date LIMIT 12",(rs,row)->Map.of("name",rs.getString("name"),"amount",rs.getBigDecimal("amount").toPlainString(),"currency",rs.getString("currency").trim(),"due_date",rs.getObject("due_date",LocalDate.class).toString(),"status",rs.getString("status")),user);}
    private List<Map<String,String>> monthlyTrend(UUID user){return jdbc.query("""
        SELECT to_char(date_trunc('month',transaction_date),'YYYY-MM') AS month_key,
          COALESCE(SUM(amount) FILTER(WHERE direction='INCOME'),0) income,
          COALESCE(SUM(amount) FILTER(WHERE direction='EXPENSE'),0) expenses
        FROM transactions WHERE user_id=? AND transaction_date>=date_trunc('month',current_date)-interval '5 months'
          AND transaction_date<=current_date GROUP BY 1 ORDER BY 1
        """,(rs,row)->Map.of("month",rs.getString("month_key"),"income",rs.getBigDecimal("income").toPlainString(),"expenses",rs.getBigDecimal("expenses").toPlainString()),user);}
    public record Question(@NotBlank @Size(max=1000) String question,boolean allowExternalProcessing){}
}
