package com.example.aftersale.common;

import java.util.List;

public record PageResult<T>(List<T> records, long total, int page, int size) {
}
