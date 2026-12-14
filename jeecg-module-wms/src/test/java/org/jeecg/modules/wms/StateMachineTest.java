package org.jeecg.modules.wms;

import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.wms.config.WarehouseDictEnum;
import org.jeecg.modules.wms.statemachine.InboundStateMachine;
import org.jeecg.modules.wms.statemachine.OutboundStateMachine;
import org.jeecg.modules.wms.statemachine.WaveStateMachine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StateMachineTest {

    @Test
    @DisplayName("出库状态机：合法主链路流转全部放行")
    void outboundValidTransitions() {
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("CREATED", WarehouseDictEnum.OUTBOUND_SUBMIT_AUDIT));
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("SUBMITTED", WarehouseDictEnum.OUTBOUND_APPROVED));
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("APPROVED", WarehouseDictEnum.OUTBOUND_ALLOCATED));
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("ALLOCATED", WarehouseDictEnum.OUTBOUND_PICKING));
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("PICKING", WarehouseDictEnum.OUTBOUND_PICKED));
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("PICKED", WarehouseDictEnum.OUTBOUND_PACKED));
        assertDoesNotThrow(() -> OutboundStateMachine.assertTransition("PACKED", WarehouseDictEnum.OUTBOUND_SHIPPED));
    }

    @Test
    @DisplayName("出库状态机：非法越级流转（未审核直接分配、已发货取消）必须拦截")
    void outboundIllegalTransitionsBlocked() {
        JeecgBootException ex1 = assertThrows(JeecgBootException.class,
                () -> OutboundStateMachine.assertTransition("CREATED", WarehouseDictEnum.OUTBOUND_ALLOCATED));
        assertTrue(ex1.getMessage().contains("非法"));

        JeecgBootException ex2 = assertThrows(JeecgBootException.class,
                () -> OutboundStateMachine.assertTransition("SHIPPED", WarehouseDictEnum.OUTBOUND_CANCELED));
        assertTrue(ex2.getMessage().contains("非法"));
    }

    @Test
    @DisplayName("入库与波次状态机：非法回退或越级必须拦截")
    void inboundAndWaveIllegalBlocked() {
        assertDoesNotThrow(() -> InboundStateMachine.assertTransition("INITIAL", WarehouseDictEnum.INBOUND_SUBMIT_AUDIT));
        assertThrows(JeecgBootException.class,
                () -> InboundStateMachine.assertTransition("INITIAL", WarehouseDictEnum.INBOUND_PUTAWAYED));

        assertDoesNotThrow(() -> WaveStateMachine.assertTransition("CREATED", WarehouseDictEnum.WAVE_PICKING));
        assertThrows(JeecgBootException.class,
                () -> WaveStateMachine.assertTransition("CREATED", WarehouseDictEnum.WAVE_SHIPPED));
    }
}
