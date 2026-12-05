package com.yangaobo.servicedesk.ticket.component;

import com.yangaobo.servicedesk.common.util.JsonKeyOrder;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 动作语义摘要的业务边界。
 *
 * @author yangaobo
 */
@Component
@RequiredArgsConstructor
public class RequestDigest {
    private final ObjectMapper objectMapper;

    /**
     * 固定动作、目标及规范化字段；对象键递归排序，数组顺序保留。
     */
    public String hash(String action, String target, Object form) {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("action", action);
        input.put("target", target);
        input.set("input", objectMapper.valueToTree(form));
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            JsonKeyOrder.sorted(input, objectMapper)
                                                    .toString()
                                                    .getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /**
     * 统一动作摘要排除传输幂等键与修订身份；内容摘要、草稿根及必要版本仍参与语义。
     */
    public String actionHash(String action, String target, Object form) {
        ObjectNode input = objectMapper.valueToTree(form);
        input.remove(java.util.List.of("clientActionId", "clientRequestId", "sourceDraftId"));
        return hash(action, target, input);
    }
}
