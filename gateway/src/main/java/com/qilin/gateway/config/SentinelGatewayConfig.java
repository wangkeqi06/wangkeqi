package com.qilin.gateway.config;

import com.alibaba.csp.sentinel.adapter.gateway.common.rule.GatewayFlowRule;
import com.alibaba.csp.sentinel.adapter.gateway.common.rule.GatewayRuleManager;
import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.GatewayCallbackManager;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.ServerResponse;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 网关 Sentinel 限流配置。
 *
 * <p>为每个路由加载宽松的 QPS 规则（默认 2000，可通过 SENTINEL_DEFAULT_QPS 调整），
 * 正常开发与 E2E 不会触发；压测或流量突增时返回统一 JSON，而不是 Sentinel 默认页面。
 * 规则也可以在 Sentinel Dashboard 中动态推送，代码里的规则仅作为默认兜底。
 */
@Slf4j
@Configuration
public class SentinelGatewayConfig {

    /** 与 gateway routes 中的 id 保持一致。 */
    private static final String[] ROUTE_IDS = {
            "user-service", "product-service", "order-service",
            "payment-service", "coupon-service", "seckill-service", "ai-service"
    };

    @Value("${qilin.sentinel.gateway-rules-enabled:true}")
    private boolean rulesEnabled;

    @Value("${qilin.sentinel.default-qps:2000}")
    private double defaultQps;

    @PostConstruct
    public void init() {
        // 限流/熔断时返回与业务一致的 JSON 结构（code/msg/data）。
        GatewayCallbackManager.setBlockHandler((exchange, ex) -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", HttpStatus.TOO_MANY_REQUESTS.value());
            body.put("msg", "请求过于频繁，请稍后再试");
            body.put("data", null);
            return ServerResponse.status(HttpStatus.TOO_MANY_REQUESTS)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body);
        });

        if (!rulesEnabled) {
            return;
        }

        Set<GatewayFlowRule> rules = new LinkedHashSet<>();
        for (String routeId : ROUTE_IDS) {
            // resourceMode=0 表示按路由 id 限流；grade=1 表示 QPS；intervalSec=1 统计窗口 1 秒。
            rules.add(new GatewayFlowRule(routeId)
                    .setResourceMode(0)
                    .setGrade(1)
                    .setCount(defaultQps)
                    .setIntervalSec(1));
        }
        try {
            GatewayRuleManager.loadRules(rules);
        } catch (Exception e) {
            // 限流是增强能力：默认规则加载失败不应阻断网关启动，后续仍可由 Dashboard 动态推送。
            log.error("加载 Sentinel 网关默认规则失败，已跳过代码规则", e);
        }
    }
}
