package com.lab.pricing.persistence;

import com.lab.pricing.core.model.PriceAuditRecord;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "price_audit_snapshot")
public class PriceAuditSnapshotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "calculation_id", nullable = false, unique = true)
    private UUID calculationId;

    @Column(name = "order_id", nullable = false, length = 128)
    private String orderId;

    @Column(name = "rule_version", nullable = false, length = 128)
    private String ruleVersion;

    @Column(name = "inputs_snapshot", nullable = false, columnDefinition = "TEXT")
    private String inputsSnapshot;

    @Column(name = "adjustments_snapshot", nullable = false, columnDefinition = "TEXT")
    private String adjustmentsSnapshot;

    @Column(name = "fx_quote_snapshot", columnDefinition = "TEXT")
    private String fxQuoteSnapshot;

    @Column(name = "tax_mode", nullable = false, length = 20)
    private String taxMode;

    @Column(name = "rounding_mode", nullable = false, length = 24)
    private String roundingMode;

    @Column(name = "rounding_contract", nullable = false, length = 16)
    private String roundingContract;

    @Column(name = "final_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal finalTotal;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected PriceAuditSnapshotEntity() {
    }

    public static PriceAuditSnapshotEntity from(
            PriceCalculationEntity calculation,
            PriceAuditRecord auditRecord,
            AuditSnapshotSerializer serializer) {
        Objects.requireNonNull(calculation, "calculation must not be null");
        Objects.requireNonNull(auditRecord, "auditRecord must not be null");
        Objects.requireNonNull(serializer, "serializer must not be null");

        PriceAuditSnapshotEntity snapshot = new PriceAuditSnapshotEntity();
        snapshot.calculationId = calculation.getId();
        snapshot.orderId = auditRecord.orderId();
        snapshot.ruleVersion = auditRecord.ruleVersion();
        snapshot.inputsSnapshot = serializer.serializeInputs(auditRecord.inputs());
        snapshot.adjustmentsSnapshot =
                serializer.serializeAdjustments(auditRecord.appliedAdjustments());
        snapshot.fxQuoteSnapshot = serializer.serializeFxQuote(auditRecord.fxQuote());
        snapshot.taxMode = auditRecord.taxMode().name();
        snapshot.roundingMode = auditRecord.roundingMode().name();
        snapshot.roundingContract = auditRecord.roundingContract().name();
        snapshot.finalTotal = auditRecord.finalTotal().amount();
        snapshot.currencyCode = auditRecord.finalTotal().currency().getCurrencyCode();
        snapshot.calculatedAt = auditRecord.calculatedAt();
        return snapshot;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCalculationId() {
        return calculationId;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getRuleVersion() {
        return ruleVersion;
    }

    public String getInputsSnapshot() {
        return inputsSnapshot;
    }

    public BigDecimal getFinalTotal() {
        return finalTotal;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }
}
