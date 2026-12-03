package com.learn.ai.reportlab.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 报工事实行（report_lab.reporting_work 的投影）。
 *
 * <p>事件构造只依赖这份投影，修改/删除时可以先把旧行读成快照，再生成负数事件。</p>
 */
public record ReportingRow(
        Long id,
        Long employeeId,
        String employNo,
        String employeeName,
        Long groupId,
        String groupName,
        Long sectionId,
        String sectionName,
        Long orderId,
        String orderCode,
        Long processVersionId,
        String processNo,
        Long processInfoId,
        String processCode,
        String processName,
        String colorName,
        String sizeName,
        BigDecimal workPrice,
        int total,
        LocalDate reportingDate) {
}
