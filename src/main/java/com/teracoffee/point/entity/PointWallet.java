package com.teracoffee.point.entity;

import com.teracoffee.global.exception.BusinessException;
import com.teracoffee.global.exception.ErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(
        name = "point_wallets",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_point_wallets_user_id", columnNames = "user_id")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointWallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 50)
    private String userId;

    @Column(nullable = false)
    private long balance;

    private PointWallet(String userId) {
        this.userId = userId;
        this.balance = 0L;
    }

    public void charge(long amount) {
        if (amount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        this.balance += amount;
    }

    public void use(long amount) {
        if (amount <= 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_POINT);
        }

        if (this.balance < amount) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_POINT);
        }

        this.balance -= amount;
    }
}
