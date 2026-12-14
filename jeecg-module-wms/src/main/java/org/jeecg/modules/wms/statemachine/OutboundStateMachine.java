package org.jeecg.modules.wms.statemachine;

import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.jeecg.modules.wms.config.WarehouseDictEnum.*;

/**
 * 出库单状态机：
 * CREATED -> SUBMITTED -> APPROVED / REJECTED -> ALLOCATED / ALLOCATED_FAILED
 * -> PICKING -> PICKED -> PACKED -> SHIPPED (部分前置状态允许 CANCELED)
 */
public final class OutboundStateMachine {

    private static final Map<WarehouseDictEnum, Set<WarehouseDictEnum>> TRANSITIONS =
            new EnumMap<>(WarehouseDictEnum.class);

    static {
        TRANSITIONS.put(OUTBOUND_CREATED, EnumSet.of(OUTBOUND_SUBMIT_AUDIT, OUTBOUND_CANCELED));
        TRANSITIONS.put(OUTBOUND_SUBMIT_AUDIT, EnumSet.of(OUTBOUND_APPROVED, OUTBOUND_REJECTED, OUTBOUND_CANCELED));
        TRANSITIONS.put(OUTBOUND_REJECTED, EnumSet.of(OUTBOUND_SUBMIT_AUDIT, OUTBOUND_CANCELED));
        TRANSITIONS.put(OUTBOUND_APPROVED, EnumSet.of(OUTBOUND_ALLOCATED, OUTBOUND_FAILED, OUTBOUND_CANCELED));
        TRANSITIONS.put(OUTBOUND_FAILED, EnumSet.of(OUTBOUND_ALLOCATED, OUTBOUND_CANCELED));
        TRANSITIONS.put(OUTBOUND_ALLOCATED, EnumSet.of(OUTBOUND_PICKING, OUTBOUND_CANCELED));
        TRANSITIONS.put(OUTBOUND_PICKING, EnumSet.of(OUTBOUND_PICKED));
        TRANSITIONS.put(OUTBOUND_PICKED, EnumSet.of(OUTBOUND_PACKED));
        TRANSITIONS.put(OUTBOUND_PACKED, EnumSet.of(OUTBOUND_SHIPPED));
        TRANSITIONS.put(OUTBOUND_SHIPPED, EnumSet.noneOf(WarehouseDictEnum.class));
        TRANSITIONS.put(OUTBOUND_CANCELED, EnumSet.noneOf(WarehouseDictEnum.class));
    }

    private OutboundStateMachine() {
    }

    public static WarehouseDictEnum resolveOutboundStatus(String code) {
        if (code == null) {
            throw new JeecgBootException("出库单状态不能为空");
        }
        for (WarehouseDictEnum status : TRANSITIONS.keySet()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        throw new JeecgBootException("非法的出库单状态编码: " + code);
    }

    public static boolean canTransition(String currentCode, WarehouseDictEnum target) {
        WarehouseDictEnum current = resolveOutboundStatus(currentCode);
        return TRANSITIONS.getOrDefault(current, EnumSet.noneOf(WarehouseDictEnum.class)).contains(target);
    }

    public static void assertTransition(String currentCode, WarehouseDictEnum target) {
        WarehouseDictEnum current = resolveOutboundStatus(currentCode);
        if (!TRANSITIONS.getOrDefault(current, EnumSet.noneOf(WarehouseDictEnum.class)).contains(target)) {
            throw new JeecgBootException(String.format(
                    "出库单状态流转非法：不允许从 [%s(%s)] 变更为 [%s(%s)]",
                    current.getDesc(), current.getCode(), target.getDesc(), target.getCode()));
        }
    }
}
