package com.yxnp.log;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要记录用户操作日志的控制器方法。
 * 只应标注确实改变业务状态的接口，响应成功后由统一响应处理器写入日志。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperationLog {

    /**
     * 稳定的操作类型编码。
     *
     * @return 操作类型
     */
    String operationType();

    /**
     * 固定的中文操作描述，不得拼接密码、Token 或请求体等敏感内容。
     *
     * @return 操作描述
     */
    String description();
}
