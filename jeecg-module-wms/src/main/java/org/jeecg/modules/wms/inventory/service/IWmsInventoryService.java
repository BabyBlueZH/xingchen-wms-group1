package org.jeecg.modules.wms.inventory.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import org.jeecg.modules.wms.inventory.entity.WmsInventoryTrans;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface IWmsInventoryService extends IService<WmsInventory> {

    /**
     * 多条件分页查询库存（货主 / 仓库 / 商品 / 库位 / 批次）
     */
    IPage<WmsInventory> queryInventoryPage(int pageNo, int pageSize, String ownerId,
                                           String warehouseId, String productId,
                                           String locationCode, String batchNumber);

    /**
     * 带 Redis 缓存的库存可用量查询（含随机 TTL 与空值防穿透）
     */
    Integer getAvailableStockWithCache(String warehouseId, String productId);

    /**
     * 入库上架增加库存并记录流水，同时失效缓存
     */
    WmsInventory increaseStockOnPutaway(String ownerId, String warehouseId, String productId,
                                        String locationCode, String batchNumber, int quantity,
                                        Date expiryDate, String referenceNo);

    /**
     * 方案一：悲观锁（SELECT ... FOR UPDATE）防超卖分配
     */
    boolean allocateWithPessimisticLock(String inventoryId, int quantity, String referenceNo);

    /**
     * 方案二：乐观锁（CAS条件更新）防超卖分配
     */
    boolean allocateWithOptimisticLock(String inventoryId, int quantity, String referenceNo);

    /**
     * 方案三：Redis Lua 原子脚本防超卖预扣减
     */
    boolean preDeductWithRedisAtomic(String warehouseId, String productId, int quantity);

    /**
     * 写库存变动流水日志
     */
    void recordTransaction(WmsInventory inventory, int changeQty, String transType,
                           String referenceNo, String remarks);

    /**
     * 正向追溯：按批次号追踪货物去向
     */
    List<WmsInventoryTrans> traceForwardByBatch(String batchNumber);

    /**
     * 反向追溯：按库位编码追踪历史存放与出入记录
     */
    List<WmsInventoryTrans> traceBackwardByLocation(String locationCode);

    /**
     * 库存预警：安全库存不足 + 临期/过期预警
     */
    Map<String, Object> queryInventoryWarnings(int safetyThreshold, int expireDays);

    /**
     * 主动失效指定商品库存缓存
     */
    void evictStockCache(String warehouseId, String productId);
}
