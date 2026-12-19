package com.finsight.controller;

import com.finsight.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final JdbcTemplate jdbc;
    public NotificationController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping List<Notice> list(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="false") boolean unreadOnly){return jdbc.query("SELECT id,kind,title,body,payload,read_at,created_at FROM notifications WHERE user_id=? AND (?=false OR read_at IS NULL) ORDER BY created_at DESC LIMIT 100",(rs,row)->new Notice(rs.getObject("id",UUID.class),rs.getString("kind"),rs.getString("title"),rs.getString("body"),rs.getString("payload"),rs.getTimestamp("read_at")==null?null:rs.getTimestamp("read_at").toInstant(),rs.getTimestamp("created_at").toInstant()),CurrentUser.id(jwt),unreadOnly);}
    @PatchMapping("/{id}/read") Notice read(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){UUID user=CurrentUser.id(jwt);jdbc.update("UPDATE notifications SET read_at=COALESCE(read_at,now()) WHERE user_id=? AND id=?",user,id);return get(user,id);}
    @PostMapping("/read-all") Map<String,Integer> readAll(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt){int changed=jdbc.update("UPDATE notifications SET read_at=now() WHERE user_id=? AND read_at IS NULL",CurrentUser.id(jwt));return Map.of("updated",changed);}
    private Notice get(UUID user,UUID id){return jdbc.queryForObject("SELECT id,kind,title,body,payload,read_at,created_at FROM notifications WHERE user_id=? AND id=?",(rs,row)->new Notice(rs.getObject("id",UUID.class),rs.getString("kind"),rs.getString("title"),rs.getString("body"),rs.getString("payload"),rs.getTimestamp("read_at")==null?null:rs.getTimestamp("read_at").toInstant(),rs.getTimestamp("created_at").toInstant()),user,id);}
    public record Notice(UUID id,String kind,String title,String body,String payload,Instant readAt,Instant createdAt){}
}
