package com.yangaobo.servicedesk.user.model.dto;

import java.io.Serial;
import java.io.Serializable;

import lombok.Data;

/**
 * 批量读取角色或学校授权时，保留每项授权与账号的对应关系。
 *
 * @author yangaobo
 * @since 2026-12-05
 */
@Data
public class AccountGrantDTO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 授权所属账号。
     */
    private String accountId;

    /**
     * 当前查询返回的角色代码或学校标识。
     */
    private String grantValue;
}
