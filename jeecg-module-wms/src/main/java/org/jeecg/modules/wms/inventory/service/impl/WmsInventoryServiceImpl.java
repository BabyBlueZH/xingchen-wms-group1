package org.jeecg.modules.wms.inventory.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.inventory.entity.WmsInventory;
import org.jeecg.modules.wms.inventory.entity.WmsInventoryTrans;
import org.jeecg.modules.wms.inventory.mapper.WmsInventoryMapper;
import org.jeecg.modules.wms.inventory.mapper.WmsInventoryTransMapper;
import org.jeecg.modules.wms.inventory.service.IWmsInventoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class WmsInventoryServiceImpl extends ServiceImpl<WmsInventoryMapper, WmsInventory>
        implements IWmsInventoryService {

    private static final String STOCK_CACHE_PREFIX = "wms:stock:avail:";
    private static final String LUA_ATOMIC_DEDUCT =
            "local cur = tonumber(redis.call('get', KEYS[1]) or '-1'); " +
            "local qty = tonumber(ARGV[1]); " +
            "if cur < qty then return 0 end; " +
            "redis.call('decrby', KEYS[1], qty); return 1;";

    private final WmsInventoryTransMapper transMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Autowired
    public WmsInventoryServiceImpl(WmsInventoryTransMapper transMapper,
                                   @Autowired(required = false) StringRedisTemplate stringRedisTemplate) {
        this.transMapper = transMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public IPage<WmsInventory> queryInventoryPage(int pageNo, int pageSize, String ownerId,
                                                  String warehouseId, String productId,
                                                  String locationCode, String batchNumber) {
        LambdaQueryWrapper<WmsInventory> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.isNotBlank(ownerId), WmsInventory::getOwnerId, ownerId)
                .eq(StringUtils.isNotBlank(warehouseId), WmsInventory::getWarehouseId, warehouseId)
                .eq(StringUtils.isNotBlank(productId), WmsInventory::getProductId, productId)
                .like(StringUtils.isNotBlank(locationCode), WmsInventory::getLocationCode, locationCode)
                .like(StringUtils.isNotBlank(batchNumber), WmsInventory::getBatchNumber, batchNumber)
                .orderByAsc(WmsInventory::getStockInTime);
        return this.page(new Page<>(pageNo, pageSize), wrapper);
    }

    @Override
    public Integer getAvailableStockWithCache(String warehouseId, String productId) {
        String key = buildCacheKey(warehouseId, productId);
        if (stringRedisTemplate != null) {
            try {
                String cached = stringRedisTemplate.opsForValue().get(key);
                if (cached != null) {
                    return Integer.parseInt(cached);
                }
            } catch (Exception e) {
                log.warn("Redis读取库存缓存异常，降级直查数据库: {}", e.getMessage());
            }
        }
        List<WmsInventory> list = this.list(new LambdaQueryWrapper<WmsInventory>()
                .eq(WmsInventory::getWarehouseId, warehouseId)
                .eq(WmsInventory::getProductId, productId)
                .ne(WmsInventory::getIsSellable, "0"));
        int totalAvail = list.stream()
                .mapToInt(inv -> inv.getAvailableQuantity() == null ? 0 : inv.getAvailableQuantity())
                .sum();
        if (stringRedisTemplate != null) {
            try {
                // 随机TTL（300~360s）防止缓存雪崩；0值同样缓存（60s）防止缓存穿透
                long ttl = totalAvail > 0 ? (300 + ThreadLocalRandom.current().nextInt(60)) : 60;
                stringRedisTemplate.opsForValue().set(key, String.valueOf(totalAvail), ttl, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("Redis写入库存缓存异常: {}", e.getMessage());
            }
        }
        return totalAvail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WmsInventory increaseStockOnPutaway(String ownerId, String warehouseId, String productId,
                                               String locationCode, String batchNumber, int quantity,
                                               Date expiryDate, String referenceNo) {
        if (quantity <= 0) {
            throw new JeecgBootException("上架数量必须大于0");
        }
        String safeBatch = StringUtils.defaultString(batchNumber, "");
        WmsInventory existing = this.getOne(new LambdaQueryWrapper<WmsInventory>()
                .eq(WmsInventory::getProductId, productId)
                .eq(WmsInventory::getLocationCode, locationCode)
                .eq(WmsInventory::getBatchNumber, safeBatch));

        Date now = new Date();
        if (existing == null) {
            existing = new WmsInventory();
            existing.setOwnerId(ownerId);
            existing.setWarehouseId(warehouseId);
            existing.setProductId(productId);
            existing.setLocationCode(locationCode);
            existing.setBatchNumber(safeBatch);
            existing.setStockQuantity(quantity);
            existing.setAllocatedQuantity(0);
            existing.setAvailableQuantity(quantity);
            existing.setStockInTime(now);
            existing.setExpiryDate(expiryDate);
            existing.setIsSellable("1");
            existing.setCreateTime(now);
            existing.setTenantId(0);
            this.save(existing);
        } else {
            existing.setStockQuantity(existing.getStockQuantity() + quantity);
            existing.setAvailableQuantity(existing.getAvailableQuantity() + quantity);
            existing.setUpdateTime(now);
            this.updateById(existing);
        }
        recordTransaction(existing, quantity, WarehouseDictEnum.INVENTORY_PUTAWAY.getCode(),
                referenceNo, "入库上架增加库存");
        evictStockCache(warehouseId, productId);
        return existing;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean allocateWithPessimisticLock(String inventoryId, int quantity, String referenceNo) {
        if (quantity <= 0) {
            throw new JeecgBootException("扣减数量必须大于0");
        }
        WmsInventory inv = this.getById(inventoryId);
        if (inv == null) {
            return false;
        }
        List<WmsInventory> lockedList = baseMapper.selectFifoForUpdate(inv.getProductId(), inv.getWarehouseId());
        for (WmsInventory locked : lockedList) {
            if (locked.getId().equals(inventoryId)) {
                int avail = locked.getAvailableQuantity() == null ? 0 : locked.getAvailableQuantity();
                if (avail < quantity) {
                    return false;
                }
                locked.setAvailableQuantity(avail - quantity);
                locked.setAllocatedQuantity((locked.getAllocatedQuantity() == null ? 0 : locked.getAllocatedQuantity()) + quantity);
                locked.setUpdateTime(new Date());
                this.updateById(locked);
                recordTransaction(locked, -quantity, WarehouseDictEnum.INVENTORY_ALLOCATION.getCode(),
                        referenceNo, "悲观锁库存分配锁定");
                evictStockCache(locked.getWarehouseId(), locked.getProductId());
                return true;
            }
        }
        return false;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean allocateWithOptimisticLock(String inventoryId, int quantity, String referenceNo) {
        if (quantity <= 0) {
            throw new JeecgBootException("扣减数量必须大于0");
        }
        int affected = baseMapper.allocateWithCas(inventoryId, quantity);
        if (affected <= 0) {
            return false;
        }
        WmsInventory inv = this.getById(inventoryId);
        if (inv != null) {
            recordTransaction(inv, -quantity, WarehouseDictEnum.INVENTORY_ALLOCATION.getCode(),
                    referenceNo, "乐观锁CAS库存分配锁定");
            evictStockCache(inv.getWarehouseId(), inv.getProductId());
        }
        return true;
    }

    @Override
    public boolean preDeductWithRedisAtomic(String warehouseId, String productId, int quantity) {
        if (quantity <= 0) {
            throw new JeecgBootException("预扣减数量必须大于0");
        }
        if (stringRedisTemplate == null) {
            log.warn("未配置Redis，跳过Redis原子预扣减");
            return false;
        }
        String key = buildCacheKey(warehouseId, productId);
        if (Boolean.FALSE.equals(stringRedisTemplate.hasKey(key))) {
            getAvailableStockWithCache(warehouseId, productId);
        }
        DefaultRedisScript<Long> script = new DefaultRedisScript<>(LUA_ATOMIC_DEDUCT, Long.class);
        Long result = stringRedisTemplate.execute(script, Collections.singletonList(key), String.valueOf(quantity));
        return Long.valueOf(1L).equals(result);
    }

    @Override
    public void recordTransaction(WmsInventory inventory, int changeQty, String transType,
                                  String referenceNo, String remarks) {
        WmsInventoryTrans trans = new WmsInventoryTrans();
        trans.setProductId(inventory.getProductId());
        trans.setLocationCode(inventory.getLocationCode());
        trans.setContainerCode(inventory.getContainerCode());
        trans.setBatchNumber(inventory.getBatchNumber());
        trans.setChangeQuantity(changeQty);
        trans.setTransactionType(transType);
        trans.setReferenceNumber(referenceNo);
        trans.setRemarks(remarks);
        Date now = new Date();
        trans.setTransactionTime(now);
        trans.setCreateTime(now);
        trans.setTenantId(0);
        transMapper.insert(trans);
    }

    @Override
    public List<WmsInventoryTrans> traceForwardByBatch(String batchNumber) {
        if (StringUtils.isBlank(batchNumber)) {
            throw new JeecgBootException("批次号不能为空");
        }
        return transMapper.selectList(new LambdaQueryWrapper<WmsInventoryTrans>()
                .eq(WmsInventoryTrans::getBatchNumber, batchNumber)
                .orderByAsc(WmsInventoryTrans::getTransactionTime));
    }

    @Override
    public List<WmsInventoryTrans> traceBackwardByLocation(String locationCode) {
        if (StringUtils.isBlank(locationCode)) {
            throw new JeecgBootException("库位编码不能为空");
        }
        return transMapper.selectList(new LambdaQueryWrapper<WmsInventoryTrans>()
                .eq(WmsInventoryTrans::getLocationCode, locationCode)
                .orderByDesc(WmsInventoryTrans::getTransactionTime));
    }

    @Override
    public Map<String, Object> queryInventoryWarnings(int safetyThreshold, int expireDays) {
        List<WmsInventory> lowStockList = this.list(new LambdaQueryWrapper<WmsInventory>()
                .lt(WmsInventory::getAvailableQuantity, safetyThreshold)
                .orderByAsc(WmsInventory::getAvailableQuantity));

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, expireDays);
        Date deadline = cal.getTime();
        List<WmsInventory> expiringList = this.list(new LambdaQueryWrapper<WmsInventory>()
                .isNotNull(WmsInventory::getExpiryDate)
                .le(WmsInventory::getExpiryDate, deadline)
                .gt(WmsInventory::getStockQuantity, 0)
                .orderByAsc(WmsInventory::getExpiryDate));

        Map<String, Object> result = new HashMap<>();
        result.put("safetyThreshold", safetyThreshold);
        result.put("lowStockCount", lowStockList.size());
        result.put("lowStockList", lowStockList);
        result.put("expireDays", expireDays);
        result.put("expiringCount", expiringList.size());
        result.put("expiringList", expiringList);
        return result;
    }

    @Override
    public void evictStockCache(String warehouseId, String productId) {
        if (stringRedisTemplate != null && warehouseId != null && productId != null) {
            try {
                stringRedisTemplate.delete(buildCacheKey(warehouseId, productId));
            } catch (Exception e) {
                log.warn("失效库存缓存失败: {}", e.getMessage());
            }
        }
    }

    private String buildCacheKey(String warehouseId, String productId) {
        return STOCK_CACHE_PREFIX + StringUtils.defaultString(warehouseId) + ":" + StringUtils.defaultString(productId);
    }
}
