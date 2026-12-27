package com.quantaida.campus.common;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;

@Data
public class PageQuery {
    private long page = 1;
    private long size = 20;
    private String keyword;

    public long safePage() {
        return Math.max(page, 1);
    }

    public long safeSize() {
        return Math.min(Math.max(size, 1), 100);
    }

    public <T> Page<T> toPage() {
        return new Page<>(safePage(), safeSize());
    }
}
