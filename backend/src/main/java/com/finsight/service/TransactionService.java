package com.finsight.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {
    private final JdbcTemplate jdbc;
    public TransactionService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public TransactionView create(UUID userId, TransactionInput input) {
        String direction = input.direction().toUpperCase();
        String fingerprint = fingerprint(userId, input.accountId(), input.transactionDate(), input.amount(), input.description(), input.reference());
        var matches = jdbc.queryForList("SELECT id FROM transactions WHERE user_id=? AND fingerprint=? AND duplicate_status<>'CONFIRMED'", userId, fingerprint);
        if (!matches.isEmpty()) throw new DuplicateTransactionException((UUID) matches.getFirst().get("id"));
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO transactions(id,user_id,account_id,category_id,transaction_date,description,merchant,amount,direction,currency,payment_method,reference,fingerprint)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
            """, id,userId,input.accountId(),input.categoryId(),input.transactionDate(),input.description().trim(),blankToNull(input.merchant()),input.amount(),direction,input.currency().toUpperCase(),blankToNull(input.paymentMethod()),blankToNull(input.reference()),fingerprint);
        return get(userId,id);
    }

    @Transactional
    public TransactionView update(UUID userId, UUID id, TransactionInput input) {
        String fingerprint = fingerprint(userId, input.accountId(), input.transactionDate(), input.amount(), input.description(), input.reference());
        var matches = jdbc.queryForList("SELECT id FROM transactions WHERE user_id=? AND fingerprint=? AND id<>? AND duplicate_status<>'CONFIRMED'", userId, fingerprint, id);
        if (!matches.isEmpty()) throw new DuplicateTransactionException((UUID) matches.getFirst().get("id"));
        int changed = jdbc.update("""
            UPDATE transactions SET account_id=?,category_id=?,transaction_date=?,description=?,merchant=?,amount=?,direction=?,currency=?,payment_method=?,reference=?,fingerprint=?,updated_at=now()
            WHERE user_id=? AND id=?
            """, input.accountId(),input.categoryId(),input.transactionDate(),input.description().trim(),blankToNull(input.merchant()),input.amount(),input.direction().toUpperCase(),input.currency().toUpperCase(),blankToNull(input.paymentMethod()),blankToNull(input.reference()),fingerprint,userId,id);
        if (changed == 0) throw new IllegalArgumentException("Transaction not found.");
        return get(userId,id);
    }

    public TransactionView get(UUID userId, UUID id) {
        return jdbc.queryForObject("""
            SELECT id,account_id,category_id,transaction_date,description,merchant,amount,direction,currency,payment_method,reference,duplicate_status,created_at
            FROM transactions WHERE user_id=? AND id=?
            """, (rs,row) -> new TransactionView(rs.getObject("id",UUID.class),rs.getObject("account_id",UUID.class),rs.getObject("category_id",UUID.class),rs.getObject("transaction_date",LocalDate.class),rs.getString("description"),rs.getString("merchant"),rs.getBigDecimal("amount"),rs.getString("direction"),rs.getString("currency").trim(),rs.getString("payment_method"),rs.getString("reference"),rs.getString("duplicate_status"),rs.getTimestamp("created_at").toInstant()),userId,id);
    }

    public static String fingerprint(UUID userId, UUID accountId, LocalDate date, BigDecimal amount, String description, String reference) {
        String canonical = String.join("|", userId.toString(), String.valueOf(accountId), date.toString(), amount.stripTrailingZeros().toPlainString(), normalize(description), normalize(reference));
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 is unavailable", e); }
    }

    private static String normalize(String text) { return text == null ? "" : text.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT); }
    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public record TransactionInput(UUID accountId, UUID categoryId, LocalDate transactionDate, String description, String merchant, BigDecimal amount, String direction, String currency, String paymentMethod, String reference) {}
    public record TransactionView(UUID id, UUID accountId, UUID categoryId, LocalDate transactionDate, String description, String merchant, BigDecimal amount, String direction, String currency, String paymentMethod, String reference, String duplicateStatus, java.time.Instant createdAt) {}

    public static class DuplicateTransactionException extends RuntimeException {
        private final UUID existingId;
        public DuplicateTransactionException(UUID existingId) { super("A transaction with the same details already exists."); this.existingId=existingId; }
        public UUID existingId() { return existingId; }
    }
}
