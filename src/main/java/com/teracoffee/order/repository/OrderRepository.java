package com.teracoffee.order.repository;

import com.teracoffee.menu.repository.PopularMenuProjection;
import com.teracoffee.order.entity.Order;
import com.teracoffee.order.entity.OrderStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long> {

    // 최근 7일간 결제 완료된 주문만 집계해서 메뉴별로 주문 수를 계산
    @Query("""
            select
                o.menuId as menuId,
                o.menuName as name,
                o.paymentAmount as price,
                count(o.id) as orderCount
            from Order o
            where o.status = :status
              and o.orderedAt >= :from
            group by o.menuId, o.menuName, o.paymentAmount
            order by count(o.id) desc, o.menuId asc
            """)
    List<PopularMenuProjection> findPopularMenus(
            @Param("status") OrderStatus status,
            @Param("from") LocalDateTime from,
            Pageable pageable
    );
}
