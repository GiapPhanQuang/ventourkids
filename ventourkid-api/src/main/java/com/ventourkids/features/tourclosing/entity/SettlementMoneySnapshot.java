package com.ventourkids.features.tourclosing.entity;

import com.ventourkids.features.booking.pricing.ProposalMoney;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/** One money layer: contracted, HDV actual, or billed. */
public class SettlementMoneySnapshot {
    private int students;
    private int teachers;
    private int parents;
    private BigDecimal pricePerStudent = BigDecimal.ZERO;
    private BigDecimal pricePerTeacher = BigDecimal.ZERO;
    private BigDecimal pricePerParent = BigDecimal.ZERO;
    private BigDecimal total = BigDecimal.ZERO;
    private BigDecimal depositAmount = BigDecimal.ZERO;

    public static SettlementMoneySnapshot of(
            int students, int teachers, int parents,
            BigDecimal pricePerStudent, BigDecimal pricePerTeacher, BigDecimal pricePerParent,
            BigDecimal depositAmount) {
        SettlementMoneySnapshot snapshot = new SettlementMoneySnapshot();
        snapshot.students = Math.max(0, students);
        snapshot.teachers = Math.max(0, teachers);
        snapshot.parents = Math.max(0, parents);
        snapshot.pricePerStudent = money(pricePerStudent);
        snapshot.pricePerTeacher = money(pricePerTeacher);
        snapshot.pricePerParent = money(pricePerParent);
        snapshot.depositAmount = money(depositAmount);
        snapshot.recomputeTotal();
        return snapshot;
    }

    public void recomputeTotal() {
        total = ProposalMoney.expectedTotal(students, pricePerStudent, teachers, pricePerTeacher, parents, pricePerParent)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal remainingAfterDeposit() {
        BigDecimal remaining = money(total).subtract(money(depositAmount));
        return remaining.signum() < 0 ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : remaining;
    }

    public Map<String, Object> asMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("students", students);
        map.put("teachers", teachers);
        map.put("parents", parents);
        map.put("pricePerStudent", pricePerStudent);
        map.put("pricePerTeacher", pricePerTeacher);
        map.put("pricePerParent", pricePerParent);
        map.put("total", total);
        map.put("depositAmount", depositAmount);
        map.put("remainingAfterDeposit", remainingAfterDeposit());
        return map;
    }

    private static BigDecimal money(BigDecimal value) {
        return ProposalMoney.nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    public int getStudents() {
        return students;
    }

    public void setStudents(int students) {
        this.students = students;
    }

    public int getTeachers() {
        return teachers;
    }

    public void setTeachers(int teachers) {
        this.teachers = teachers;
    }

    public int getParents() {
        return parents;
    }

    public void setParents(int parents) {
        this.parents = parents;
    }

    public BigDecimal getPricePerStudent() {
        return pricePerStudent;
    }

    public void setPricePerStudent(BigDecimal pricePerStudent) {
        this.pricePerStudent = pricePerStudent;
    }

    public BigDecimal getPricePerTeacher() {
        return pricePerTeacher;
    }

    public void setPricePerTeacher(BigDecimal pricePerTeacher) {
        this.pricePerTeacher = pricePerTeacher;
    }

    public BigDecimal getPricePerParent() {
        return pricePerParent;
    }

    public void setPricePerParent(BigDecimal pricePerParent) {
        this.pricePerParent = pricePerParent;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public BigDecimal getDepositAmount() {
        return depositAmount;
    }

    public void setDepositAmount(BigDecimal depositAmount) {
        this.depositAmount = depositAmount;
    }
}
