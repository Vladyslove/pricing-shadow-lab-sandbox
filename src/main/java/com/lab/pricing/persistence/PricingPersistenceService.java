package com.lab.pricing.persistence;

import com.lab.pricing.core.pricing.NewPricingService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PricingPersistenceService {

    private final PriceCalculationRepository calculationRepository;
    private final PriceAuditSnapshotRepository snapshotRepository;
    private final AuditSnapshotSerializer snapshotSerializer;
    private final PriceCalculationMapper calculationMapper;
    @PersistenceContext
    private EntityManager entityManager;

    public PricingPersistenceService(PriceCalculationRepository calculationRepository,
            PriceAuditSnapshotRepository snapshotRepository,
            AuditSnapshotSerializer snapshotSerializer, PriceCalculationMapper calculationMapper) {
        this.calculationRepository =
                Objects.requireNonNull(
                        calculationRepository,
                        "calculationRepository must not be null");
        this.snapshotRepository =
                Objects.requireNonNull(snapshotRepository, "snapshotRepository must not be null");
        this.snapshotSerializer =
                Objects.requireNonNull(snapshotSerializer, "snapshotSerializer must not be null");
        this.calculationMapper =
                Objects.requireNonNull(calculationMapper, "calculationMapper must not be null");
    }

    @Transactional
    public PersistenceReceipt persist(NewPricingService.PricingResult result) {
        Objects.requireNonNull(result, "result must not be null");
        PriceCalculationEntity calculation =
                calculationRepository.saveAndFlush(calculationMapper.toEntity(result));
        PriceAuditSnapshotEntity snapshot =
                snapshotRepository.saveAndFlush(
                        PriceAuditSnapshotEntity
                                .from(calculation, result.auditRecord(), snapshotSerializer));
        return new PersistenceReceipt(calculation.getId(), snapshot.getId());
    }

    @Transactional
    public void changeRuleVersion(UUID calculationId, String ruleVersion) {
        PriceCalculationEntity calculation =
                calculationRepository.findById(
                        Objects.requireNonNull(calculationId, "calculationId must not be null"))
                        .orElseThrow(
                                () -> new IllegalArgumentException("Unknown price calculation."));
        calculation.setRuleVersion(ruleVersion);
    }

    @Transactional(readOnly = true)
    public List<String> getRuleVersionHistory(UUID calculationId) {
        Objects.requireNonNull(calculationId, "calculationId must not be null");
        AuditReader auditReader = AuditReaderFactory.get(entityManager);
        List<Number> revisions =
                auditReader.getRevisions(PriceCalculationEntity.class, calculationId);
        return revisions.stream().map(
                revision -> auditReader.find(PriceCalculationEntity.class, calculationId, revision)
                        .getRuleVersion())
                .toList();
    }

    public record PersistenceReceipt(UUID calculationId, UUID snapshotId) {
        public PersistenceReceipt {
            Objects.requireNonNull(calculationId, "calculationId must not be null");
            Objects.requireNonNull(snapshotId, "snapshotId must not be null");
        }
    }
}
