package com.finsight.controller;

import com.finsight.security.CurrentUser;
import com.finsight.service.TransactionService;
import com.finsight.service.TransactionService.TransactionInput;
import com.finsight.service.TransactionService.TransactionView;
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
@RequestMapping("/api/transactions")
public class TransactionController {
    private final JdbcTemplate jdbc;
    private final TransactionService service;
    public TransactionController(JdbcTemplate jdbc, TransactionService service) { this.jdbc=jdbc; this.service=service; }

    @GetMapping
    List<TransactionView> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,
        @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
        @RequestParam(required=false) UUID accountId, @RequestParam(required=false) UUID categoryId,
        @RequestParam(required=false) String direction, @RequestParam(required=false) String q,
        @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="50") int size) {
        if (page < 0 || size < 1 || size > 200) throw new IllegalArgumentException("Page or size is out of range.");
        UUID userId=CurrentUser.id(principal);
        String normalizedDirection = direction == null ? null : direction.toUpperCase();
        if (normalizedDirection != null && !List.of("INCOME","EXPENSE").contains(normalizedDirection)) throw new IllegalArgumentException("Direction must be INCOME or EXPENSE.");
        String query = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(java.util.Locale.ROOT) + "%";
        return jdbc.query("""
            SELECT id,account_id,category_id,transaction_date,description,merchant,amount,direction,currency,payment_method,reference,duplicate_status,created_at
            FROM transactions WHERE user_id=? AND (CAST(? AS date) IS NULL OR transaction_date>=?) AND (CAST(? AS date) IS NULL OR transaction_date<=?)
              AND (CAST(? AS uuid) IS NULL OR account_id=?) AND (CAST(? AS uuid) IS NULL OR category_id=?) AND (CAST(? AS text) IS NULL OR direction=?)
              AND (CAST(? AS text) IS NULL OR lower(description) LIKE ? OR lower(COALESCE(merchant,'')) LIKE ?)
            ORDER BY transaction_date DESC,created_at DESC LIMIT ? OFFSET ?
            """, (rs,row) -> new TransactionView(rs.getObject("id",UUID.class),rs.getObject("account_id",UUID.class),rs.getObject("category_id",UUID.class),rs.getObject("transaction_date",LocalDate.class),rs.getString("description"),rs.getString("merchant"),rs.getBigDecimal("amount"),rs.getString("direction"),rs.getString("currency").trim(),rs.getString("payment_method"),rs.getString("reference"),rs.getString("duplicate_status"),rs.getTimestamp("created_at").toInstant()),
            userId,from,from,to,to,accountId,accountId,categoryId,categoryId,normalizedDirection,normalizedDirection,query,query,query,size,page*size);
    }

    @PostMapping
    TransactionView create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal, @Valid @RequestBody TransactionRequest request) {
        return service.create(CurrentUser.id(principal), request.toInput());
    }

    @GetMapping("/{id}")
    TransactionView get(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@PathVariable UUID id) { return service.get(CurrentUser.id(principal),id); }

    @PutMapping("/{id}")
    TransactionView update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@PathVariable UUID id,@Valid @RequestBody TransactionRequest request) { return service.update(CurrentUser.id(principal),id,request.toInput()); }

    @DeleteMapping("/{id}")
    void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal,@PathVariable UUID id) {
        int changed=jdbc.update("DELETE FROM transactions WHERE user_id=? AND id=?",CurrentUser.id(principal),id);
        if (changed==0) throw new IllegalArgumentException("Transaction not found.");
    }

    public record TransactionRequest(UUID accountId,UUID categoryId,@NotNull LocalDate transactionDate,@NotBlank @Size(max=500) String description,@Size(max=200) String merchant,
      @NotNull @Positive BigDecimal amount,@NotBlank @Pattern(regexp="INCOME|EXPENSE",flags=Pattern.Flag.CASE_INSENSITIVE) String direction,
      @NotBlank @Pattern(regexp="[A-Za-z]{3}") String currency,@Size(max=40) String paymentMethod,@Size(max=160) String reference) {
        TransactionInput toInput(){ if(amount.precision()>19 || amount.scale()>4) throw new IllegalArgumentException("Amount has too many decimal places."); return new TransactionInput(accountId,categoryId,transactionDate,description,merchant,amount,direction,currency,paymentMethod,reference); }
    }
}
