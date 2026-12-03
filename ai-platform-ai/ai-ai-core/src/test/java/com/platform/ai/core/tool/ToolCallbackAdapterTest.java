package com.platform.ai.core.tool;

import com.platform.ai.api.AiCurrentUserProvider;
import com.platform.ai.api.model.AiToolLevel;
import com.platform.ai.api.model.ToolDef;
import com.platform.ai.core.service.ToolConfirmationService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 工具级别与人工确认适配。
 */
class ToolCallbackAdapterTest {

    private final ToolRegistry registry = mock(ToolRegistry.class);

    private final ToolConfirmationService confirmationService =
            mock(ToolConfirmationService.class);

    private final AiCurrentUserProvider currentUserProvider = mock(AiCurrentUserProvider.class);

    @Test
    void writeToolReturnsConfirmationWithoutExecuting() {
        when(currentUserProvider.currentUsername()).thenReturn("admin");
        when(confirmationService.request(eq("update_order_status"), eq("修改订单"),
                eq(AiToolLevel.WRITE), anyMap(), eq("admin"))).thenReturn("confirm-1");
        ToolDef tool = new ToolDef("update_order_status", "修改订单", "写入", "{}",
                AiToolLevel.WRITE);

        ToolCallback callback = ToolCallbackAdapter.createAll(List.of(tool), registry,
                confirmationService, currentUserProvider, null).getFirst();
        String result = callback.call("{\"orderNo\":\"SO-1\"}");

        assertTrue(result.contains("CONFIRMATION_REQUIRED"));
        assertTrue(result.contains("confirm-1"));
        verify(registry, never()).invoke(eq("update_order_status"), anyMap());
    }

    @Test
    void readToolExecutesDirectly() {
        when(registry.invoke(eq("demo_orders"), anyMap()))
                .thenReturn("{\"success\":true}");
        ToolDef tool = new ToolDef("demo_orders", "订单查询", "只读", "{}",
                AiToolLevel.READ);

        ToolCallback callback = ToolCallbackAdapter.createAll(List.of(tool), registry,
                confirmationService, currentUserProvider, null).getFirst();
        String result = callback.call("{}");

        assertTrue(result.contains("success"));
        verify(registry).invoke(eq("demo_orders"), anyMap());
    }
}
