package com.finsight.scheduler;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FinancialNotificationScheduler {
    private final JdbcTemplate jdbc;
    public FinancialNotificationScheduler(JdbcTemplate jdbc){this.jdbc=jdbc;}

    @Scheduled(fixedDelay=60000,initialDelay=10000)
    public void createUpcomingPaymentNotices(){
        jdbc.update("""
          INSERT INTO notifications(user_id,kind,title,body,payload)
          SELECT r.user_id,'UPCOMING_PAYMENT',
            CASE WHEN r.due_date=current_date THEN 'Payment due today' ELSE 'Payment due tomorrow' END,
            r.name||CASE WHEN r.due_date=current_date THEN ' is due today.' ELSE ' is due tomorrow.' END,
            jsonb_build_object('reminderId',r.id,'dueDate',r.due_date)
          FROM reminders r
          WHERE r.status='PENDING' AND r.due_date BETWEEN current_date AND current_date+1
            AND NOT EXISTS (SELECT 1 FROM notifications n WHERE n.user_id=r.user_id AND n.kind='UPCOMING_PAYMENT'
              AND n.payload->>'reminderId'=r.id::text AND n.payload->>'dueDate'=r.due_date::text AND n.created_at::date=current_date)
          """);
        jdbc.update("""
          INSERT INTO notifications(user_id,kind,title,body,payload)
          SELECT s.user_id,'SUBSCRIPTION_RENEWAL',
            CASE WHEN s.next_renewal=current_date THEN 'Subscription renews today' ELSE 'Subscription renews tomorrow' END,
            s.name||CASE WHEN s.next_renewal=current_date THEN ' renews today.' ELSE ' renews tomorrow.' END,
            jsonb_build_object('subscriptionId',s.id,'renewalDate',s.next_renewal)
          FROM subscriptions s
          WHERE s.status='ACTIVE' AND s.next_renewal BETWEEN current_date AND current_date+1
            AND NOT EXISTS (SELECT 1 FROM notifications n WHERE n.user_id=s.user_id AND n.kind='SUBSCRIPTION_RENEWAL'
              AND n.payload->>'subscriptionId'=s.id::text AND n.payload->>'renewalDate'=s.next_renewal::text AND n.created_at::date=current_date)
          """);
        jdbc.update("DELETE FROM uploaded_statements WHERE status='REVIEW' AND retention_expires_at<now()");
    }

    @Scheduled(cron="0 25 9 * * *",zone="Asia/Kolkata")
    public void createBudgetNotices(){
        jdbc.update("""
          INSERT INTO notifications(user_id,kind,title,body,payload)
          SELECT b.user_id,'BUDGET_WARNING','Budget threshold reached',b.name||' budget has reached '||t.threshold||'%.',jsonb_build_object('budgetId',b.id,'threshold',t.threshold,'periodStart',b.period_start)
          FROM budgets b CROSS JOIN LATERAL unnest(b.alert_thresholds) AS t(threshold)
          JOIN LATERAL (SELECT COALESCE(SUM(x.amount),0) total FROM transactions x WHERE x.user_id=b.user_id AND x.category_id=b.category_id AND x.direction='EXPENSE' AND x.transaction_date BETWEEN b.period_start AND LEAST(b.period_end,current_date)) spent ON true
          WHERE current_date BETWEEN b.period_start AND b.period_end AND b.amount>0 AND spent.total*100/b.amount>=t.threshold
            AND NOT EXISTS (SELECT 1 FROM notifications n WHERE n.user_id=b.user_id AND n.kind='BUDGET_WARNING' AND n.payload->>'budgetId'=b.id::text AND n.payload->>'threshold'=t.threshold::text AND n.payload->>'periodStart'=b.period_start::text)
          """);
    }
}
