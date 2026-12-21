package com.lab.pricing.persistence;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

@Entity
@Table(name = "price_calculation")
@Audited
@AuditTable(value = "price_calculation_aud")
public class PriceCalculationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_id", nullable = false, length = 128)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "bucket", nullable = false, length = 32)
    private Bucket bucket;

    @Column(name = "source_currency", nullable = false, length = 3)
    private String sourceCurrency;

    @Column(name = "target_currency", nullable = false, length = 3)
    private String targetCurrency;

    @Column(name = "base_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseAmount;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "fx_rate", nullable = false, precision = 19, scale = 8)
    private BigDecimal fxRate;

    @Column(name = "final_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal finalTotal;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_mode", nullable = false, length = 20)
    private TaxMode taxMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "rounding_mode", nullable = false, length = 24)
    private RoundingMode roundingMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "rounding_contract", nullable = false, length = 16)
    private RoundingContract roundingContract;

    @Column(name = "rule_version", nullable = false, length = 128)
    private String ruleVersion;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected PriceCalculationEntity() {
    }

    public UUID getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public Bucket getBucket() {
        return bucket;
    }

    public String getTargetCurrency() {
        return targetCurrency;
    }

    public String getSourceCurrency() {
        return sourceCurrency;
    }

    public BigDecimal getBaseAmount() {
        return baseAmount;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getFxRate() {
        return fxRate;
    }

    public BigDecimal getFinalTotal() {
        return finalTotal;
    }

    public TaxMode getTaxMode() {
        return taxMode;
    }

    public RoundingMode getRoundingMode() {
        return roundingMode;
    }

    public RoundingContract getRoundingContract() {
        return roundingContract;
    }

    public String getRuleVersion() {
        return ruleVersion;
    }

    public Instant getCalculatedAt() {
        return calculatedAt;
    }

    public void setRuleVersion(String ruleVersion) {
        if (ruleVersion == null || ruleVersion.isBlank()) {
            throw new IllegalArgumentException("ruleVersion must not be blank.");
        }
        this.ruleVersion = ruleVersion;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public void setBucket(Bucket bucket) {
        this.bucket = bucket;
    }

    public void setSourceCurrency(String sourceCurrency) {
        this.sourceCurrency = sourceCurrency;
    }

    public void setTargetCurrency(String targetCurrency) {
        this.targetCurrency = targetCurrency;
    }

    public void setBaseAmount(BigDecimal baseAmount) {
        this.baseAmount = baseAmount;
    }

    public void setDiscountAmount(BigDecimal discountAmount) {
        this.discountAmount = discountAmount;
    }

    public void setTaxAmount(BigDecimal taxAmount) {
        this.taxAmount = taxAmount;
    }

    public void setFxRate(BigDecimal fxRate) {
        this.fxRate = fxRate;
    }

    public void setFinalTotal(BigDecimal finalTotal) {
        this.finalTotal = finalTotal;
    }

    public void setTaxMode(TaxMode taxMode) {
        this.taxMode = taxMode;
    }

    public void setRoundingMode(RoundingMode roundingMode) {
        this.roundingMode = roundingMode;
    }

    public void setRoundingContract(RoundingContract roundingContract) {
        this.roundingContract = roundingContract;
    }

    public void setCalculatedAt(Instant calculatedAt) {
        this.calculatedAt = calculatedAt;
    }
}
