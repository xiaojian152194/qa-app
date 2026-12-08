package com.hep.qa.common;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * 统一时间格式（{@code yyyy-MM-dd HH:mm:ss}）。
 *
 * <p>{@link DateTimeFormatter} 是线程安全的，可作为静态常量复用。</p>
 */
public final class DateTimes {

    public static final String PATTERN = "yyyy-MM-dd HH:mm:ss";

    /** STRICT + uuuu：拒绝 2020-02-30 这类不存在的日期，而不是静默滚动 */
    public static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    private DateTimes() {
    }

    /**
     * 格式化为接口返回的字符串，null 安全。
     */
    public static String format(LocalDateTime time) {
        return time == null ? null : FORMATTER.format(time);
    }

    /**
     * 解析接口传入的时间字符串（用于 from / to 过滤条件）。
     *
     * @throws ApiException 格式不合法时返回 400
     */
    public static LocalDateTime parse(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim(), FORMATTER);
        } catch (DateTimeParseException ex) {
            throw new ApiException(400, "时间格式不正确，应为 " + PATTERN);
        }
    }

    /**
     * 解析为 JDBC Timestamp（可安全与 DATETIME 列比较），null 安全。
     */
    public static Timestamp timestamp(String text) {
        LocalDateTime time = parse(text);
        return time == null ? null : Timestamp.valueOf(time);
    }
}
