package com.hep.qa.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SFM base-url 启动校验单测。
 */
class SfmPropertiesTest {

    @Test
    void rejectsMissingBaseUrl() {
        SfmProperties properties = new SfmProperties();
        properties.setBaseUrl("  ");

        IllegalStateException ex = assertThrows(IllegalStateException.class, properties::validate);
        assertTrue(ex.getMessage().contains("app.sfm.base-url"));
    }

    @Test
    void rejectsBaseUrlWithoutHttpScheme() {
        SfmProperties properties = new SfmProperties();
        properties.setBaseUrl("ai-yuliao.hep.com.cn");

        IllegalStateException ex = assertThrows(IllegalStateException.class, properties::validate);
        assertTrue(ex.getMessage().contains("http://"));
    }

    @Test
    void acceptsHttpAndHttpsBaseUrl() {
        SfmProperties http = new SfmProperties();
        http.setBaseUrl("http://127.0.0.1:8081");
        assertDoesNotThrow(http::validate);

        SfmProperties https = new SfmProperties();
        https.setBaseUrl("https://ai-yuliao.hep.com.cn");
        assertDoesNotThrow(https::validate);
    }
}
