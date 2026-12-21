package com.lab.pricing.persistence;

import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.pricing.NewPricingService;
import java.math.BigDecimal;
import java.util.Currency;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PriceCalculationMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "orderId", source = "auditRecord.inputs.orderId")
    @Mapping(target = "bucket", source = "auditRecord.inputs.bucket")
    @Mapping(
            target = "sourceCurrency",
            source = "auditRecord.inputs",
            qualifiedByName = "sourceCurrencyCode")
    @Mapping(target = "targetCurrency", source = "auditRecord.inputs.targetCurrency.currencyCode")
    @Mapping(target = "baseAmount", source = "breakdown.base")
    @Mapping(target = "discountAmount", source = "breakdown.discount")
    @Mapping(target = "taxAmount", source = "breakdown.tax")
    @Mapping(target = "fxRate", source = "breakdown.fxRate")
    @Mapping(target = "finalTotal", source = "breakdown.finalTotal")
    @Mapping(target = "taxMode", source = "auditRecord.taxMode")
    @Mapping(target = "roundingMode", source = "auditRecord.roundingMode")
    @Mapping(target = "roundingContract", source = "auditRecord.roundingContract")
    @Mapping(target = "ruleVersion", source = "auditRecord.ruleVersion")
    @Mapping(target = "calculatedAt", source = "auditRecord.calculatedAt")
    PriceCalculationEntity toEntity(NewPricingService.PricingResult result);

    @Mapping(target = "id", expression = "java(entity.getId().toString())")
    @Mapping(target = "bucket", expression = "java(entity.getBucket().name())")
    @Mapping(
            target = "base",
            expression = "java(toMoney(entity.getBaseAmount(), entity.getTargetCurrency()))")
    @Mapping(
            target = "discount",
            expression = "java(toMoney(entity.getDiscountAmount(), entity.getTargetCurrency()))")
    @Mapping(
            target = "tax",
            expression = "java(toMoney(entity.getTaxAmount(), entity.getTargetCurrency()))")
    @Mapping(target = "fxRate", expression = "java(entity.getFxRate().toPlainString())")
    @Mapping(
            target = "finalTotal",
            expression = "java(toMoney(entity.getFinalTotal(), entity.getTargetCurrency()))")
    @Mapping(target = "taxMode", expression = "java(entity.getTaxMode().name())")
    @Mapping(target = "roundingMode", expression = "java(entity.getRoundingMode().name())")
    @Mapping(target = "roundingContract", expression = "java(entity.getRoundingContract().name())")
    @Mapping(target = "calculatedAt", expression = "java(entity.getCalculatedAt().toString())")
    PriceCalculationView toView(PriceCalculationEntity entity);

    @Named("sourceCurrencyCode")
    default String sourceCurrencyCode(OrderContext inputs) {
        FxQuote quote = inputs.fxQuote();
        Currency currency = quote == null ? inputs.targetCurrency() : quote.from();
        return currency.getCurrencyCode();
    }

    default PriceCalculationView.MoneyValue toMoney(BigDecimal amount, String currencyCode) {
        Currency currency = Currency.getInstance(currencyCode);
        Money money = new Money(amount, currency);
        return new PriceCalculationView.MoneyValue(money.amount().toPlainString(),
                currency.getCurrencyCode());
    }
}
