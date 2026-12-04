package com.frauddetection.transaction.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionPaginationHelperTest {

    @Test
    void buildsPageableForWhitelistedSortFieldsAndValidBounds() {
        Pageable defaultPage = TransactionPaginationHelper.toPageable(0, 20, null);
        assertThat(defaultPage.getPageNumber()).isZero();
        assertThat(defaultPage.getPageSize()).isEqualTo(20);
        assertThat(defaultPage.getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "transactionTimestamp"));

        Pageable amountAsc = TransactionPaginationHelper.toPageable(2, 100, "amount,asc");
        assertThat(amountAsc.getPageNumber()).isEqualTo(2);
        assertThat(amountAsc.getPageSize()).isEqualTo(100);
        assertThat(amountAsc.getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "amount"));

        Pageable riskScoreDesc = TransactionPaginationHelper.toPageable(0, 1, "riskScore,desc");
        assertThat(riskScoreDesc.getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "riskScore"));
    }

    @Test
    void rejectsUnknownSortFieldBadDirectionAndInvalidPageBoundsWithValidationError() {
        assertThatThrownBy(() -> TransactionPaginationHelper.toPageable(0, 20, "merchantName,asc"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> TransactionPaginationHelper.toPageable(0, 20, "amount,sideways"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> TransactionPaginationHelper.toPageable(0, 101, "transactionTimestamp,desc"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> TransactionPaginationHelper.toPageable(0, 0, "transactionTimestamp,desc"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> TransactionPaginationHelper.toPageable(-1, 20, "transactionTimestamp,desc"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
