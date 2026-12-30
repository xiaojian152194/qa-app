package com.hep.qa.auth;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一认证返回的最小用户身份信息。
 */
public class OAuthProfile {

    /** 学/工号（统一认证 id） */
    private String id;

    /** 用户属性 CODE（学/工号，通常与 id 相同） */
    private String code;

    /** 姓名 */
    private String name;

    /** 统一认证返回的其余用户属性（仅用于内部识别/扩展，敏感字段不落库） */
    private Map<String, String> attributes = new LinkedHashMap<String, String>();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Map<String, String> getAttributes() {
        return Collections.unmodifiableMap(attributes);
    }

    public void setAttributes(Map<String, String> attributes) {
        this.attributes = attributes == null
                ? new LinkedHashMap<String, String>()
                : new LinkedHashMap<String, String>(attributes);
    }

    /** 用于查找/创建本地账号的稳定标识：优先 id，缺失时退回 CODE */
    public String getIdentifier() {
        if (id != null && !id.trim().isEmpty()) {
            return id.trim();
        }
        return code == null ? null : code.trim();
    }

    /** 展示姓名：XM 缺失时退回学/工号 */
    public String getDisplayName() {
        if (name != null && !name.trim().isEmpty()) {
            return name.trim();
        }
        String identifier = getIdentifier();
        return identifier == null ? "统一认证用户" : identifier;
    }
}
