package com.finsight.controller;

import com.finsight.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private final JdbcTemplate jdbc;
    public AccountController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    List<AccountView> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal) {
        return jdbc.query("""
            SELECT a.id,a.name,a.bank_name,a.account_type,a.currency,a.opening_balance,a.archived,
              a.opening_balance + COALESCE(SUM(CASE WHEN (a.account_type='CREDIT_CARD' AND t.direction='EXPENSE') OR (a.account_type<>'CREDIT_CARD' AND t.direction='INCOME') THEN t.amount ELSE -t.amount END),0) AS current_balance
            FROM accounts a LEFT JOIN transactions t ON t.user_id=a.user_id AND t.account_id=a.id
            WHERE a.user_id=? GROUP BY a.id ORDER BY a.archived,a.name
            """, (rs, row) -> new AccountView(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("bank_name"), rs.getString("account_type"), rs.getString("currency").trim(), rs.getBigDecimal("opening_balance"), rs.getBigDecimal("current_balance"), rs.getBoolean("archived")), CurrentUser.id(principal));
    }

    @PostMapping
    AccountView create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal, @Valid @RequestBody AccountRequest request) {
        UUID id = UUID.randomUUID(); UUID userId = CurrentUser.id(principal);
        jdbc.update("INSERT INTO accounts(id,user_id,name,bank_name,account_type,currency,opening_balance) VALUES (?,?,?,?,?,?,?)", id,userId,request.name().trim(),blankToNull(request.bankName()),request.accountType().toUpperCase(),request.currency().toUpperCase(),request.openingBalance());
        return get(userId,id);
    }

    @PutMapping("/{id}")
    AccountView update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal, @PathVariable UUID id, @Valid @RequestBody AccountRequest request) {
        UUID userId = CurrentUser.id(principal);
        int rows = jdbc.update("UPDATE accounts SET name=?,bank_name=?,account_type=?,currency=?,opening_balance=?,updated_at=now() WHERE id=? AND user_id=? AND archived=false", request.name().trim(),blankToNull(request.bankName()),request.accountType().toUpperCase(),request.currency().toUpperCase(),request.openingBalance(),id,userId);
        if (rows == 0) throw new IllegalArgumentException("Account not found.");
        return get(userId,id);
    }

    @PatchMapping("/{id}/restore")
    void restore(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        int rows = jdbc.update("UPDATE accounts SET archived=false,updated_at=now() WHERE id=? AND user_id=? AND archived=true",id,CurrentUser.id(principal));
        if (rows == 0) throw new IllegalArgumentException("Archived account not found.");
    }

    @DeleteMapping("/{id}")
    @org.springframework.transaction.annotation.Transactional
    void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        int rows = jdbc.update("DELETE FROM accounts WHERE id=? AND user_id=?",id,CurrentUser.id(principal));
        if (rows == 0) throw new IllegalArgumentException("Account not found.");
    }

    private AccountView get(UUID userId, UUID id) {
        return jdbc.queryForObject("""
            SELECT a.id,a.name,a.bank_name,a.account_type,a.currency,a.opening_balance,a.archived,
              a.opening_balance + COALESCE(SUM(CASE WHEN (a.account_type='CREDIT_CARD' AND t.direction='EXPENSE') OR (a.account_type<>'CREDIT_CARD' AND t.direction='INCOME') THEN t.amount ELSE -t.amount END),0) AS current_balance
            FROM accounts a LEFT JOIN transactions t ON t.user_id=a.user_id AND t.account_id=a.id
            WHERE a.user_id=? AND a.id=? GROUP BY a.id
            """, (rs,row) -> new AccountView(rs.getObject("id",UUID.class),rs.getString("name"),rs.getString("bank_name"),rs.getString("account_type"),rs.getString("currency").trim(),rs.getBigDecimal("opening_balance"),rs.getBigDecimal("current_balance"),rs.getBoolean("archived")),userId,id);
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    public record AccountRequest(@NotBlank @Size(max=120) String name, @Size(max=120) String bankName, @Pattern(regexp="SAVINGS|CURRENT|CREDIT_CARD|CASH|OTHER",flags=Pattern.Flag.CASE_INSENSITIVE) String accountType, @Pattern(regexp="[A-Za-z]{3}") String currency, BigDecimal openingBalance) {
        public AccountRequest {
            if (accountType == null || currency == null || openingBalance == null) throw new IllegalArgumentException("Account type, currency and opening balance are required.");
            if (openingBalance.precision() > 19 || openingBalance.scale() > 4) throw new IllegalArgumentException("Opening balance has too many decimal places.");
        }
    }
    public record AccountView(UUID id, String name, String bankName, String accountType, String currency, BigDecimal openingBalance, BigDecimal currentBalance, boolean archived) {}
}
