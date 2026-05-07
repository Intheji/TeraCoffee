package com.teracoffee.menu.dto;

public record PopularMenuResponse(
        Long menuId,
        String name,
        long price,
        long orderCount
) {
}
