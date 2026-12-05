package com.yangaobo.servicedesk.common.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.TreeSet;

/**
 * 为需要稳定内容摘要的调用方统一 JSON 对象键序。
 *
 * @author yangaobo
 * @since 2026-12-05
 */
public final class JsonKeyOrder {
    /**
     * 仅提供无状态转换。
     */
    private JsonKeyOrder() {
    }

    /**
     * 递归复制容器并排序对象键，数组元素顺序和标量值保持原样。
     *
     * @param node   待规范化的 JSON 树
     * @param mapper 调用者用于创建节点的映射器
     * @return 排序后的树
     */
    public static JsonNode sorted(JsonNode node, ObjectMapper mapper) {
        if (node.isObject()) {
            ObjectNode sorted = mapper.createObjectNode();
            TreeSet<String> keys = new TreeSet<>();
            node.fieldNames().forEachRemaining(keys::add);
            keys.forEach(key -> sorted.set(key, sorted(node.get(key), mapper)));
            return sorted;
        }
        if (node.isArray()) {
            ArrayNode values = mapper.createArrayNode();
            node.forEach(value -> values.add(sorted(value, mapper)));
            return values;
        }
        return node;
    }
}
