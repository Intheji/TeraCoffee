package com.teracoffee.point.repository;

import com.teracoffee.point.entity.PointWallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PointWalletRepository extends JpaRepository<PointWallet, Long> {

    // 최초 충전 요청이 동시에 들어올 수 있으니까 유니크 키랑 insert ignore로 지갑 생성을 한 번만 허용
    @Modifying
    @Query(value = "INSERT IGNORE INTO point_wallets (user_id, balance) VALUES (:userId, 0)", nativeQuery = true)
    int insertIfAbsent(@Param("userId") String userId);

    // 다중 인스턴스 환경에서도 같은 사용자의 포인트 변경은 db row lock을 기준으로 직렬화
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from PointWallet w where w.userId = :userId")
    Optional<PointWallet> findByUserIdForUpdate(@Param("userId") String userId);
}
