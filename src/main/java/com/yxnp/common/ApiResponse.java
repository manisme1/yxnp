package com.yxnp.common;

/**
 * 统一 API 响应结构。
 * 成功和失败均使用 success、code、message、data 四个字段。
 *
 * @param <T> data 的数据类型
 */
public class ApiResponse<T> {

    private final boolean success;

    private final String code;

    private final String message;

    private final T data;

    private ApiResponse(boolean success, String code, String message, T data) {
        this.success = success;
        this.code = code;
        this.message = message;
        this.data = data;
    }

    /**
     * 构造成功响应。
     *
     * @param data 响应数据
     * @param <T> 数据类型
     * @return 成功响应
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<T>(true, "OK", "操作成功", data);
    }

    /**
     * 使用自定义提示构造成功响应。
     *
     * @param message 提示信息
     * @param data 响应数据
     * @param <T> 数据类型
     * @return 成功响应
     */
    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<T>(true, "OK", message, data);
    }

    /**
     * 构造失败响应。
     *
     * @param code 业务错误码
     * @param message 提示信息
     * @param <T> 数据类型
     * @return 失败响应，data 为 null
     */
    public static <T> ApiResponse<T> fail(String code, String message) {
        return new ApiResponse<T>(false, code, message, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }
}
