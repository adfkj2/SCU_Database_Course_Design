package edu.scu.lab.common;

import lombok.Data;

import java.util.List;

/**
 * 统一分页响应：{ total, page, size, records }。
 */
@Data
public class PageResult<T> {

    private long total;
    private int page;
    private int size;
    private List<T> records;

    public PageResult(long total, int page, int size, List<T> records) {
        this.total = total;
        this.page = page;
        this.size = size;
        this.records = records;
    }
}
