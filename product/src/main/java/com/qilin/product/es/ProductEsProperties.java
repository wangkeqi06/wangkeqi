package com.qilin.product.es;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 商品搜索 Elasticsearch 配置。
 *
 * <p>默认 {@code enabled=false}：不引入 ES 时，商品搜索完全走 MySQL，
 * 现有启动、测试和接口行为不变。开启后若 ES/IK 不可用，搜索会自动降级回 MySQL。
 */
@Data
@Component
@ConfigurationProperties(prefix = "qilin.elasticsearch")
public class ProductEsProperties {

    /** 是否启用 ES 商品搜索与同步。 */
    private boolean enabled = false;

    /** ES 地址，例如 http://192.168.160.128:9200。 */
    private List<String> uris = new ArrayList<>(List.of("http://192.168.160.128:9200"));

    private String username;

    private String password;

    /** 商品索引名。 */
    private String index = "qilin_product";

    /** 索引为空时，启动后是否自动从 MySQL 全量重建一次。 */
    private boolean reindexIfEmpty = true;

    /** 健康探测失败后的冷却时间（毫秒），避免每次请求都等待超时。 */
    private long failureCooldownMs = 30_000L;
}
