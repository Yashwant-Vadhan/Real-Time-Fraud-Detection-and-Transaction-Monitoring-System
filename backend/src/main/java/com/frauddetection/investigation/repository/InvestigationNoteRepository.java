package com.frauddetection.investigation.repository;

import com.frauddetection.investigation.domain.InvestigationNote;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Append-only repository for {@link InvestigationNote}; exposes no update or delete methods.
 */
public interface InvestigationNoteRepository extends Repository<InvestigationNote, UUID> {

    InvestigationNote save(InvestigationNote note);

    List<InvestigationNote> findByAlertIdOrderByCreatedAtAsc(UUID alertId);
}
