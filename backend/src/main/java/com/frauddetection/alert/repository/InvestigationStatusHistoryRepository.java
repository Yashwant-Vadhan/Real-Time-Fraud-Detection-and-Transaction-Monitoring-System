package com.frauddetection.alert.repository;

import com.frauddetection.alert.domain.InvestigationStatusHistory;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Append-only repository for {@link InvestigationStatusHistory}; exposes no update or delete methods.
 */
public interface InvestigationStatusHistoryRepository extends Repository<InvestigationStatusHistory, UUID> {

    InvestigationStatusHistory save(InvestigationStatusHistory history);

    List<InvestigationStatusHistory> findByAlertIdOrderByChangedAtAsc(UUID alertId);
}
