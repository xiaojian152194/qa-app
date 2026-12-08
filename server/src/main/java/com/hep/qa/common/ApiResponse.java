package com.hep.qa.common;

/**
 * 统一接口返回结构。
 *
 * @param <T> 业务数据类型
 */
public class ApiResponse<T> {

    private boolean success;

    private String errorMsg;

    private T data;

    public ApiResponse() {
    }

    public ApiResponse(boolean success, String errorMsg, T data) {
        this.success = success;
        this.errorMsg = errorMsg;
        this.data = data;
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<T>(true, null, data);
    }

    public static <T> ApiResponse<T> fail(String errorMsg) {
        return new ApiResponse<T>(false, errorMsg, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
