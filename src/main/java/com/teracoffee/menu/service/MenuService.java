package com.teracoffee.menu.service;

import com.teracoffee.menu.dto.MenuResponse;
import com.teracoffee.menu.dto.PopularMenuResponse;
import com.teracoffee.menu.repository.MenuRepository;
import com.teracoffee.menu.repository.PopularMenuProjection;
import com.teracoffee.order.entity.OrderStatus;
import com.teracoffee.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MenuService {

    private static final int POPULAR_MENU_DAYS = 7;
    private static final int POPULAR_MENU_LIMIT = 3;

    private final MenuRepository menuRepository;
    private final OrderRepository orderRepository;

    public List<MenuResponse> getMenus() {
        return menuRepository.findAllByActiveTrueOrderByIdAsc()
                .stream()
                .map(MenuResponse::from)
                .toList();
    }

    public List<PopularMenuResponse> getPopularMenus() {
        LocalDateTime from = LocalDateTime.now().minusDays(POPULAR_MENU_DAYS);

        return orderRepository.findPopularMenus(
                        OrderStatus.PAID,
                        from,
                        PageRequest.of(0, POPULAR_MENU_LIMIT)
                )
                .stream()
                .map(this::toPopularMenuResponse)
                .toList();
    }

    private PopularMenuResponse toPopularMenuResponse(PopularMenuProjection projection) {
        return new PopularMenuResponse(
                projection.getMenuId(),
                projection.getName(),
                projection.getPrice(),
                projection.getOrderCount()
        );
    }
}
