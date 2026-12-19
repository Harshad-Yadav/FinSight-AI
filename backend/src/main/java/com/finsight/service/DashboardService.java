package com.finsight.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private final JdbcTemplate jdbc;
    public DashboardService(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    @Transactional(readOnly=true)
    public Map<String,Object> dashboard(UUID userId, LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.withDayOfMonth(1) : from;
        if (start.isAfter(end) || start.isBefore(end.minusYears(5))) throw new IllegalArgumentException("Date range must be valid and no longer than five years.");
        BigDecimal income = sum(userId,start,end,"INCOME");
        BigDecimal expenses = sum(userId,start,end,"EXPENSE");
        BigDecimal savings = income.subtract(expenses);
        LocalDate previousEnd = start.minusDays(1);
        LocalDate previousStart = previousEnd.minusDays(java.time.temporal.ChronoUnit.DAYS.between(start,end));
        BigDecimal previousIncome = sum(userId,previousStart,previousEnd,"INCOME");
        BigDecimal previousExpenses = sum(userId,previousStart,previousEnd,"EXPENSE");
        BigDecimal totalBalance = jdbc.queryForObject("""
            SELECT COALESCE(SUM(CASE WHEN a.account_type='CREDIT_CARD' THEN -(a.opening_balance + COALESCE(x.card_delta,0)) ELSE a.opening_balance + COALESCE(x.asset_delta,0) END),0)
            FROM accounts a LEFT JOIN (
              SELECT account_id, user_id,
                SUM(CASE WHEN direction='INCOME' THEN amount ELSE -amount END) AS asset_delta,
                SUM(CASE WHEN direction='EXPENSE' THEN amount ELSE -amount END) AS card_delta
              FROM transactions GROUP BY account_id,user_id
            ) x ON x.account_id=a.id AND x.user_id=a.user_id
            WHERE a.user_id=? AND a.archived=false
            """, BigDecimal.class, userId);
        if (totalBalance == null) totalBalance=ZERO;
        int budgeted = jdbc.queryForObject("SELECT count(*) FROM budgets WHERE user_id=? AND period_start<=? AND period_end>=?", Integer.class,userId,end,start);
        BigDecimal budgetTotal = jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM budgets WHERE user_id=? AND period_start<=? AND period_end>=?",BigDecimal.class,userId,end,start);
        BigDecimal spentInBudgets = jdbc.queryForObject("""
            SELECT COALESCE(SUM(t.amount),0) FROM transactions t JOIN budgets b ON b.user_id=t.user_id AND b.category_id=t.category_id
            WHERE t.user_id=? AND t.direction='EXPENSE' AND t.transaction_date BETWEEN b.period_start AND b.period_end
              AND b.period_start<=? AND b.period_end>=? AND t.transaction_date BETWEEN ? AND ?
            """,BigDecimal.class,userId,end,start,start,end);
        if (budgetTotal == null) budgetTotal=ZERO; if (spentInBudgets == null) spentInBudgets=ZERO;
        List<Map<String,Object>> categories = categories(userId,start,end,expenses);
        List<Map<String,Object>> budgets = budgets(userId,start,end);
        List<Map<String,Object>> upcoming = upcoming(userId);
        List<Map<String,Object>> subscriptions = subscriptions(userId);
        List<Map<String,Object>> insights = insights(userId,start,end,previousStart,previousEnd,categories);
        Map<String,Object> score = healthScore(userId,income,expenses,budgetTotal,spentInBudgets);
        Map<String,Object> summary = new LinkedHashMap<>();
        summary.put("totalBalance",totalBalance); summary.put("monthlyIncome",income); summary.put("monthlyExpenses",expenses);
        summary.put("monthlySavings",savings); summary.put("savingsRate",percent(savings,income));
        summary.put("budgetUsage",percent(spentInBudgets,budgetTotal)); summary.put("budgetRemaining",budgetTotal.subtract(spentInBudgets));
        summary.put("currency", "INR"); summary.put("previousIncome",previousIncome); summary.put("previousExpenses",previousExpenses);
        Map<String,Object> dashboard = new LinkedHashMap<>();
        dashboard.put("from",start); dashboard.put("to",end); dashboard.put("summary",summary);
        dashboard.put("cashflow",cashflow(userId,6)); dashboard.put("categories",categories); dashboard.put("budgets",budgets);
        dashboard.put("upcomingPayments",upcoming);
        dashboard.put("subscriptions",Map.of("activeCount",subscriptions.size(),"monthlyCost",monthlySubscriptionCost(userId),"annualCost",monthlySubscriptionCost(userId).multiply(BigDecimal.valueOf(12)),"items",subscriptions));
        dashboard.put("insights",insights); dashboard.put("recentTransactions",recent(userId,8));
        dashboard.put("recommendations",recommendations(categories)); dashboard.put("healthScore",score); dashboard.put("forecast",forecast(userId));
        return dashboard;
    }

    private BigDecimal sum(UUID userId,LocalDate from,LocalDate to,String direction) {
        BigDecimal value=jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM transactions WHERE user_id=? AND direction=? AND transaction_date BETWEEN ? AND ?",BigDecimal.class,userId,direction,from,to);
        return value == null ? ZERO : value;
    }

    private List<Map<String,Object>> cashflow(UUID userId,int months) {
        List<Map<String,Object>> list=new ArrayList<>(); YearMonth current=YearMonth.now();
        for(int i=months-1;i>=0;i--){ YearMonth month=current.minusMonths(i); LocalDate first=month.atDay(1),last=month.atEndOfMonth();
            BigDecimal income=sum(userId,first,last,"INCOME"), expense=sum(userId,first,last,"EXPENSE");
            list.add(Map.of("month",month.getMonth().getDisplayName(TextStyle.SHORT,Locale.ENGLISH),"income",income,"expenses",expense,"savings",income.subtract(expense)));
        }
        return list;
    }

    private List<Map<String,Object>> categories(UUID userId,LocalDate from,LocalDate to,BigDecimal total) {
        return jdbc.query("""
            SELECT c.id,c.name,COALESCE(SUM(t.amount),0) amount,COUNT(t.id) transaction_count
            FROM categories c LEFT JOIN transactions t ON t.user_id=c.user_id AND t.category_id=c.id AND t.direction='EXPENSE' AND t.transaction_date BETWEEN ? AND ?
            WHERE c.user_id=? AND c.kind IN ('EXPENSE','BOTH') GROUP BY c.id,c.name ORDER BY amount DESC,c.name
            """,(rs,row)->{
                BigDecimal amount=rs.getBigDecimal("amount"); long count=rs.getLong("transaction_count");
                return Map.<String,Object>of("id",rs.getObject("id",UUID.class),"name",rs.getString("name"),"amount",amount,"count",count,"percent",percent(amount,total));
            },from,to,userId);
    }

    private List<Map<String,Object>> recent(UUID userId,int limit) {
        return jdbc.query("""
            SELECT t.id,t.description,t.merchant,t.transaction_date,t.amount,t.direction,t.currency,t.payment_method,c.name category,a.name account
            FROM transactions t LEFT JOIN categories c ON c.user_id=t.user_id AND c.id=t.category_id LEFT JOIN accounts a ON a.user_id=t.user_id AND a.id=t.account_id
            WHERE t.user_id=? ORDER BY t.transaction_date DESC,t.created_at DESC LIMIT ?
            """,(rs,row)->{
                Map<String,Object> item=new LinkedHashMap<>(); item.put("id",rs.getObject("id",UUID.class)); item.put("name",rs.getString("merchant") == null ? rs.getString("description") : rs.getString("merchant"));
                item.put("description",rs.getString("description")); item.put("category",rs.getString("category")); item.put("date",rs.getObject("transaction_date",LocalDate.class));
                item.put("amount",rs.getBigDecimal("amount")); item.put("direction",rs.getString("direction")); item.put("currency",rs.getString("currency").trim()); item.put("paymentMethod",rs.getString("payment_method")); item.put("account",rs.getString("account")); return item;
            },userId,limit);
    }

    private List<Map<String,Object>> budgets(UUID userId,LocalDate from,LocalDate to) {
        return jdbc.query("""
            SELECT b.id,b.name,b.amount,b.period_start,b.period_end,c.name category,
              COALESCE(SUM(t.amount) FILTER (WHERE t.direction='EXPENSE'),0) spent,b.alert_thresholds
            FROM budgets b JOIN categories c ON c.user_id=b.user_id AND c.id=b.category_id
              LEFT JOIN transactions t ON t.user_id=b.user_id AND t.category_id=b.category_id AND t.transaction_date BETWEEN b.period_start AND b.period_end
            WHERE b.user_id=? AND b.period_start<=? AND b.period_end>=? GROUP BY b.id,c.name ORDER BY c.name
            """,(rs,row)->{
                BigDecimal amount=rs.getBigDecimal("amount"),spent=rs.getBigDecimal("spent");
                Map<String,Object> item=new LinkedHashMap<>();item.put("id",rs.getObject("id",UUID.class));item.put("name",rs.getString("category"));item.put("category",rs.getString("category"));
                item.put("amount",amount);item.put("spent",spent);item.put("remaining",amount.subtract(spent));item.put("percent",percent(spent,amount));item.put("from",rs.getObject("period_start",LocalDate.class));item.put("to",rs.getObject("period_end",LocalDate.class));item.put("thresholds",rs.getArray("alert_thresholds").getArray());return item;
            },userId,to,from);
    }

    private List<Map<String,Object>> upcoming(UUID userId) {
        return jdbc.query("SELECT id,name,amount,currency,due_date,status FROM reminders WHERE user_id=? AND status='PENDING' AND due_date<=? ORDER BY due_date LIMIT 8",
            (rs,row)->{Map<String,Object> item=new LinkedHashMap<>();item.put("id",rs.getObject("id",UUID.class));item.put("name",rs.getString("name"));item.put("amount",rs.getBigDecimal("amount"));item.put("currency",rs.getString("currency").trim());item.put("dueDate",rs.getObject("due_date",LocalDate.class));item.put("status",rs.getString("status"));return item;},userId,LocalDate.now().plusDays(90));
    }

    private List<Map<String,Object>> subscriptions(UUID userId) {
        return jdbc.query("SELECT id,name,merchant,amount,currency,frequency,next_renewal,status FROM subscriptions WHERE user_id=? AND status='ACTIVE' ORDER BY next_renewal NULLS LAST LIMIT 10",
            (rs,row)->{Map<String,Object> item=new LinkedHashMap<>();item.put("id",rs.getObject("id",UUID.class));item.put("name",rs.getString("name"));item.put("merchant",rs.getString("merchant"));item.put("amount",rs.getBigDecimal("amount"));item.put("currency",rs.getString("currency").trim());item.put("frequency",rs.getString("frequency"));item.put("nextRenewal",rs.getObject("next_renewal",LocalDate.class));item.put("status",rs.getString("status"));return item;},userId);
    }

    private BigDecimal monthlySubscriptionCost(UUID userId) {
        BigDecimal amount=jdbc.queryForObject("SELECT COALESCE(SUM(CASE frequency WHEN 'WEEKLY' THEN amount*52/12 WHEN 'MONTHLY' THEN amount WHEN 'QUARTERLY' THEN amount/3 WHEN 'YEARLY' THEN amount/12 ELSE amount END),0) FROM subscriptions WHERE user_id=? AND status='ACTIVE'",BigDecimal.class,userId);
        return amount == null ? ZERO : amount.setScale(2,RoundingMode.HALF_UP);
    }

    private List<Map<String,Object>> insights(UUID userId,LocalDate from,LocalDate to,LocalDate prevFrom,LocalDate prevTo,List<Map<String,Object>> cats) {
        List<Map<String,Object>> result=new ArrayList<>();
        for(Map<String,Object> category:cats){
            BigDecimal current=(BigDecimal)category.get("amount"); String name=(String)category.get("name");
            BigDecimal prior=sumCategory(userId,name,prevFrom,prevTo);
            if(prior.compareTo(BigDecimal.ZERO)>0 && current.compareTo(prior.multiply(new BigDecimal("1.2")))>0){
                result.add(Map.of("type","CATEGORY_INCREASE","title",name+" spending increased","explanation",name+" spending is "+percent(current.subtract(prior),prior)+"% higher than the previous period.","category",name,"severity","MEDIUM","action","Review recent "+name.toLowerCase(Locale.ROOT)+" purchases."));
            }
        }
        BigDecimal unusuallyHigh=jdbc.queryForObject("SELECT COALESCE(MAX(t.amount),0) FROM transactions t WHERE t.user_id=? AND t.direction='EXPENSE' AND t.transaction_date BETWEEN ? AND ? AND t.amount > (SELECT COALESCE(AVG(amount)*3,0) FROM transactions WHERE user_id=? AND direction='EXPENSE' AND transaction_date BETWEEN ? AND ?)",BigDecimal.class,userId,from,to,userId,from,to);
        if(unusuallyHigh!=null && unusuallyHigh.compareTo(BigDecimal.ZERO)>0) result.add(Map.of("type","LARGE_TRANSACTION","title","An unusually large transaction","explanation","A transaction of ₹"+unusuallyHigh.setScale(0,RoundingMode.HALF_UP).toPlainString()+" is more than three times your average expense for this period.","category","Other","severity","HIGH","action","Check that this transaction is expected."));
        return result.stream().limit(6).toList();
    }

    private BigDecimal sumCategory(UUID userId,String category,LocalDate from,LocalDate to){
        BigDecimal result=jdbc.queryForObject("SELECT COALESCE(SUM(t.amount),0) FROM transactions t JOIN categories c ON c.user_id=t.user_id AND c.id=t.category_id WHERE t.user_id=? AND c.name=? AND t.direction='EXPENSE' AND t.transaction_date BETWEEN ? AND ?",BigDecimal.class,userId,category,from,to);
        return result==null?ZERO:result;
    }

    private List<Map<String,Object>> recommendations(List<Map<String,Object>> categories){
        return categories.stream().filter(item->((BigDecimal)item.get("amount")).compareTo(BigDecimal.ZERO)>0).limit(3).map(item->{
            BigDecimal amount=(BigDecimal)item.get("amount"); BigDecimal potential=amount.multiply(new BigDecimal("0.10")).setScale(2,RoundingMode.HALF_UP);
            return Map.<String,Object>of("category",item.get("name"),"recommendation","Try reducing "+String.valueOf(item.get("name")).toLowerCase(Locale.ROOT)+" spending by 10% this month.","reason","Based on ₹"+amount.setScale(0,RoundingMode.HALF_UP).toPlainString()+" recorded in this category for the selected period.","estimatedSavings",potential,"action","Set a modest spending target for this category.");
        }).toList();
    }

    private Map<String,Object> healthScore(UUID userId,BigDecimal income,BigDecimal expenses,BigDecimal budget,BigDecimal spent){
        int saving=(int)Math.max(0,Math.min(30,percent(income.subtract(expenses),income).intValue()*30/40));
        int budgetScore=budget.compareTo(ZERO)==0?12:(int)Math.max(0,Math.min(25,25-percent(spent,budget).intValue()/4));
        Integer positiveMonths=jdbc.queryForObject("SELECT count(*) FROM (SELECT date_trunc('month',transaction_date) AS transaction_month,SUM(CASE WHEN direction='INCOME' THEN amount ELSE -amount END) net FROM transactions WHERE user_id=? AND transaction_date>=current_date-interval '6 months' GROUP BY 1 HAVING SUM(CASE WHEN direction='INCOME' THEN amount ELSE -amount END)>0) x",Integer.class,userId);
        int consistency=(int)Math.round((positiveMonths==null?0:positiveMonths)/6.0*20);
        int obligations=jdbc.queryForObject("SELECT count(*) FROM reminders WHERE user_id=? AND status='PENDING' AND due_date<current_date",Integer.class,userId)>0?7:15;
        BigDecimal target=jdbc.queryForObject("SELECT COALESCE(SUM(target_amount),0) FROM savings_goals WHERE user_id=?",BigDecimal.class,userId);
        BigDecimal current=jdbc.queryForObject("SELECT COALESCE(SUM(current_amount),0) FROM savings_goals WHERE user_id=?",BigDecimal.class,userId);
        int emergency=target.compareTo(ZERO)==0?5:(int)Math.min(10,percent(current,target).intValue()/10);
        int score=Math.max(0,Math.min(100,saving+budgetScore+consistency+obligations+emergency));
        return Map.of("score",score,"category",score>=80?"GOOD":"BUILDING","breakdown",Map.of("savingsRate",saving,"budgetAdherence",budgetScore,"spendingConsistency",consistency,"paymentObligations",obligations,"savingsGoals",emergency),"disclaimer","An indicative application metric, not an official credit score.");
    }

    private Map<String,Object> forecast(UUID userId){
        List<Map<String,Object>> history=cashflow(userId,6); BigDecimal average=history.stream().map(item->(BigDecimal)item.get("expenses")).reduce(ZERO,BigDecimal::add).divide(BigDecimal.valueOf(Math.max(1,history.size())),2,RoundingMode.HALF_UP);
        return Map.of("nextMonthExpenses",average,"confidence","LOW","method","Six-month trailing average","isEstimate",true);
    }

    private static BigDecimal percent(BigDecimal amount,BigDecimal base){return base==null||base.compareTo(ZERO)==0?ZERO:amount.multiply(BigDecimal.valueOf(100)).divide(base,2,RoundingMode.HALF_UP);}
}
