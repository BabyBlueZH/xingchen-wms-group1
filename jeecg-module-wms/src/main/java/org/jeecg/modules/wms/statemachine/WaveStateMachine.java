package org.jeecg.modules.wms.statemachine;

import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.jeecg.modules.wms.config.WarehouseDictEnum.*;

/**
 * 波次状态机：
 * CREATED -> PICKING -> PICKED -> PACKED -> SHIPPED -> COMPLETED (前置允许 CANCELED)
 */
public final class WaveStateMachine {

    private static final Map<WarehouseDictEnum, Set<WarehouseDictEnum>> TRANSITIONS =
            new EnumMap<>(WarehouseDictEnum.class);

    static {
        TRANSITIONS.put(WAVE_CREATED, EnumSet.of(WAVE_PICKING, WAVE_CANCELED));
        TRANSITIONS.put(WAVE_PICKING, EnumSet.of(WAVE_PICKED, WAVE_CANCELED));
        TRANSITIONS.put(WAVE_PICKED, EnumSet.of(WAVE_PACKED));
        TRANSITIONS.put(WAVE_PACKED, EnumSet.of(WAVE_SHIPPED));
        TRANSITIONS.put(WAVE_SHIPPED, EnumSet.of(WAVE_COMPLETED));
        TRANSITIONS.put(WAVE_COMPLETED, EnumSet.noneOf(WarehouseDictEnum.class));
        TRANSITIONS.put(WAVE_CANCELED, EnumSet.noneOf(WarehouseDictEnum.class));
    }

    private WaveStateMachine() {
    }

    public static WarehouseDictEnum resolveWaveStatus(String code) {
        if (code == null) {
            throw new JeecgBootException("波次状态不能为空");
        }
        for (WarehouseDictEnum status : TRANSITIONS.keySet()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        throw new JeecgBootException("非法的波次状态编码: " + code);
    }

    public static void assertTransition(String currentCode, WarehouseDictEnum target) {
        WarehouseDictEnum current = resolveWaveStatus(currentCode);
        if (!TRANSITIONS.getOrDefault(current, EnumSet.noneOf(WarehouseDictEnum.class)).contains(target)) {
            throw new JeecgBootException(String.format(
                    "波次状态流转非法：不允许从 [%s(%s)] 变更为 [%s(%s)]",
                    current.getDesc(), current.getCode(), target.getDesc(), target.getCode()));
        }
    }
}
