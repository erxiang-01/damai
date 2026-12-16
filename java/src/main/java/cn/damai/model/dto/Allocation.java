package cn.damai.model.dto;

/** 一个目的仓中一条进货明细的装箱数量。 */
public record Allocation(String routeId, String lineId, int units) {}
