package com.learn.ai.reportlab.service;

import com.learn.ai.reportlab.model.ReportDelta;
import com.learn.ai.reportlab.model.ReportingRow;

import java.math.BigDecimal;

/**
 * 由报工事实构造有符号增量。
 *
 * <p>纯函数，方便单元测试直接验证「新增 +1、修改拆 -1/+1、删除 -1」的约定。</p>
 */
public final class ReportDeltaFactory {

    private ReportDeltaFactory() {
    }

    /**
     * 按符号构造增量。
     *
     * @param row  报工事实快照
     * @param sign +1 表示新增/修改后的新值，-1 表示删除/修改前的旧值
     * @return 有符号增量
     */
    public static ReportDelta build(ReportingRow row, int sign) {
        ReportDelta.Dim dim = new ReportDelta.Dim();
        dim.setGroupId(row.groupId());
        dim.setGroupName(row.groupName());
        dim.setSectionId(row.sectionId());
        dim.setSectionName(row.sectionName());
        dim.setProcessVersionId(row.processVersionId());
        dim.setProcessNo(row.processNo());
        dim.setProcessInfoId(row.processInfoId());
        dim.setOrderId(row.orderId());
        dim.setOrderCode(row.orderCode());
        dim.setEmployeeId(row.employeeId());
        dim.setEmployNo(row.employNo());
        dim.setEmployeeName(row.employeeName());
        dim.setProcessCode(row.processCode());
        dim.setProcessName(row.processName());
        dim.setColorName(row.colorName());
        dim.setSizeName(row.sizeName());
        dim.setWorkPrice(row.workPrice());
        dim.setWorkDayFlag(Boolean.TRUE);
        dim.setDayOfWeek(row.reportingDate() == null ? null : row.reportingDate().getDayOfWeek().getValue());

        ReportDelta.Measure measure = new ReportDelta.Measure();
        measure.setTotal(sign * row.total());
        measure.setTicketTotal(0);
        measure.setPlanWorkTime(BigDecimal.ZERO);
        measure.setActualWorkTime(BigDecimal.ZERO);
        measure.setCount(sign);

        ReportDelta delta = new ReportDelta();
        delta.setDim(dim);
        delta.setMeasure(measure);
        return delta;
    }

    /**
     * 判断增量是否全为 0；全零事件没有聚合意义，消费者直接跳过。
     *
     * @param measure 度量
     * @return 是否全零
     */
    public static boolean isAllZero(ReportDelta.Measure measure) {
        if (measure == null) {
            return true;
        }
        return measure.getTotal() == 0
                && measure.getTicketTotal() == 0
                && measure.getCount() == 0
                && zero(measure.getPlanWorkTime())
                && zero(measure.getActualWorkTime());
    }

    private static boolean zero(BigDecimal value) {
        return value == null || value.signum() == 0;
    }
}
