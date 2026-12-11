package com.board.infrastructure.scheduling;

import com.board.domain.service.ClaimService;
import com.board.infrastructure.config.LeaseProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class LeaseSweeper {

    private final ClaimService claimService;
    private final LeaseProperties leaseProperties;

    public LeaseSweeper(ClaimService claimService, LeaseProperties leaseProperties) {
        this.claimService = claimService;
        this.leaseProperties = leaseProperties;
    }

    @Scheduled(fixedDelayString = "${board.lease.sweep-interval-ms:5000}")
    public void sweep() {
        claimService.sweepExpired();
    }
}
