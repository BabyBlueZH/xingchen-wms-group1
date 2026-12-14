package org.jeecg.modules.wms.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;

import java.util.List;

@Mapper
public interface WmsInventoryMapper extends BaseMapper<WmsInventory> {

    /**
     * 悲观锁查询：按 FIFO（stock_in_time 升序）锁定可售库存行，防止并发超卖
     */
    @Select("SELECT * FROM wms_inventory " +
            "WHERE product_id = #{productId} AND warehouse_id = #{warehouseId} " +
            "AND available_quantity > 0 AND (is_sellable IS NULL OR is_sellable <> '0') " +
            "ORDER BY stock_in_time ASC, id ASC FOR UPDATE")
    List<WmsInventory> selectFifoForUpdate(@Param("productId") String productId,
                                           @Param("warehouseId") String warehouseId);

    /**
     * 乐观锁（CAS条件更新）扣减可用库存并增加已分配数量，返回影响行数
     */
    @Update("UPDATE wms_inventory " +
            "SET available_quantity = available_quantity - #{qty}, " +
            "    allocated_quantity = COALESCE(allocated_quantity, 0) + #{qty}, " +
            "    update_time = NOW() " +
            "WHERE id = #{id} AND available_quantity >= #{qty}")
    int allocateWithCas(@Param("id") String id, @Param("qty") int qty);

    /**
     * 出库发货实际扣减在库数量与已分配数量
     */
    @Update("UPDATE wms_inventory " +
            "SET stock_quantity = stock_quantity - #{qty}, " +
            "    allocated_quantity = GREATEST(COALESCE(allocated_quantity, 0) - #{qty}, 0), " +
            "    update_time = NOW() " +
            "WHERE id = #{id} AND stock_quantity >= #{qty}")
    int deductStockOnOutbound(@Param("id") String id, @Param("qty") int qty);
}
