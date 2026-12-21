package com.lab.pricing.events;

import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "pricing.kafka", name = "enabled", havingValue = "true")
public class PriceUpdateKafkaListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(PriceUpdateKafkaListener.class);

    private final PriceUpdateAvroCodec codec;
    private final PriceUpdateService updateService;

    public PriceUpdateKafkaListener(PriceUpdateAvroCodec codec, PriceUpdateService updateService) {
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        this.updateService =
                Objects.requireNonNull(updateService, "updateService must not be null");
    }

    @KafkaListener(id = "priceUpdateListener", topics = "${pricing.kafka.topic}")
    public void consume(byte[] payload) {
        PriceUpdateEvent event = codec.decode(payload);
        PriceUpdateService.ApplyResult result = updateService.apply(event);
        if (result == PriceUpdateService.ApplyResult.STALE_OR_DUPLICATE) {
            LOGGER.info(
                    "Ignored duplicate or stale price event {} for SKU {} at version {}",
                    event.eventId(),
                    event.sku(),
                    event.version());
        }
    }
}
