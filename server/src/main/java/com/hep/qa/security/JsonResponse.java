package com.hep.qa.security;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hep.qa.common.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 拦截器中直接写出统一格式 JSON 响应。
 */
public final class JsonResponse {

    private static final Logger log = LoggerFactory.getLogger(JsonResponse.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static {
        // 与 application.yml 中 spring.jackson.default-property-inclusion 保持一致，
        // 失败响应只输出 success / errorMsg 两个字段。
        MAPPER.setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    private JsonResponse() {
    }

    public static void write(HttpServletResponse response, int status, String msg) {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        try {
            MAPPER.writeValue(response.getWriter(), ApiResponse.fail(msg));
        } catch (IOException ex) {
            log.error("写出鉴权错误响应失败: {}", ex.getMessage());
        }
    }
}
