package com.qilin.product.es;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.qilin.product.dto.ProductQuery;
import com.qilin.product.vo.ProductVo;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.RestClient;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 商品搜索 ES 服务。
 *
 * <p>职责：索引初始化（IK 分词）、MySQL -> ES 增量/全量同步、关键词检索。
 * 所有 ES 异常都被捕获并降级：{@link #search} 返回 {@code null} 时，
 * 调用方回退到原有 MySQL 查询，保证 ES 故障不影响商品浏览主流程。
 */
@Slf4j
@Service
public class ProductEsService implements ApplicationRunner {

    private static final String SELECT_SQL = """
            SELECT p.id, p.category_id, p.brand_id, p.name, p.subtitle, p.main_img, p.images,
                   p.price, p.original_price, p.stock, p.sales, p.status,
                   p.create_time, p.update_time,
                   c.name AS category_name, b.name AS brand_name
            FROM product p
            LEFT JOIN product_category c ON c.id = p.category_id
            LEFT JOIN brand b ON b.id = p.brand_id
            """;

    /**
     * name/subtitle 的分词器：优先 IK；ES 没装 IK 时自动退到内置 standard。
     *
     * <p>之前这里把 {@code ik_max_word} 写死在常量里，索引一旦是"被 bulk 请求动态建出来"的，
     * 就会用 standard 分析器逐字切分中文，搜索 {@code 手机} 会把"手袋/扶手椅"都捞出来。
     * 现在索引创建与校验都以这两个字段为准。
     */
    private static final String IK_ANALYZER = "ik_max_word";
    private static final String IK_SEARCH_ANALYZER = "ik_smart";
    private static final String STANDARD_ANALYZER = "standard";

    private volatile String analyzerInUse = IK_ANALYZER;
    private volatile String searchAnalyzerInUse = IK_SEARCH_ANALYZER;

    private static String mappingJson(String analyzer, String searchAnalyzer) {
        return """
                {
                  "settings": { "number_of_shards": 1, "number_of_replicas": 0 },
                  "mappings": {
                    "properties": {
                      "id":            { "type": "long" },
                      "name":          { "type": "text", "analyzer": "%1$s", "search_analyzer": "%2$s" },
                      "subtitle":      { "type": "text", "analyzer": "%1$s", "search_analyzer": "%2$s" },
                      "categoryId":    { "type": "long" },
                      "categoryName":  { "type": "keyword" },
                      "brandId":       { "type": "long" },
                      "brandName":     { "type": "keyword" },
                      "mainImg":       { "type": "keyword", "index": false },
                      "images":        { "type": "keyword", "index": false },
                      "price":         { "type": "double" },
                      "originalPrice": { "type": "double" },
                      "stock":         { "type": "integer" },
                      "sales":         { "type": "integer" },
                      "status":        { "type": "integer" },
                      "createTime":    { "type": "date" },
                      "updateTime":    { "type": "date" }
                    }
                  }
                }
                """.formatted(analyzer, searchAnalyzer);
    }

    private final ElasticsearchClient client;
    private final RestClient restClient;
    private final ProductEsProperties props;
    private final JdbcTemplate jdbcTemplate;

    /** 索引 mapping 是否可用（IK 缺失时为 false）。 */
    private volatile boolean indexReady = false;
    /** 健康状态缓存：null=未知，true/false=最近探测结果。 */
    private volatile Boolean healthy = null;
    private volatile long cooldownUntil = 0L;

    public ProductEsService(ElasticsearchClient client,
                            RestClient restClient,
                            ProductEsProperties props,
                            JdbcTemplate jdbcTemplate) {
        this.client = client;
        this.restClient = restClient;
        this.props = props;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * ES 是否可用于查询。enabled=false、冷却期内或 ping 失败都返回 false。
     */
    public boolean available() {
        if (!props.isEnabled()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (Boolean.FALSE.equals(healthy) && now < cooldownUntil) {
            return false;
        }
        try {
            boolean ok = client.ping().value();
            healthy = ok;
            if (ok) {
                cooldownUntil = 0L;
            } else {
                cooldownUntil = now + props.getFailureCooldownMs();
            }
            return ok;
        } catch (Exception e) {
            healthy = false;
            cooldownUntil = now + props.getFailureCooldownMs();
            log.warn("ES 健康探测失败，商品搜索暂时降级 MySQL：{}", e.getMessage());
            return false;
        }
    }

    private void markDown() {
        healthy = false;
        cooldownUntil = System.currentTimeMillis() + props.getFailureCooldownMs();
    }

    /**
     * 关键词检索。返回 null 表示 ES 不可用或查询失败，调用方应降级 MySQL。
     *
     * @param categoryIds 已展开的分类 id 集合（含父分类）；null 表示不按分类过滤
     */
    public IPage<ProductVo> search(ProductQuery query, boolean onlyOnSale, List<Long> categoryIds) {
        if (!available() || !indexReady) {
            return null;
        }
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : query.getPageSize();
        int from = (pageNum - 1) * pageSize;

        try {
            SearchResponse<ProductEsDocument> resp = client.search(s -> {
                s.index(props.getIndex()).from(from).size(pageSize);
                s.query(q -> q.bool(b -> {
                    if (onlyOnSale) {
                        b.filter(f -> f.term(t -> t.field("status").value(1)));
                    } else if (query.getStatus() != null) {
                        b.filter(f -> f.term(t -> t.field("status").value(query.getStatus())));
                    }
                    if (categoryIds != null && !categoryIds.isEmpty()) {
                        List<FieldValue> values = categoryIds.stream()
                                .map(FieldValue::of).toList();
                        b.filter(f -> f.terms(t -> t.field("categoryId")
                                .terms(tt -> tt.value(values))));
                    }
                    if (query.getBrandId() != null) {
                        b.filter(f -> f.term(t -> t.field("brandId").value(query.getBrandId())));
                    }
                    if (Boolean.TRUE.equals(query.getInStock())) {
                        b.filter(f -> f.range(r -> r.field("stock").gt(JsonData.of(0))));
                    }
                    if (query.getMinPrice() != null) {
                        b.filter(f -> f.range(r -> r.field("price")
                                .gte(JsonData.of(query.getMinPrice().doubleValue()))));
                    }
                    if (query.getMaxPrice() != null) {
                        b.filter(f -> f.range(r -> r.field("price")
                                .lte(JsonData.of(query.getMaxPrice().doubleValue()))));
                    }
                    if (StrUtil.isNotBlank(query.getKeyword())) {
                        // operator=AND：默认的 OR 会把"手机"拆成"手"或"机"分别命中，
                        // 于是手袋、扶手椅、机械键盘全被搜出来。要求所有词元都命中才召回。
                        b.must(m -> m.multiMatch(mm -> mm
                                .query(query.getKeyword())
                                .operator(Operator.And)
                                .fields("name^3", "subtitle")));
                    }
                    return b;
                }));

                String sort = query.getSort();
                if ("price_asc".equals(sort)) {
                    s.sort(so -> so.field(f -> f.field("price").order(SortOrder.Asc)));
                } else if ("price_desc".equals(sort)) {
                    s.sort(so -> so.field(f -> f.field("price").order(SortOrder.Desc)));
                } else if ("sales_desc".equals(sort)) {
                    s.sort(so -> so.field(f -> f.field("sales").order(SortOrder.Desc)));
                } else {
                    s.sort(so -> so.field(f -> f.field("createTime").order(SortOrder.Desc)));
                }
                return s;
            }, ProductEsDocument.class);

            long total = resp.hits().total() == null ? 0L : resp.hits().total().value();
            List<ProductVo> records = new ArrayList<>();
            for (Hit<ProductEsDocument> hit : resp.hits().hits()) {
                ProductEsDocument doc = hit.source();
                if (doc != null) {
                    records.add(toVo(doc));
                }
            }
            Page<ProductVo> page = new Page<>(pageNum, pageSize);
            page.setTotal(total);
            page.setRecords(records);
            return page;
        } catch (Exception e) {
            markDown();
            log.warn("ES 商品检索失败，降级 MySQL：{}", e.getMessage());
            return null;
        }
    }

    /** 按商品 id 重新查库并写入 ES；商品不存在时删除文档。 */
    public void syncById(Long productId) {
        if (productId == null || !available()) {
            return;
        }
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    SELECT_SQL + " WHERE p.id = ?", productId);
            if (rows.isEmpty()) {
                deleteById(productId);
                return;
            }
            ProductEsDocument doc = toDocument(rows.get(0));
            client.index(i -> i.index(props.getIndex())
                    .id(String.valueOf(productId)).document(doc));
        } catch (Exception e) {
            log.warn("同步商品 {} 到 ES 失败（不影响主流程）：{}", productId, e.getMessage());
        }
    }

    public void deleteById(Long productId) {
        if (productId == null || !available()) {
            return;
        }
        try {
            client.delete(d -> d.index(props.getIndex()).id(String.valueOf(productId)));
        } catch (Exception e) {
            log.warn("从 ES 删除商品 {} 失败：{}", productId, e.getMessage());
        }
    }

    /** 全量重建索引，返回写入条数。 */
    public int reindexAll() {
        if (!available()) {
            throw new IllegalStateException("ES 不可用或索引未就绪，无法重建");
        }
        int pageSize = 200;
        int offset = 0;
        int total = 0;
        while (true) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    SELECT_SQL + " ORDER BY p.id LIMIT ?, ?", offset, pageSize);
            if (rows.isEmpty()) {
                break;
            }
            BulkRequest.Builder bulk = new BulkRequest.Builder();
            for (Map<String, Object> row : rows) {
                ProductEsDocument doc = toDocument(row);
                bulk.operations(op -> op.index(idx -> idx
                        .index(props.getIndex())
                        .id(String.valueOf(doc.getId()))
                        .document(doc)));
            }
            try {
                var response = client.bulk(bulk.build());
                if (response.errors()) {
                    log.warn("ES 批量重建存在失败项：{}", response.items().size());
                }
            } catch (Exception e) {
                log.warn("ES 批量重建失败：{}", e.getMessage());
                throw new IllegalStateException("ES 批量重建失败: " + e.getMessage(), e);
            }
            total += rows.size();
            offset += rows.size();
            if (rows.size() < pageSize) {
                break;
            }
        }
        return total;
    }

    /** 启动后异步初始化索引；索引为空时自动全量重建，不阻塞服务启动。 */
    @Override
    public void run(ApplicationArguments args) {
        if (!props.isEnabled()) {
            return;
        }
        Thread starter = new Thread(() -> {
            try {
                ensureIndex();
                if (indexReady && props.isReindexIfEmpty()) {
                    long count = client.count(c -> c.index(props.getIndex())).count();
                    if (count == 0L) {
                        int n = reindexAll();
                        log.info("ES 商品索引为空，全量重建完成：{} 条", n);
                    }
                }
            } catch (Exception e) {
                log.warn("ES 启动初始化失败，商品搜索将降级 MySQL：{}", e.getMessage());
            }
        }, "es-product-init");
        starter.setDaemon(true);
        starter.start();
    }

    private void ensureIndex() {
        try {
            boolean exists = client.indices().exists(e -> e.index(props.getIndex())).value();
            if (exists) {
                String actual = currentNameAnalyzer();
                if (analyzerInUse.equals(actual)) {
                    indexReady = true;
                    return;
                }
                // 索引存在但分词器和期望的不一致：多半是被同步请求"动态 mapping"建出来的，
                // 中文会被逐字切分，搜索结果是错的。删掉按正确 mapping 重建。
                log.warn("ES 索引 {} 的分词器为 {}，期望 {}，删除后重建", props.getIndex(), actual, analyzerInUse);
                client.indices().delete(d -> d.index(props.getIndex()));
            }
            createIndex();
        } catch (Exception e) {
            indexReady = false;
            log.warn("ES 索引 {} 初始化失败，商品搜索降级 MySQL：{}", props.getIndex(), e.getMessage());
        }
    }

    /** 读取线上索引 name 字段实际用的分词器，读不到返回 null。 */
    private String currentNameAnalyzer() {
        try {
            var response = client.indices().getMapping(g -> g.index(props.getIndex()));
            var record = response.result().get(props.getIndex());
            if (record == null || record.mappings() == null) {
                return null;
            }
            var property = record.mappings().properties().get("name");
            if (property == null || property.text() == null) {
                return null;
            }
            return property.text().analyzer();
        } catch (Exception e) {
            return null;
        }
    }

    private void createIndex() {
        try {
            Request request = new Request("PUT", "/" + props.getIndex());
            request.setJsonEntity(mappingJson(analyzerInUse, searchAnalyzerInUse));
            Response response = restClient.performRequest(request);
            int status = response.getStatusLine().getStatusCode();
            indexReady = status >= 200 && status < 300;
            log.info("创建 ES 商品索引 {} 完成（analyzer={}），HTTP {}",
                    props.getIndex(), analyzerInUse, status);
        } catch (Exception e) {
            if (IK_ANALYZER.equals(analyzerInUse)) {
                // 服务器没装 IK：退到内置 standard，并把搜索侧的分词器一起改掉。
                // standard 对中文按单字切分，配合 query 的 operator=AND 仍能正确过滤。
                log.warn("IK 分词器不可用（{}），改用内置 standard 分词重建索引", e.getMessage());
                analyzerInUse = STANDARD_ANALYZER;
                searchAnalyzerInUse = STANDARD_ANALYZER;
                createIndex();
                return;
            }
            indexReady = false;
            log.warn("创建 ES 索引 {} 失败，商品搜索降级 MySQL：{}", props.getIndex(), e.getMessage());
        }
    }

    private ProductVo toVo(ProductEsDocument doc) {
        ProductVo vo = new ProductVo();
        vo.setId(doc.getId());
        vo.setCategoryId(doc.getCategoryId());
        vo.setBrandId(doc.getBrandId());
        vo.setBrandName(doc.getBrandName());
        vo.setName(doc.getName());
        vo.setSubtitle(doc.getSubtitle());
        vo.setMainImg(doc.getMainImg());
        vo.setImages(doc.getImages());
        vo.setPrice(doc.getPrice() == null ? null : BigDecimal.valueOf(doc.getPrice()));
        vo.setOriginalPrice(doc.getOriginalPrice() == null ? null : BigDecimal.valueOf(doc.getOriginalPrice()));
        vo.setStock(doc.getStock());
        vo.setSales(doc.getSales());
        vo.setStatus(doc.getStatus());
        vo.setCreateTime(doc.getCreateTime() == null ? null : new Date(doc.getCreateTime()));
        return vo;
    }

    private ProductEsDocument toDocument(Map<String, Object> row) {
        ProductEsDocument d = new ProductEsDocument();
        d.setId(asLong(row.get("id")));
        d.setCategoryId(asLong(row.get("category_id")));
        d.setBrandId(asLong(row.get("brand_id")));
        d.setName(asString(row.get("name")));
        d.setSubtitle(asString(row.get("subtitle")));
        d.setCategoryName(asString(row.get("category_name")));
        d.setBrandName(asString(row.get("brand_name")));
        d.setMainImg(asString(row.get("main_img")));
        d.setImages(parseImages(asString(row.get("images"))));
        d.setPrice(asDouble(row.get("price")));
        d.setOriginalPrice(asDouble(row.get("original_price")));
        d.setStock(asInteger(row.get("stock")));
        d.setSales(asInteger(row.get("sales")));
        d.setStatus(asInteger(row.get("status")));
        d.setCreateTime(asEpochMillis(row.get("create_time")));
        d.setUpdateTime(asEpochMillis(row.get("update_time")));
        return d;
    }

    private List<String> parseImages(String json) {
        if (StrUtil.isBlank(json)) {
            return new ArrayList<>();
        }
        try {
            List<String> list = JSON.parseArray(json, String.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static String asString(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Long asLong(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number n) {
            return n.longValue();
        }
        return Long.valueOf(String.valueOf(o));
    }

    private static Integer asInteger(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number n) {
            return n.intValue();
        }
        return Integer.valueOf(String.valueOf(o));
    }

    private static Double asDouble(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number n) {
            return n.doubleValue();
        }
        return Double.valueOf(String.valueOf(o));
    }

    private static Long asEpochMillis(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Date date) {
            return date.getTime();
        }
        if (o instanceof LocalDateTime ldt) {
            return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        if (o instanceof TemporalAccessor ta) {
            return LocalDateTime.from(ta).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        return null;
    }
}
