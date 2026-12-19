package com.finsight.controller;

import com.finsight.security.CurrentUser;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final JdbcTemplate jdbc;
    public ReportController(JdbcTemplate jdbc){this.jdbc=jdbc;}

    @GetMapping ResponseEntity<byte[]> export(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,
       @RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="csv") String format,@RequestParam(defaultValue="ALL") String type) throws Exception {
        if(from.isAfter(to)||from.isBefore(to.minusYears(5)))throw new IllegalArgumentException("Date range must be valid and no longer than five years.");
        String safeType=type.toUpperCase(java.util.Locale.ROOT);if(!List.of("ALL","INCOME","EXPENSE").contains(safeType))throw new IllegalArgumentException("Report type must be ALL, INCOME or EXPENSE.");
        UUID user=CurrentUser.id(jwt);
        List<ReportRow> rows=jdbc.query("""
          SELECT t.transaction_date,t.description,t.merchant,c.name category,t.direction,t.amount,t.currency,a.name account,t.payment_method
          FROM transactions t LEFT JOIN categories c ON c.id=t.category_id AND c.user_id=t.user_id LEFT JOIN accounts a ON a.id=t.account_id AND a.user_id=t.user_id
          WHERE t.user_id=? AND t.transaction_date BETWEEN ? AND ? AND (?='ALL' OR t.direction=?)
          ORDER BY t.transaction_date,t.created_at
          """,(rs,row)->new ReportRow(rs.getObject("transaction_date",LocalDate.class),rs.getString("description"),rs.getString("merchant"),rs.getString("category"),rs.getString("direction"),rs.getBigDecimal("amount"),rs.getString("currency").trim(),rs.getString("account"),rs.getString("payment_method")),user,from,to,safeType,safeType);
        byte[] bytes=format.equalsIgnoreCase("pdf")?pdf(rows,from,to,safeType):format.equalsIgnoreCase("csv")?csv(rows,from,to,safeType):null;
        if(bytes==null)throw new IllegalArgumentException("Format must be CSV or PDF.");
        String ext=format.toLowerCase(java.util.Locale.ROOT);return ResponseEntity.ok().contentType(ext.equals("pdf")?MediaType.APPLICATION_PDF:MediaType.parseMediaType("text/csv; charset=UTF-8"))
           .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"finsight-report-"+from+"-"+to+"."+ext+"\"").body(bytes);
    }

    @GetMapping("/categories") ResponseEntity<byte[]> categories(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,
       @RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="csv") String format) throws Exception {
        validateRange(from,to);UUID user=CurrentUser.id(jwt);
        List<ReportRow> rows=jdbc.query("SELECT c.name category,COALESCE(SUM(t.amount),0) amount,COUNT(t.id) item_count FROM categories c LEFT JOIN transactions t ON t.user_id=c.user_id AND t.category_id=c.id AND t.direction='EXPENSE' AND t.transaction_date BETWEEN ? AND ? WHERE c.user_id=? GROUP BY c.id,c.name ORDER BY amount DESC,c.name",
          (rs,row)->new ReportRow(from,rs.getString("category"),null,rs.getString("category"),"EXPENSE",rs.getBigDecimal("amount"),"INR",rs.getLong("item_count")+" transactions",null),from,to,user);
        return reportResponse(rows,from,to,"CATEGORIES",format,"categories");
    }

    @GetMapping("/subscriptions") ResponseEntity<byte[]> subscriptions(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="csv") String format) throws Exception {
        UUID user=CurrentUser.id(jwt);List<ReportRow> rows=jdbc.query("SELECT next_renewal,name,merchant,frequency,status,amount,currency FROM subscriptions WHERE user_id=? ORDER BY status,next_renewal NULLS LAST",
          (rs,row)->new ReportRow(rs.getObject("next_renewal",LocalDate.class),rs.getString("name"),rs.getString("merchant"),rs.getString("frequency"),rs.getString("status"),rs.getBigDecimal("amount"),rs.getString("currency").trim(),rs.getString("status"),null),user);
        return reportResponse(rows,LocalDate.now(),LocalDate.now(),"SUBSCRIPTIONS",format,"subscriptions");
    }

    private void validateRange(LocalDate from,LocalDate to){if(from.isAfter(to)||from.isBefore(to.minusYears(5)))throw new IllegalArgumentException("Date range must be valid and no longer than five years.");}
    private ResponseEntity<byte[]> reportResponse(List<ReportRow> rows,LocalDate from,LocalDate to,String type,String format,String name) throws Exception {
        byte[] bytes=format.equalsIgnoreCase("pdf")?pdf(rows,from,to,type):format.equalsIgnoreCase("csv")?csv(rows,from,to,type):null;
        if(bytes==null)throw new IllegalArgumentException("Format must be CSV or PDF.");String ext=format.toLowerCase(java.util.Locale.ROOT);
        return ResponseEntity.ok().contentType(ext.equals("pdf")?MediaType.APPLICATION_PDF:MediaType.parseMediaType("text/csv; charset=UTF-8"))
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"finsight-"+name+"."+ext+"\"").body(bytes);
    }

    private byte[] csv(List<ReportRow> rows,LocalDate from,LocalDate to,String type){
        StringBuilder out=new StringBuilder("FinSight AI report,from,").append(from).append(",to,").append(to).append(",type,").append(type).append("\r\n");
        out.append("Date,Description,Merchant,Category,Direction,Amount,Currency,Account,Payment method\r\n");
        for(ReportRow r:rows){out.append(r.date()).append(',').append(cell(r.description())).append(',').append(cell(r.merchant())).append(',').append(cell(r.category())).append(',').append(r.direction()).append(',').append(r.amount().toPlainString()).append(',').append(r.currency()).append(',').append(cell(r.account())).append(',').append(cell(r.method())).append("\r\n");}
        return out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    private String cell(String value){String safe=value==null?"":value.replace("\"","\"\"");if(safe.matches("^[=+@\\-].*"))safe="'"+safe;return "\""+safe+"\"";}

    private byte[] pdf(List<ReportRow> rows,LocalDate from,LocalDate to,String type)throws Exception{
        try(PDDocument document=new PDDocument();ByteArrayOutputStream output=new ByteArrayOutputStream()){
            PDType1Font font=new PDType1Font(Standard14Fonts.FontName.HELVETICA),bold=new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDPage page=new PDPage();document.addPage(page);PDPageContentStream stream=new PDPageContentStream(document,page);float y=750;
            stream.beginText();stream.setFont(bold,16);stream.newLineAtOffset(50,y);stream.showText("FinSight AI - Financial report");stream.endText();y-=25;
            stream.beginText();stream.setFont(font,10);stream.newLineAtOffset(50,y);stream.showText("Period: "+from+" to "+to+" | Type: "+type+" | All amounts are calculated from your transactions.");stream.endText();y-=28;
            for(ReportRow r:rows){
                if(y<55){stream.close();page=new PDPage();document.addPage(page);stream=new PDPageContentStream(document,page);y=750;}
                String description=(r.merchant()==null?r.description():r.merchant()).replaceAll("[^\\x20-\\x7E]","?");
                String line=r.date()+" | "+r.direction()+" | "+r.currency()+" "+r.amount().toPlainString()+" | "+description;
                if(line.length()>115)line=line.substring(0,112)+"...";
                stream.beginText();stream.setFont(font,9);stream.newLineAtOffset(50,y);stream.showText(line);stream.endText();y-=15;
            }
            stream.close();document.save(output);return output.toByteArray();
        }
    }
    private record ReportRow(LocalDate date,String description,String merchant,String category,String direction,java.math.BigDecimal amount,String currency,String account,String method){}
}
