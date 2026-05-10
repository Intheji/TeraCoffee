package com.teracoffee.point.service;

import com.teracoffee.global.exception.BusinessException;
import com.teracoffee.global.exception.ErrorCode;
import com.teracoffee.point.dto.ChargePointRequest;
import com.teracoffee.point.dto.ChargePointResponse;
import com.teracoffee.point.entity.PointHistory;
import com.teracoffee.point.entity.PointWallet;
import com.teracoffee.point.repository.PointHistoryRepository;
import com.teracoffee.point.repository.PointWalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PointService {

    private final PointWalletRepository pointWalletRepository;
    private final PointHistoryRepository pointHistoryRepository;

    @Transactional
    public ChargePointResponse charge(ChargePointRequest request) {
        long amount = request.amount();

        // 이미 존재하는 지갑은 먼저 락으로 조회하고 없을 때만 생성해서 insert 경합 줄임
        PointWallet wallet = pointWalletRepository.findByUserIdForUpdate(request.userId())
                .orElseGet(() -> createWalletAndLock(request.userId()));

        wallet.charge(amount);
        pointHistoryRepository.save(PointHistory.charge(wallet.getUserId(), amount, wallet.getBalance()));

        return ChargePointResponse.of(wallet, amount);
    }

    private PointWallet createWalletAndLock(String userId) {
        pointWalletRepository.insertIfAbsent(userId);

        return pointWalletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.POINT_WALLET_NOT_FOUND));
    }
}
