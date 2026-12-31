package com.project087.fraud.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record TransactionEventRequest(
        @NotBlank(message = "txnId is required")
        String txnId,

        @NotBlank(message = "channel is required")
        @Pattern(regexp = "^(?i)(CARD|UPI)$", message = "channel must be CARD or UPI")
        String channel,

        @NotBlank(message = "senderId is required")
        String senderId,

        @NotBlank(message = "receiverId is required")
        String receiverId,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be greater than 0")
        BigDecimal amount,

        @NotBlank(message = "merchantCategory is required")
        String merchantCategory,

        @NotNull(message = "hourOfDay is required")
        @Min(value = 0, message = "hourOfDay must be between 0 and 23")
        @Max(value = 23, message = "hourOfDay must be between 0 and 23")
        Integer hourOfDay,

        @Min(0) @Max(1)
        Integer isNight,

        @Min(value = 0, message = "txnVelocity1h must be >= 0")
        Integer txnVelocity1h,

        @Min(value = 0, message = "smallTxnCount10m must be >= 0")
        Integer smallTxnCount10m,

        @DecimalMin(value = "0.0", message = "avgAmount30d must be >= 0")
        BigDecimal avgAmount30d,

        @Min(0) @Max(1) Integer isNewPayee,
        @Min(0) @Max(1) Integer isNewDevice,
        @Min(0) @Max(1) Integer isRemoteApp,
        @Min(0) @Max(1) Integer isPrepaidCard,
        @Min(0) @Max(1) Integer locationMismatch,
        @Min(0) @Max(1) Integer sharedIpFlag,
        @DecimalMin(value = "0.0", message = "oldBalance must be >= 0")
        BigDecimal oldBalance,
        @DecimalMin(value = "0.0", message = "newBalance must be >= 0")
        BigDecimal newBalance,
        @Min(0) @Max(1) Integer recentInboundCredit
) {
}
