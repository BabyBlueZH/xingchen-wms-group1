package org.jeecg.modules.wms.statemachine;

import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.jeecg.modules.wms.config.WarehouseDictEnum.*;

/**
 * 入库单状态机：严格约束入库单生命周期流转，拦截非法跃迁
 */
public final class InboundStateMachine {

    private static final Map<WarehouseDictEnum, Set<WarehouseDictEnum>> TRANSITIONS =
            new EnumMap<>(WarehouseDictEnum.class);

    static {
        TRANSITIONS.put(INBOUND_INITIAL, EnumSet.of(INBOUND_SUBMIT_AUDIT, INBOUND_CANCELED));
        TRANSITIONS.put(INBOUND_SUBMIT_AUDIT, EnumSet.of(INBOUND_APPROVED, INBOUND_REJECTED, INBOUND_CANCELED));
        TRANSITIONS.put(INBOUND_REJECTED, EnumSet.of(INBOUND_SUBMIT_AUDIT, INBOUND_CANCELED));
        TRANSITIONS.put(INBOUND_APPROVED, EnumSet.of(INBOUND_RECEIVING, INBOUND_CLOSED));
        TRANSITIONS.put(INBOUND_RECEIVING, EnumSet.of(INBOUND_RECEIVED, INBOUND_CLOSED));
        TRANSITIONS.put(INBOUND_RECEIVED, EnumSet.of(INBOUND_PUTAWAYING, INBOUND_PUTAWAYED, INBOUND_CLOSED));
        TRANSITIONS.put(INBOUND_PUTAWAYING, EnumSet.of(INBOUND_PUTAWAYED, INBOUND_CLOSED));
        TRANSITIONS.put(INBOUND_PUTAWAYED, EnumSet.of(INBOUND_CLOSED));
        TRANSITIONS.put(INBOUND_CLOSED, EnumSet.noneOf(WarehouseDictEnum.class));
        TRANSITIONS.put(INBOUND_CANCELED, EnumSet.noneOf(WarehouseDictEnum.class));
    }

    private InboundStateMachine() {
    }

    public static WarehouseDictEnum resolveInboundStatus(String code) {
        if (code == null) {
            throw new JeecgBootException("入库单状态不能为空");
        }
        for (WarehouseDictEnum status : TRANSITIONS.keySet()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        throw new JeecgBootException("非法的入库单状态编码: " + code);
    }

    public static boolean canTransition(String currentCode, WarehouseDictEnum target) {
        WarehouseDictEnum current = resolveInboundStatus(currentCode);
        return TRANSITIONS.getOrDefault(current, EnumSet.noneOf(WarehouseDictEnum.class)).contains(target);
    }

    public static void assertTransition(String currentCode, WarehouseDictEnum target) {
        WarehouseDictEnum current = resolveInboundStatus(currentCode);
        if (!TRANSITIONS.getOrDefault(current, EnumSet.noneOf(WarehouseDictEnum.class)).contains(target)) {
            throw new JeecgBootException(String.format(
                    "入库单状态流转非法：不允许从 [%s(%s)] 变更为 [%s(%s)]",
                    current.getDesc(), current.getCode(), target.getDesc(), target.getCode()));
        }
    }
}
