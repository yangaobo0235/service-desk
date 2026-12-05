package com.yangaobo.servicedesk.knowledge.component;

import com.yangaobo.servicedesk.common.base.CommonErrorCode;
import com.yangaobo.servicedesk.common.exception.BusinessException;
import com.yangaobo.servicedesk.knowledge.error.DocumentErrorCode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * 在知识上传的暂存边界核验 PDF 和 Markdown 原件，按实际写入字节计算摘要。
 *
 * @author yangaobo
 * @since 2026-12-05
 */
public final class OriginalFileValidator {
    /**
     * 工具方法无需实例。
     */
    private OriginalFileValidator() {
    }

    /**
     * 有界复制与验证原件，计算其真实字节摘要；临时路径由上传用例负责清理。
     *
     * @param input     原件输入流
     * @param temporary 本次上传的暂存路径
     * @param digest    原件摘要计算器
     * @param markdown  是否为 Markdown 原件
     * @return 校验通过的原件字节数
     * @throws IOException 暂存读写失败
     */
    public static long stage(InputStream input, Path temporary, MessageDigest digest, boolean markdown)
            throws IOException {
        long size = 0;
        try (var output = Files.newOutputStream(temporary)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) {
                size += count;
                if (size > (markdown ? 1048576 : 20971520))
                    throw new BusinessException(CommonErrorCode.PAYLOAD_TOO_LARGE);
                output.write(buffer, 0, count);
                digest.update(buffer, 0, count);
            }
        }
        if (size == 0)
            throw new BusinessException(
                    markdown ? CommonErrorCode.INVALID_REQUEST : DocumentErrorCode.EMPTY_PDF);
        if (markdown) validateMarkdown(Files.readAllBytes(temporary));
        else
            try (var header = Files.newInputStream(temporary)) {
                if (!Arrays.equals(
                        header.readNBytes(5), "%PDF-".getBytes(StandardCharsets.US_ASCII)))
                    throw new BusinessException(DocumentErrorCode.INVALID_PDF_TYPE);
            }
        return size;
    }

    /**
     * 核验 Markdown 原件编码及允许的内容。
     *
     * @param bytes 完整原件字节
     */
    private static void validateMarkdown(byte[] bytes) {
        try {
            String text =
                    StandardCharsets.UTF_8
                            .newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(bytes))
                            .toString();
            if (text.isBlank()
                    || text.indexOf(0) >= 0
                    || Pattern.compile(
                            "<\\s*(?:/?[a-zA-Z]|!--)|!\\[[^\\]]*\\]\\(\\s*(?:https?:|//|data:)",
                            Pattern.CASE_INSENSITIVE)
                    .matcher(text)
                    .find()) throw new BusinessException(CommonErrorCode.INVALID_REQUEST);
        } catch (CharacterCodingException malformed) {
            throw new BusinessException(CommonErrorCode.UNSUPPORTED_MEDIA_TYPE);
        }
    }
}
