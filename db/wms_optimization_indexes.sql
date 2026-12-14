-- ============================================================
-- 星辰WMS 数据库性能优化索引脚本（D8 SQL EXPLAIN 优化）
-- 负责成员：郑凯（202411671130）
-- ============================================================

-- 1. 库存表 FIFO 查询与多条件分页联合索引
-- 优化前：WHERE warehouse_id = ? AND product_id = ? AND available_quantity > 0 ORDER BY stock_in_time ASC
--         EXPLAIN 显示 type=ALL, Extra=Using where; Using filesort（全表扫描 + 文件排序）
-- 优化后：EXPLAIN 显示 type=ref, key=idx_inv_wh_prod_time, Extra=Using index condition（消除 filesort）
ALTER TABLE `wms_inventory`
    ADD INDEX `idx_inv_wh_prod_time` (`warehouse_id`, `product_id`, `stock_in_time`),
    ADD INDEX `idx_inv_owner_wh` (`owner_id`, `warehouse_id`),
    ADD INDEX `idx_inv_expiry` (`expiry_date`);

-- 2. 库存流水表双向追溯索引（正向按批次、反向按库位）
ALTER TABLE `wms_inventory_trans`
    ADD INDEX `idx_trans_batch_time` (`batch_number`, `transaction_time`),
    ADD INDEX `idx_trans_loc_time` (`location_code`, `transaction_time`);

-- 3. 出库单定时波次扫描索引（status + wave_id + warehouse_id）
ALTER TABLE `wms_out_orders`
    ADD INDEX `idx_out_status_wave_wh` (`status`, `wave_id`, `warehouse_id`);

-- 4. 拣货任务与分配明细外键查询索引
ALTER TABLE `wms_out_orders_allocation`
    ADD INDEX `idx_alloc_order_id` (`order_id`);

ALTER TABLE `wms_tasks`
    ADD INDEX `idx_tasks_wave_type` (`wave_order_id`, `task_type`);
