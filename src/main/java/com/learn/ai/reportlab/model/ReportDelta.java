package com.learn.ai.reportlab.model;

import java.math.BigDecimal;

/**
 * 报表事件的有符号增量：维度 + 度量。
 *
 * <p>事件不存全量快照，只存一条报工对聚合的影响。新增为正数，修改拆成
 * 「旧值负数 + 新值正数」，删除为负数；消费者无脑累加即可。</p>
 */
public class ReportDelta {

    private Dim dim;

    private Measure measure;

    public Dim getDim() {
        return dim;
    }

    public void setDim(Dim dim) {
        this.dim = dim;
    }

    public Measure getMeasure() {
        return measure;
    }

    public void setMeasure(Measure measure) {
        this.measure = measure;
    }

    /** 聚合维度：同维度的事件落到聚合表的同一行。 */
    public static class Dim {

        private Long groupId;
        private String groupName;
        private Long sectionId;
        private String sectionName;
        private Long processVersionId;
        private String processNo;
        private Long processInfoId;
        private Long orderId;
        private String orderCode;
        private Long employeeId;
        private String employNo;
        private String employeeName;
        private String processCode;
        private String processName;
        private String colorName;
        private String sizeName;
        private BigDecimal workPrice;
        private Boolean workDayFlag;
        private Integer dayOfWeek;

        public Long getGroupId() {
            return groupId;
        }

        public void setGroupId(Long groupId) {
            this.groupId = groupId;
        }

        public String getGroupName() {
            return groupName;
        }

        public void setGroupName(String groupName) {
            this.groupName = groupName;
        }

        public Long getSectionId() {
            return sectionId;
        }

        public void setSectionId(Long sectionId) {
            this.sectionId = sectionId;
        }

        public String getSectionName() {
            return sectionName;
        }

        public void setSectionName(String sectionName) {
            this.sectionName = sectionName;
        }

        public Long getProcessVersionId() {
            return processVersionId;
        }

        public void setProcessVersionId(Long processVersionId) {
            this.processVersionId = processVersionId;
        }

        public String getProcessNo() {
            return processNo;
        }

        public void setProcessNo(String processNo) {
            this.processNo = processNo;
        }

        public Long getProcessInfoId() {
            return processInfoId;
        }

        public void setProcessInfoId(Long processInfoId) {
            this.processInfoId = processInfoId;
        }

        public Long getOrderId() {
            return orderId;
        }

        public void setOrderId(Long orderId) {
            this.orderId = orderId;
        }

        public String getOrderCode() {
            return orderCode;
        }

        public void setOrderCode(String orderCode) {
            this.orderCode = orderCode;
        }

        public Long getEmployeeId() {
            return employeeId;
        }

        public void setEmployeeId(Long employeeId) {
            this.employeeId = employeeId;
        }

        public String getEmployNo() {
            return employNo;
        }

        public void setEmployNo(String employNo) {
            this.employNo = employNo;
        }

        public String getEmployeeName() {
            return employeeName;
        }

        public void setEmployeeName(String employeeName) {
            this.employeeName = employeeName;
        }

        public String getProcessCode() {
            return processCode;
        }

        public void setProcessCode(String processCode) {
            this.processCode = processCode;
        }

        public String getProcessName() {
            return processName;
        }

        public void setProcessName(String processName) {
            this.processName = processName;
        }

        public String getColorName() {
            return colorName;
        }

        public void setColorName(String colorName) {
            this.colorName = colorName;
        }

        public String getSizeName() {
            return sizeName;
        }

        public void setSizeName(String sizeName) {
            this.sizeName = sizeName;
        }

        public BigDecimal getWorkPrice() {
            return workPrice;
        }

        public void setWorkPrice(BigDecimal workPrice) {
            this.workPrice = workPrice;
        }

        public Boolean getWorkDayFlag() {
            return workDayFlag;
        }

        public void setWorkDayFlag(Boolean workDayFlag) {
            this.workDayFlag = workDayFlag;
        }

        public Integer getDayOfWeek() {
            return dayOfWeek;
        }

        public void setDayOfWeek(Integer dayOfWeek) {
            this.dayOfWeek = dayOfWeek;
        }
    }

    /** 带符号度量：正数累加、负数冲减。 */
    public static class Measure {

        private int total;
        private int ticketTotal;
        private BigDecimal planWorkTime = BigDecimal.ZERO;
        private BigDecimal actualWorkTime = BigDecimal.ZERO;
        private int count;

        public int getTotal() {
            return total;
        }

        public void setTotal(int total) {
            this.total = total;
        }

        public int getTicketTotal() {
            return ticketTotal;
        }

        public void setTicketTotal(int ticketTotal) {
            this.ticketTotal = ticketTotal;
        }

        public BigDecimal getPlanWorkTime() {
            return planWorkTime;
        }

        public void setPlanWorkTime(BigDecimal planWorkTime) {
            this.planWorkTime = planWorkTime;
        }

        public BigDecimal getActualWorkTime() {
            return actualWorkTime;
        }

        public void setActualWorkTime(BigDecimal actualWorkTime) {
            this.actualWorkTime = actualWorkTime;
        }

        public int getCount() {
            return count;
        }

        public void setCount(int count) {
            this.count = count;
        }
    }
}
