package com.finsight.controller;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.finsight.security.CurrentUser;
import com.finsight.service.AiServiceClient;
import com.finsight.service.TransactionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/statements")
public class StatementController {
    private final JdbcTemplate jdbc;
    private final AiServiceClient ai;
    private final ObjectMapper mapper;
    private final TransactionService transactions;
    public StatementController(JdbcTemplate jdbc,AiServiceClient ai,ObjectMapper mapper,TransactionService transactions){this.jdbc=jdbc;this.ai=ai;this.mapper=mapper;this.transactions=transactions;}

    @GetMapping List<StatementSummary> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){return jdbc.query("SELECT id,account_id,original_filename,file_type,status,failure_reason,uploaded_at,processed_at FROM uploaded_statements WHERE user_id=? ORDER BY uploaded_at DESC",this::summary,CurrentUser.id(jwt));}

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
        if(jdbc.update("DELETE FROM uploaded_statements WHERE user_id=? AND id=?",CurrentUser.id(jwt),id)==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Statement upload not found.");
    }

    @PostMapping(consumes="multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    StatementReview analyze(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@RequestPart("file") MultipartFile file,
        @RequestParam(required=false) UUID accountId,@RequestParam(required=false) String password,HttpServletRequest request){
        UUID user=CurrentUser.id(jwt);
        if(file.isEmpty()||file.getSize()>10L*1024*1024)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Statement must be between 1 byte and 10 MB.");
        String filename=java.nio.file.Paths.get(file.getOriginalFilename()==null?"statement":file.getOriginalFilename()).getFileName().toString();
        String lower=filename.toLowerCase(java.util.Locale.ROOT);if(!lower.endsWith(".pdf")&&!lower.endsWith(".csv"))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"Only PDF and CSV files are accepted.");
        if(accountId!=null&&jdbc.queryForObject("SELECT count(*) FROM accounts WHERE user_id=? AND id=? AND archived=false",Integer.class,user,accountId)==0)throw new IllegalArgumentException("Account not found.");
        byte[] bytes;try{bytes=file.getBytes();}catch(java.io.IOException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Statement could not be read.");}
        String sha=sha256(bytes);String type=lower.endsWith(".pdf")?"PDF":"CSV";UUID id=UUID.randomUUID();
        try{jdbc.update("INSERT INTO uploaded_statements(id,user_id,account_id,original_filename,file_type,content_sha256,status,retention_expires_at) VALUES (?,?,?,?,?,?,'PROCESSING',now()+interval '24 hours')",id,user,accountId,filename,type,sha);}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"This statement was already uploaded.");}
        try{
            Map<String,Object> response=ai.parseStatement(bytes,filename,password);
            String data=mapper.writeValueAsString(response.getOrDefault("transactions",List.of()));
            jdbc.update("UPDATE uploaded_statements SET extracted_data=?::jsonb,status='REVIEW',processed_at=now(),retention_expires_at=now()+interval '24 hours' WHERE user_id=? AND id=?",data,user,id);
            List<Map<String,Object>> rows=mapper.convertValue(response.getOrDefault("transactions",List.of()),new TypeReference<>(){});
            List<ReviewRow> review=review(user,accountId,rows);
            return new StatementReview(id,filename,"REVIEW",review,review.size(),"Review each row and resolve possible duplicates before importing. The raw file is not retained.");
        }catch(Exception e){jdbc.update("UPDATE uploaded_statements SET status='FAILED',failure_reason=?,processed_at=now(),extracted_data='[]'::jsonb WHERE user_id=? AND id=?",safeMessage(e),user,id);throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Statement processing failed. You can retry the upload.");}
    }

    @GetMapping("/{id}") StatementReview get(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
        UUID user=CurrentUser.id(jwt);var head=jdbc.query("SELECT original_filename,extracted_data,status FROM uploaded_statements WHERE user_id=? AND id=?",(rs,r)->new StatementHead(null,mapper.readValue(rs.getString("extracted_data"),new TypeReference<List<Map<String,Object>>>(){}),rs.getString("status"),rs.getString("original_filename")),user,id).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Statement not found."));
        if(!"REVIEW".equals(head.status()))throw new ResponseStatusException(HttpStatus.CONFLICT,"This statement is no longer available for review.");
        String filename=head.filename();List<Map<String,Object>> rows=head.rows();
        List<ReviewRow> review=review(user,null,rows);return new StatementReview(id,filename,"REVIEW",review,review.size(),"Review each row and resolve possible duplicates before importing.");
    }

    @PostMapping("/{id}/approve") @Transactional
    ImportResult approve(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody ApprovalRequest request){
        UUID user=CurrentUser.id(jwt);var head=jdbc.query("SELECT account_id,extracted_data,status,original_filename FROM uploaded_statements WHERE user_id=? AND id=? FOR UPDATE",(rs,row)->new StatementHead(rs.getObject("account_id",UUID.class),mapper.readValue(rs.getString("extracted_data"),new TypeReference<List<Map<String,Object>>>(){}),rs.getString("status"),rs.getString("original_filename")),user,id).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Statement not found."));
        if(!"REVIEW".equals(head.status()))throw new IllegalArgumentException("Only statements ready for review can be imported.");
        List<Map<String,Object>> rows=head.rows();Set<Integer> included=new HashSet<>(request.includedIndices()),ignored=new HashSet<>(request.ignoredIndices());
        if(included.size()+ignored.size()!=rows.size()||!java.util.Collections.disjoint(included,ignored))throw new IllegalArgumentException("Choose include or skip for every extracted row.");
        for(int index=0;index<rows.size();index++)if(!included.contains(index)&&!ignored.contains(index))throw new IllegalArgumentException("Choose include or skip for every extracted row.");
        int added=0,skipped=0;List<UUID> ids=new ArrayList<>();Map<Integer,RowCorrection> corrections=new java.util.HashMap<>();
        if(request.corrections()!=null)for(RowCorrection correction:request.corrections()){if(correction.index()<0||correction.index()>=rows.size()||corrections.put(correction.index(),correction)!=null)throw new IllegalArgumentException("A statement correction index is invalid or repeated.");}
        for(int index:included){if(index<0||index>=rows.size())throw new IllegalArgumentException("Transaction row index is invalid.");Map<String,Object> row=new java.util.HashMap<>(rows.get(index));RowCorrection correction=corrections.get(index);if(correction!=null){if(correction.transactionDate()!=null)row.put("transaction_date",correction.transactionDate());if(correction.description()!=null&&!correction.description().isBlank())row.put("description",correction.description().trim());if(correction.amount()!=null)row.put("amount",correction.amount());if(correction.category()!=null&&!correction.category().isBlank())row.put("suggested_category",correction.category().trim());if(correction.direction()!=null&&!correction.direction().isBlank()){String direction=correction.direction().toUpperCase(java.util.Locale.ROOT);if(!Set.of("INCOME","EXPENSE").contains(direction))throw new IllegalArgumentException("Transaction direction must be income or expense.");row.put("direction",direction);}}LocalDate date=LocalDate.parse(String.valueOf(row.get("transaction_date")));java.math.BigDecimal amount=new java.math.BigDecimal(String.valueOf(row.get("amount")));
            UUID category=categoryId(user,row.get("suggested_category")==null?"Other":String.valueOf(row.get("suggested_category")));
            var duplicate=jdbc.query("SELECT id FROM transactions WHERE user_id=? AND account_id IS NOT DISTINCT FROM ? AND transaction_date=? AND amount=? AND direction=? AND lower(description)=lower(?) ORDER BY created_at DESC LIMIT 1",(rs,r)->rs.getObject(1,UUID.class),user,head.accountId(),date,amount,String.valueOf(row.get("direction")),String.valueOf(row.get("description"))).stream().findFirst().orElse(null);
            if(duplicate!=null){if(!request.confirmedDuplicateIndices().contains(index))throw new IllegalArgumentException("A likely duplicate must be explicitly confirmed or skipped.");
                String fingerprint=TransactionService.fingerprint(user,head.accountId(),date,amount,String.valueOf(row.get("description")),String.valueOf(row.getOrDefault("reference","")));UUID txId=UUID.randomUUID();
                jdbc.update("INSERT INTO transactions(id,user_id,account_id,category_id,statement_id,transaction_date,description,merchant,amount,direction,currency,reference,fingerprint,duplicate_of,duplicate_status) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,'CONFIRMED')",txId,user,head.accountId(),category,id,date,String.valueOf(row.get("description")),row.get("merchant"),amount,String.valueOf(row.get("direction")),"INR",row.get("reference"),fingerprint,duplicate);ids.add(txId);added++;
            }else{
                var input=new TransactionService.TransactionInput(head.accountId(),category,date,String.valueOf(row.get("description")),row.get("merchant")==null?null:String.valueOf(row.get("merchant")),amount,String.valueOf(row.get("direction")),"INR",null,row.get("reference")==null?null:String.valueOf(row.get("reference")));
                var saved=transactions.create(user,input);ids.add(saved.id());added++;
            }
        }
        skipped=ignored.size();jdbc.update("UPDATE uploaded_statements SET status='COMPLETED',extracted_data='[]'::jsonb,retention_expires_at=NULL,processed_at=now() WHERE user_id=? AND id=?",user,id);
        return new ImportResult(id,added,skipped,ids);
    }

    private List<ReviewRow> review(UUID user,UUID accountId,List<Map<String,Object>> rows){List<ReviewRow> result=new ArrayList<>();for(int i=0;i<rows.size();i++){var row=rows.get(i);LocalDate date=LocalDate.parse(String.valueOf(row.get("transaction_date")));java.math.BigDecimal amount=new java.math.BigDecimal(String.valueOf(row.get("amount")));String desc=String.valueOf(row.get("description"));
        UUID existing=jdbc.query("SELECT id FROM transactions WHERE user_id=? AND account_id IS NOT DISTINCT FROM ? AND transaction_date=? AND amount=? AND direction=? AND lower(description)=lower(?) ORDER BY created_at DESC LIMIT 1",(rs,r)->rs.getObject(1,UUID.class),user,accountId,date,amount,String.valueOf(row.get("direction")),desc).stream().findFirst().orElse(null);
        result.add(new ReviewRow(i,date,desc,row.get("merchant")==null?desc:String.valueOf(row.get("merchant")),amount,String.valueOf(row.get("direction")),String.valueOf(row.get("suggested_category")),existing!=null,existing));}
        return result;}

    private UUID categoryId(UUID user,Object name){return jdbc.query("SELECT id FROM categories WHERE user_id=? AND lower(name)=lower(?)",(rs,row)->rs.getObject(1,UUID.class),user,name).stream().findFirst().orElseGet(()->jdbc.queryForObject("SELECT id FROM categories WHERE user_id=? AND name='Other'",UUID.class,user));}
    private StatementSummary summary(java.sql.ResultSet rs,int row)throws java.sql.SQLException{return new StatementSummary(rs.getObject("id",UUID.class),rs.getObject("account_id",UUID.class),rs.getString("original_filename"),rs.getString("file_type"),rs.getString("status"),rs.getString("failure_reason"),rs.getTimestamp("uploaded_at").toInstant(),rs.getTimestamp("processed_at")==null?null:rs.getTimestamp("processed_at").toInstant());}
    private String safeMessage(Exception exception){String message=exception.getMessage();if(message==null)return "Statement processing failed.";return message.replaceAll("[\\r\\n]"," ").substring(0,Math.min(240,message.length()));}
    private String sha256(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException(e);}}
    private record StatementHead(UUID accountId,List<Map<String,Object>> rows,String status,String filename){}
    public record StatementSummary(UUID id,UUID accountId,String filename,String fileType,String status,String failureReason,Instant uploadedAt,Instant processedAt){}
    public record ReviewRow(int index,LocalDate transactionDate,String description,String merchant,java.math.BigDecimal amount,String direction,String suggestedCategory,boolean possibleDuplicate,UUID existingTransactionId){}
    public record StatementReview(UUID id,String filename,String status,List<ReviewRow> transactions,int count,String message){}
    public record ApprovalRequest(@NotNull List<@PositiveOrZero Integer> includedIndices,@NotNull List<@PositiveOrZero Integer> ignoredIndices,@NotNull List<@PositiveOrZero Integer> confirmedDuplicateIndices,List<@Valid RowCorrection> corrections){}
    public record RowCorrection(@PositiveOrZero int index,LocalDate transactionDate,@jakarta.validation.constraints.Size(max=500) String description,@jakarta.validation.constraints.Positive java.math.BigDecimal amount,@jakarta.validation.constraints.Size(max=80) String category,@jakarta.validation.constraints.Pattern(regexp="INCOME|EXPENSE",flags=jakarta.validation.constraints.Pattern.Flag.CASE_INSENSITIVE) String direction){}
    public record ImportResult(UUID statementId,int imported,int skipped,List<UUID> transactionIds){}
}
