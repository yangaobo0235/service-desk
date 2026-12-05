package com.yangaobo.servicedesk.knowledge;

import com.yangaobo.servicedesk.common.base.CommonErrorCode;
import com.yangaobo.servicedesk.common.base.ErrorCode;
import com.yangaobo.servicedesk.common.exception.BusinessException;
import com.yangaobo.servicedesk.knowledge.component.OriginalFileValidator;
import com.yangaobo.servicedesk.knowledge.error.DocumentErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证原件暂存保持上传字节，并保留按格式区分的业务错误。
 *
 * @author yangaobo
 * @since 2026-12-05
 */
class OriginalFileValidatorTest {
    /** 临时原件由测试生命周期统一清理。 */
    @TempDir
    Path directory;

    /** 摘要覆盖换行和中文正文，PDF 与 Markdown 采用各自的格式校验。 */
    @Test
    void preservesOriginalBytesAndDigest() throws Exception {
        for (String source : new String[]{"# 教室投影\r\n检查输入源。\n", "%PDF-1.7\n"}) {
            byte[] original = source.getBytes(StandardCharsets.UTF_8);
            Path file = directory.resolve("original");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            assertEquals(original.length, OriginalFileValidator.stage(
                    new ByteArrayInputStream(original), file, digest, source.startsWith("#")));
            assertArrayEquals(original, Files.readAllBytes(file));
            assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(original), digest.digest());
        }
    }

    /** 空件、格式错误和超限分别返回既有业务码。 */
    @Test
    void rejectsInvalidOriginals() {
        rejected(new byte[0], false, DocumentErrorCode.EMPTY_PDF);
        rejected(new byte[0], true, CommonErrorCode.INVALID_REQUEST);
        rejected(new byte[]{1}, false, DocumentErrorCode.INVALID_PDF_TYPE);
        rejected(new byte[]{(byte) 0xff}, true, CommonErrorCode.UNSUPPORTED_MEDIA_TYPE);
        rejected("<b>内容</b>".getBytes(StandardCharsets.UTF_8), true, CommonErrorCode.INVALID_REQUEST);
        rejected(new byte[1048577], true, CommonErrorCode.PAYLOAD_TOO_LARGE);
    }

    /** 通过暂存入口核对具体的拒绝原因。 */
    private void rejected(byte[] original, boolean markdown, ErrorCode expected) {
        BusinessException failure = assertThrows(BusinessException.class, () -> OriginalFileValidator.stage(
                new ByteArrayInputStream(original), directory.resolve("invalid"),
                MessageDigest.getInstance("SHA-256"), markdown));
        assertEquals(expected, failure.getErrorCode());
    }
}
