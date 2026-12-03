package com.learn.ai.reportlab.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 新增报工的入参。
 *
 * <p>{@code processInfoId} 故意允许传 0：传 0 时事件缺少工序键，消费者会写
 * PROCESS_REKEY 重算任务，用来演示兜底链路。</p>
 */
public record ReportingCommand(
        Long employeeId,
        Long groupId,
        String groupName,
        Long sectionId,
        String sectionName,
        Long orderId,
        String orderCode,
        Long processVersionId,
        String processNo,
        Long processInfoId,
        String colorName,
        String sizeName,
        BigDecimal workPrice,
        Integer total,
        LocalDate reportingDate) {
}
