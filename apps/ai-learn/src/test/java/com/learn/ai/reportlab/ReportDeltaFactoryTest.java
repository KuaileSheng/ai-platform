package com.learn.ai.reportlab;

import com.learn.ai.reportlab.model.ReportDelta;
import com.learn.ai.reportlab.model.ReportingRow;
import com.learn.ai.reportlab.service.ReportDeltaFactory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportDeltaFactoryTest {

    private static ReportingRow row(int total) {
        return new ReportingRow(
                1L, 101L, "YG001", "张三", 1L, "一线", 2L, "缝制",
                900001L, "PO-666", 900L, "OP1", 1001L, "OP1", "车缝",
                "橙色", "M", new BigDecimal("1.2"), total, LocalDate.of(2026, 11, 18));
    }

    @Test
    void insertEventCarriesPositiveMeasure() {
        ReportDelta delta = ReportDeltaFactory.build(row(3), 1);
        assertEquals(3, delta.getMeasure().getTotal());
        assertEquals(1, delta.getMeasure().getCount());
        assertEquals(LocalDate.of(2026, 11, 18).getDayOfWeek().getValue(),
                delta.getDim().getDayOfWeek());
        assertEquals("PO-666", delta.getDim().getOrderCode());
    }

    @Test
    void deleteEventCarriesNegativeMeasure() {
        ReportDelta delta = ReportDeltaFactory.build(row(3), -1);
        assertEquals(-3, delta.getMeasure().getTotal());
        assertEquals(-1, delta.getMeasure().getCount());
    }

    @Test
    void allZeroMeasureIsSkipped() {
        ReportDelta.Measure measure = new ReportDelta.Measure();
        assertTrue(ReportDeltaFactory.isAllZero(measure));
        measure.setTotal(1);
        assertFalse(ReportDeltaFactory.isAllZero(measure));
    }
}
