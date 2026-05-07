package com.teracoffee.menu.repository;

public interface PopularMenuProjection {

    Long getMenuId();

    String getName();

    long getPrice();

    long getOrderCount();
}
