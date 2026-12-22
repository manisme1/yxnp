package com.yxnp.mapper;

/**
 * 数据库基础健康检查与业务表记录数统计 Mapper。
 * 只提供只读查询，不包含任何业务表的增删改操作。
 */
public interface DatabaseHealthMapper {

    /**
     * 查询当前数据库名称。
     *
     * @return 数据库名称
     */
    String selectDatabaseName();

    /**
     * 查询 MySQL 服务端版本。
     *
     * @return MySQL 版本号
     */
    String selectMysqlVersion();

    /**
     * 查询当前数据库中的基础表数量。
     *
     * @return 业务表数量
     */
    Long selectBusinessTableCount();

    /**
     * 统计 sys_user 表的记录数。
     *
     * @return 用户记录数
     */
    Long countSysUser();

    /**
     * 统计 product_category 表的记录数。
     *
     * @return 产品分类记录数
     */
    Long countProductCategory();

    /**
     * 统计 supply_info 表的记录数。
     *
     * @return 供应信息记录数
     */
    Long countSupplyInfo();

    /**
     * 统计 purchase_demand 表的记录数。
     *
     * @return 采购需求记录数
     */
    Long countPurchaseDemand();

    /**
     * 统计 consult_message 表的记录数。
     *
     * @return 留言咨询记录数
     */
    Long countConsultMessage();

    /**
     * 统计 virtual_order 表的记录数。
     *
     * @return 订单记录数
     */
    Long countVirtualOrder();

    /**
     * 统计 virtual_order_item 表的记录数。
     *
     * @return 订单明细记录数
     */
    Long countVirtualOrderItem();
}
