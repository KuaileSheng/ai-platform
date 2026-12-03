package com.platform.ai.core.service;

import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.core.tool.ToolRegistry;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 写入/危险工具确认。
 */
class ToolConfirmationServiceTest {

    private final ToolRegistry registry = mock(ToolRegistry.class);

    private final ToolConfirmationService service = new ToolConfirmationService(registry);

    @Test
    void confirmExecutesRegisteredTool() {
        Map<String, Object> args = Map.of("orderNo", "SO-1");
        when(registry.invoke("update_order_status", args)).thenReturn("{\"success\":true}");
        String id = service.request("update_order_status", "修改订单", AiToolLevel.WRITE,
                args, "admin");

        assertEquals("{\"success\":true}", service.confirm(id, "admin"));
        verify(registry).invoke("update_order_status", args);
    }

    @Test
    void cancelNeverExecutesTool() {
        String id = service.request("delete_order", "删除订单", AiToolLevel.DANGER,
                Map.of(), "admin");

        service.cancel(id, "admin");

        verify(registry, never()).invoke("delete_order", Map.of());
        assertThrows(IllegalArgumentException.class, () -> service.confirm(id, "admin"));
    }

    @Test
    void otherUserCannotConfirm() {
        String id = service.request("update_order_status", "修改订单", AiToolLevel.WRITE,
                Map.of(), "admin");

        assertThrows(IllegalArgumentException.class, () -> service.confirm(id, "demo"));
    }
}
