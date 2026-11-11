package com.qilin.ai.service;

import com.qilin.common.exception.BizException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class AiConversationService {

    private final JdbcTemplate jdbc;

    public AiConversationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Long create(Long userId, String title) {
        String safeTitle = title == null || title.isBlank() ? "新会话"
                : title.strip().substring(0, Math.min(40, title.strip().length()));
        jdbc.update("INSERT INTO ai_conversation(user_id, title) VALUES (?, ?)", userId, safeTitle);
        return jdbc.queryForObject("SELECT MAX(id) FROM ai_conversation WHERE user_id=?", Long.class, userId);
    }

    public List<Map<String, Object>> list(Long userId) {
        return jdbc.queryForList("""
                SELECT id, title, create_time AS createTime, update_time AS updateTime
                FROM ai_conversation WHERE user_id=? ORDER BY update_time DESC LIMIT 50
                """, userId);
    }

    public void requireOwned(Long conversationId, Long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_conversation WHERE id=? AND user_id=?",
                Integer.class, conversationId, userId);
        if (count == null || count == 0) {
            throw new BizException(404, "AI 会话不存在");
        }
    }

    public List<Map<String, Object>> messages(Long conversationId, Long userId) {
        requireOwned(conversationId, userId);
        return jdbc.queryForList("""
                SELECT id, role, content, create_time AS createTime
                FROM ai_message WHERE conversation_id=? ORDER BY id
                """, conversationId);
    }

    public void addMessage(Long conversationId, String role, String content) {
        jdbc.update("INSERT INTO ai_message(conversation_id, role, content) VALUES (?, ?, ?)",
                conversationId, role, content);
        jdbc.update("UPDATE ai_conversation SET update_time=NOW() WHERE id=?", conversationId);
    }

    public String history(Long conversationId, int limit) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT role, content FROM ai_message WHERE conversation_id=?
                ORDER BY id DESC LIMIT ?
                """, conversationId, limit);
        StringBuilder builder = new StringBuilder();
        for (int i = rows.size() - 1; i >= 0; i--) {
            builder.append(rows.get(i).get("role")).append(": ")
                    .append(rows.get(i).get("content")).append('\n');
        }
        return builder.toString();
    }

    public void delete(Long conversationId, Long userId) {
        requireOwned(conversationId, userId);
        jdbc.update("DELETE FROM ai_message WHERE conversation_id=?", conversationId);
        jdbc.update("DELETE FROM ai_conversation WHERE id=? AND user_id=?", conversationId, userId);
    }

    public void audit(Long userId, Long conversationId, String model, long durationMs, String status) {
        jdbc.update("""
                INSERT INTO ai_usage_audit(user_id, conversation_id, model, duration_ms, status)
                VALUES (?, ?, ?, ?, ?)
                """, userId, conversationId, model, durationMs, status);
    }

    public List<Map<String, Object>> stats() {
        return jdbc.queryForList("""
                SELECT DATE(create_time) AS day, COUNT(*) AS requests,
                       COUNT(DISTINCT user_id) AS users
                FROM ai_usage_audit
                WHERE create_time>=DATE_SUB(NOW(), INTERVAL 7 DAY)
                GROUP BY DATE(create_time) ORDER BY day
                """);
    }
}
