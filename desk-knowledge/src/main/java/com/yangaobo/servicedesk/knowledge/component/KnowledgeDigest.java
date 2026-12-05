package com.yangaobo.servicedesk.knowledge.component;

import com.yangaobo.servicedesk.common.util.JsonKeyOrder;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 与Python一致的UTF-8规范JSON摘要，不包含传输或追踪字段。
 *
 * @author yangaobo
 */
@Component
@RequiredArgsConstructor
public class KnowledgeDigest {
    private final ObjectMapper json;

    /**
     * 仅对已校验的业务模型生成摘要，浮点值不作为该合同输入。
     */
    public String hash(Object value) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            json.writeValueAsBytes(
                                                    JsonKeyOrder.sorted(json.valueToTree(value), json))));
        } catch (IOException | NoSuchAlgorithmException failure) {
            throw new IllegalStateException("业务摘要生成失败", failure);
        }
    }
}
